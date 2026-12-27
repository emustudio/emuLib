/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.sectorops;

import net.emustudio.emulib.io.cpmfs.Position;

import java.nio.ByteBuffer;

import static net.emustudio.emulib.io.cpmfs.CpmFormat.RECORD_SIZE;

/**
 * 137-byte sector layout of the
 * <a href="https://deramp.com/downloads/altair/software/minidisk/CPM%202.2/BIOS.ASM">DeRamp CP/M 2.2 BIOS</a>
 * for Altair 5.25" minidisks (35 tracks of 16 sectors).
 * <p>
 * The layout follows the 8" floppy layout ({@link Altair8deramp}), with fewer system tracks. Byte offsets start
 * at 0:
 * <table>
 *   <caption>DeRamp minidisk sector layout</caption>
 *   <tr>
 *     <th>Tracks</th>
 *     <th>Byte 0</th>
 *     <th>Bytes 1–2</th>
 *     <th>Checksum</th>
 *     <th>Record</th>
 *     <th>Stop byte {@code FFh}</th>
 *   </tr>
 *   <tr>
 *     <td>0–3 (system)</td>
 *     <td>track | {@code 80h}</td>
 *     <td>{@code 00h 01h}</td>
 *     <td>132</td>
 *     <td>3–130</td>
 *     <td>131</td>
 *   </tr>
 *   <tr>
 *     <td>4–34 (data)</td>
 *     <td>track | {@code 80h}</td>
 *     <td>sector, {@code 00h}</td>
 *     <td>4</td>
 *     <td>7–134</td>
 *     <td>135</td>
 *   </tr>
 * </table>
 * The checksum is the low byte of the sum of the 128 record bytes. Unlisted bytes are 0. As with the 8" layout,
 * the BIOS checks the track number, stop byte and checksum when reading; this class does not.
 * <p>
 * The system/data boundary is track 4 because the BIOS defines {@code DATATRK equ 4}, matching its 4 reserved
 * tracks. The generic MITS description in ACOPY.ASM lists tracks 0–5 as system tracks on CP/M minidisks, which does
 * not apply to these images.
 * <p>
 * Unlike the 8" layout, there is no extra skew below CP/M: the sector from the skew table (interleave 2 in emuStudio's
 * {@code cpm2-altair-minidisk-deramp} profile) is the slot on the track, and data-track headers store it.
 *
 * @see <a href="https://deramp.com/downloads/altair/software/utilities/floppy_disk/ACOPY.ASM">ACOPY.ASM
 * (M. Eberhard), "DISK FORMATS": MITS 8" and minidisk sector layouts</a>
 * @see <a href="https://www.emustudio.net/documentation/user/altair8800/88-dcdd#sector-operations-sectorops">
 * 88-DCDD user documentation, "Sector operations"</a>
 */
public class AltairMinidiskDeramp implements SectorOps {
    /**
     * Raw sector size of an Altair minidisk.
     */
    public static final int SECTOR_SIZE = 137;
    /**
     * Shared instance; the class has no state.
     */
    public static final SectorOps INSTANCE = new AltairMinidiskDeramp();

    private static final int FIRST_DATA_TRACK = 4;
    private static final int SYSTEM_RECORD_OFFSET = 3;
    private static final int DATA_RECORD_OFFSET = 7;

    @Override
    public int minimumSectorSize() {
        return SECTOR_SIZE;
    }

    @Override
    public ByteBuffer toSector(ByteBuffer record, Position position) {
        return toSector(record, position, position.sector);
    }

    @Override
    public ByteBuffer toSector(ByteBuffer record, Position position, int physicalSector) {
        record.limit(RECORD_SIZE);
        record.position(0);

        int checksum = 0;
        int count = record.remaining();
        for (int i = 0; i < count; i++) {
            checksum = (checksum + record.get()) & 0xFF;
        }
        record.flip();

        ByteBuffer sector = ByteBuffer.allocate(SECTOR_SIZE);
        sector.put((byte) (position.track | 0x80));

        if (position.track < FIRST_DATA_TRACK) {
            sector.put((byte) 0);
            sector.put((byte) 1);

            sector.put(record);
            sector.put((byte) 0xFF);
            sector.put((byte) checksum);
        } else {
            sector.put((byte) physicalSector);
            sector.put(4, (byte) checksum);
            sector.position(DATA_RECORD_OFFSET);
            sector.put(record);
            sector.put((byte) 0xFF);
        }

        record.position(0);
        sector.position(0);
        sector.limit(sector.capacity());
        return sector;
    }

    @Override
    public ByteBuffer toRecord(ByteBuffer sector, Position position) {
        byte[] record = new byte[RECORD_SIZE];

        sector.position(position.track < FIRST_DATA_TRACK ? SYSTEM_RECORD_OFFSET : DATA_RECORD_OFFSET);
        sector.get(record);
        sector.position(0);
        return ByteBuffer.wrap(record);
    }
}
