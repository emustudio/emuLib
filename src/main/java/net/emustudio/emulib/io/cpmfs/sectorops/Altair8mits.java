/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.sectorops;

import net.emustudio.emulib.io.cpmfs.Position;

import net.jcip.annotations.NotThreadSafe;
import java.nio.ByteBuffer;

import static net.emustudio.emulib.io.cpmfs.CpmFormat.RECORD_SIZE;

/**
 * 137-byte Altair 8" floppy sectors as used by the CP/M 2.2 BIOS of the original SIMH Altair simulator, such as
 * {@code altcpm.dsk} from the SIMH Altair software kit.
 * <p>
 * The Altair 88-DCDD controller transfers every byte of a 137-byte hard-sectored sector to software, so each CP/M
 * BIOS for the Altair chose its own sector layout. The SIMH BIOS keeps the record at bytes 3–130 on every track and
 * does not check the other bytes. In {@code altcpm.dsk}, data-track sectors hold track | {@code 80h} in byte 0, but
 * the other bytes are leftover buffer contents, with no stop byte or valid checksum.
 * {@link #toRecord(ByteBuffer, Position)} therefore reads only bytes 3–130.
 * <p>
 * When writing, this class fills the other bytes in MITS style (byte offsets start at 0):
 * <table>
 *   <caption>Sector written by this class</caption>
 *   <tr><th>Byte</th><th>Content</th></tr>
 *   <tr><td>0</td><td>track number | {@code 80h}</td></tr>
 *   <tr><td>1</td><td>{@code (logical sector * 17) mod 32}</td></tr>
 *   <tr><td>2</td><td>0</td></tr>
 *   <tr><td>3–130</td><td>record</td></tr>
 *   <tr><td>131</td><td>stop byte {@code FFh}</td></tr>
 *   <tr><td>132</td><td>checksum: low byte of the sum of the 128 record bytes</td></tr>
 *   <tr><td>133–136</td><td>0</td></tr>
 * </table>
 * Byte 1 follows the MITS data-track header, which stores the sector skewed by 17. With skew factor 17, as in
 * emuStudio's {@code cpm2-simh} profile, it equals the slot of the sector in the track.
 * <p>
 * The layout differs from the one used by MITS Disk BASIC and Altair DOS. There, only tracks 0–5 store the data at
 * offset 3; tracks 6–76 store it at offset 7, with the checksum at offset 4. {@link Altair8deramp} implements that
 * split for DeRamp CP/M 3 images.
 *
 * @see <a href="https://simh.trailing-edge.com/software.html">SIMH software kits ("CP/M and DOS for the MITS Altair
 * 8800", {@code ceoaltair.zip})</a>
 * @see <a href="https://github.com/open-simh/simh/blob/master/ALTAIR/altair_dsk.c">SIMH Altair 88-DCDD
 * controller</a>
 * @see <a href="https://deramp.com/downloads/altair/software/utilities/floppy_disk/ACOPY.ASM">ACOPY.ASM
 * (M. Eberhard), "DISK FORMATS": MITS 8" and minidisk sector layouts</a>
 * @see <a href="https://retrocmp.de/hardware/altair-8800/altair-floppy.htm">Altair 8" floppy sector format</a>
 */
@NotThreadSafe
public class Altair8mits implements SectorOps {
    /**
     * Raw sector size of an Altair 8" floppy.
     */
    public static final int SECTOR_SIZE = 137;
    /**
     * Shared instance.
     */
    public static final SectorOps INSTANCE = new Altair8mits();

    @Override
    public int minimumSectorSize() {
        return SECTOR_SIZE;
    }

    @Override
    public ByteBuffer toSector(ByteBuffer record, Position position) {
        record.limit(RECORD_SIZE);
        record.position(0);

        ByteBuffer sector = ByteBuffer.allocate(SECTOR_SIZE); // sector length >= RECORD_SIZE
        sector.put((byte) (position.track | 0x80)); // Track Number, with MSB set (the sync bit)
        sector.put((byte) ((position.sector * 17) % 32)); // MITS interleave of the logical sector
        sector.put((byte) 0);
        sector.put(record);

        record.flip();
        int checksum = 0;
        int count = record.remaining();
        for (int i = 0; i < count; i++) {
            checksum = (checksum + record.get()) & 0xFF;
        }
        sector.put((byte) 0xFF); // stop byte
        sector.put((byte) checksum);

        record.position(0);
        sector.position(0);
        sector.limit(sector.capacity());
        return sector;
    }

    @Override
    public ByteBuffer toRecord(ByteBuffer sector, Position position) {
        sector.position(3);
        byte[] record = new byte[RECORD_SIZE];
        sector.get(record);
        sector.position(0);
        return ByteBuffer.wrap(record);
    }
}
