/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.sectorops;

import net.emustudio.emulib.io.cpmfs.Position;

import java.nio.ByteBuffer;

import static net.emustudio.emulib.io.cpmfs.CpmFormat.RECORD_SIZE;

/**
 * 137-byte sector layout of the
 * <a href="https://deramp.com/downloads/altair/software/8_inch_floppy/CPM/CPM%203.0/BIOS.ASM">DeRamp CP/M 3 BIOS</a>
 * for Altair 8" floppies (77 tracks of 32 sectors).
 * <p>
 * The BIOS keeps the MITS split into system tracks and data tracks, which differ both in the sector header and in
 * the order of sectors on the track. Byte offsets start at 0:
 * <table>
 *   <caption>DeRamp 8" sector layout</caption>
 *   <tr>
 *     <th>Tracks</th>
 *     <th>Byte 0</th>
 *     <th>Bytes 1–2</th>
 *     <th>Checksum</th>
 *     <th>Record</th>
 *     <th>Stop byte {@code FFh}</th>
 *   </tr>
 *   <tr>
 *     <td>0–5 (system)</td>
 *     <td>track | {@code 80h}</td>
 *     <td>{@code 00h 01h}</td>
 *     <td>132</td>
 *     <td>3–130</td>
 *     <td>131</td>
 *   </tr>
 *   <tr>
 *     <td>6–76 (data)</td>
 *     <td>track | {@code 80h}</td>
 *     <td>translated sector, {@code 00h}</td>
 *     <td>4</td>
 *     <td>7–134</td>
 *     <td>135</td>
 *   </tr>
 * </table>
 * The checksum is the low byte of the sum of the 128 record bytes. In the MITS format, bytes 1–2 of system tracks
 * hold the byte count of the boot file; the DeRamp BIOS always writes {@code 0100h} (little-endian). Unlisted bytes
 * are 0. The BIOS checks the track number, stop byte and checksum when reading; this class does not.
 * <p>
 * On data tracks, the BIOS adds a second skew below the CP/M skew table: the translated sector {@code t} is stored
 * in slot {@code (t * 17) mod 32}, which is the MITS data-track interleave. On system tracks, which include the
 * directory, the translated sector is the slot. {@link #physicalSector(int, int)} applies this, and the header of
 * data tracks stores {@code t}, so this class needs the translated sector in
 * {@link #toSector(ByteBuffer, Position, int)}.
 * <p>
 * The format profile for these images sets EXM to 0 explicitly; see
 * {@link net.emustudio.emulib.io.cpmfs.DiskParameterBlock}.
 *
 * @see <a href="https://deramp.com/downloads/altair/software/utilities/floppy_disk/ACOPY.ASM">ACOPY.ASM
 * (M. Eberhard), "DISK FORMATS": MITS 8" and minidisk sector layouts</a>
 * @see <a href="https://retrocmp.de/hardware/altair-8800/altair-floppy.htm">Altair 8" floppy sector format</a>
 * @see <a href="https://www.emustudio.net/documentation/user/altair8800/88-dcdd#sector-operations-sectorops">
 * 88-DCDD user documentation, "Sector operations"</a>
 */
public class Altair8deramp implements SectorOps {
    /**
     * Raw sector size of an Altair 8" floppy.
     */
    public static final int SECTOR_SIZE = 137;
    /**
     * Shared instance; the class has no state.
     */
    public static final SectorOps INSTANCE = new Altair8deramp();

    private static final int FIRST_DATA_TRACK = 6;
    private static final int SYSTEM_RECORD_OFFSET = 3;
    private static final int DATA_RECORD_OFFSET = 7;

    private static int recordOffset(int track) {
        return track < FIRST_DATA_TRACK ? SYSTEM_RECORD_OFFSET : DATA_RECORD_OFFSET;
    }

    @Override
    public int physicalSector(int track, int translatedSector) {
        return track < FIRST_DATA_TRACK ? translatedSector : (translatedSector * 17) % 32;
    }

    @Override
    public int minimumSectorSize() {
        return SECTOR_SIZE;
    }

    @Override
    public ByteBuffer toSector(ByteBuffer record, Position position) {
        return toSector(record, position, position.sector);
    }

    @Override
    public ByteBuffer toSector(ByteBuffer record, Position position, int translatedSector) {
        int dataOffset = recordOffset(position.track);
        ByteBuffer sector = ByteBuffer.allocate(SECTOR_SIZE);
        sector.duplicate().position(dataOffset).limit(dataOffset + RECORD_SIZE).put(record.duplicate());

        int checksum = 0;
        for (int i = 0; i < RECORD_SIZE; i++) {
            checksum += sector.get(dataOffset + i);
        }

        sector.put(0, (byte) (position.track | 0x80));
        sector.put(dataOffset + RECORD_SIZE, (byte) 0xFF);
        if (position.track < FIRST_DATA_TRACK) {
            sector.put(2, (byte) 1);
            sector.put(132, (byte) checksum);
        } else {
            sector.put(1, (byte) translatedSector);
            sector.put(4, (byte) checksum);
        }
        return sector;
    }

    @Override
    public ByteBuffer toRecord(ByteBuffer sector, Position position) {
        byte[] record = new byte[RECORD_SIZE];
        sector.duplicate().position(recordOffset(position.track)).get(record);
        return ByteBuffer.wrap(record);
    }
}
