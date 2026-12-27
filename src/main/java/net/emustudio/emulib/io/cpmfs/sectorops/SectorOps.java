/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.sectorops;

import net.emustudio.emulib.io.cpmfs.Position;

import java.nio.ByteBuffer;
import java.util.Locale;

import static net.emustudio.emulib.io.cpmfs.CpmFormat.RECORD_SIZE;

/**
 * Converts between CP/M records and the raw sectors stored in a disk image.
 * <p>
 * CP/M itself only knows 128-byte records. How a record is stored in a physical sector is decided by the BIOS of the
 * particular system. The Altair 8800 floppy controllers (88-DCDD, 88-MDS) have no sector buffer or formatter; the
 * BIOS reads and writes all 137 bytes of a hard-sectored sector, including a header, the 128-byte record, a stop byte
 * and a checksum. Disk images of those systems store the whole 137-byte sector, so the record has to be taken out
 * of it when reading, and a header and checksum have to be built when writing, because guest software can check
 * them.
 * <p>
 * A record goes through these steps on its way to the image:
 * <ol>
 *   <li>The logical sector ({@link Position#sector}) is translated with the format's skew table, as the BIOS
 *   {@code SECTRAN} routine does ({@link net.emustudio.emulib.io.cpmfs.CpmFormat#sectorSkewTable}).</li>
 *   <li>{@link #physicalSector(int, int)} maps the translated sector to the slot in the track. Layouts that apply
 *   their own skew below CP/M use it.</li>
 *   <li>{@link #toSector(ByteBuffer, Position, int)} builds the raw sector.</li>
 * </ol>
 * Reading uses only {@link #toRecord(ByteBuffer, Position)}. It does not verify checksums, so images with damaged
 * checksums can still be read.
 * <p>
 * Implementations are selected by the {@code sectorOps} name in the format catalog; see {@link #fromString(String)}.
 *
 * @see <a href="https://www.emustudio.net/documentation/user/altair8800/88-dcdd#sector-operations-sectorops">
 * 88-DCDD user documentation, "Sector operations"</a>
 */
public interface SectorOps {
    /**
     * Stores the record unchanged at the start of the sector, for images that contain plain 128-byte records.
     * <p>
     * The sector is returned as it is. {@link net.emustudio.emulib.io.cpmfs.DriveIO} fills the rest of the sector
     * with zeros, so the bytes after the end of a file and after the record in a bigger sector are 0.
     */
    SectorOps DUMMY = new SectorOps() {
        @Override
        public ByteBuffer toSector(ByteBuffer record, Position position) {
            return record;
        }

        @Override
        public ByteBuffer toRecord(ByteBuffer sector, Position position) {
            return sector;
        }
    };

    /**
     * Finds sector operations by their name in the format catalog.
     * <p>
     * Supported names are {@code dummy}, {@code altair-floppy-mits}, {@code altair-floppy-deramp} and
     * {@code altair-minidisk-deramp}. Case is ignored. An unknown name is an error rather than {@link #DUMMY}: a
     * misspelled name would otherwise read garbage from an Altair image and corrupt it on write.
     *
     * @param name sector operations name
     * @return sector operations
     * @throws IllegalArgumentException if the name is unknown
     */
    static SectorOps fromString(String name) {
        switch (name.toLowerCase(Locale.ENGLISH)) {
            case "dummy":
                return DUMMY;
            case "altair-floppy-mits":
                return Altair8mits.INSTANCE;
            case "altair-floppy-deramp":
                return Altair8deramp.INSTANCE;
            case "altair-minidisk-deramp":
                return AltairMinidiskDeramp.INSTANCE;
            default:
                throw new IllegalArgumentException("Unknown sector operations '" + name + "'; expected dummy, "
                        + "altair-floppy-mits, altair-floppy-deramp or altair-minidisk-deramp");
        }
    }

    /**
     * Returns the size of the smallest raw sector which can hold a record in this layout.
     *
     * @return size in bytes; by default the size of a record
     */
    default int minimumSectorSize() {
        return RECORD_SIZE;
    }

    /**
     * Encodes a record into a raw sector.
     * <p>
     * The record buffer has a capacity of {@link net.emustudio.emulib.io.cpmfs.CpmFormat#RECORD_SIZE} bytes. Its
     * limit can be lower for the last record of a file; the bytes after the limit are zero.
     *
     * @param record   CP/M record
     * @param position track and logical sector of the record
     * @return raw sector, with the position at 0 and the limit at the end of the data to write; a sector shorter than
     * {@code sectorSize} is filled up with zeros
     */
    ByteBuffer toSector(ByteBuffer record, Position position);

    /**
     * Encodes a record into a raw sector, when the header must contain the sector number from the skew table.
     * <p>
     * {@link net.emustudio.emulib.io.cpmfs.DriveIO} always calls this method. The default ignores the translated
     * sector.
     *
     * @param record           CP/M record; see {@link #toSector(ByteBuffer, Position)}
     * @param position         track and logical sector of the record
     * @param translatedSector sector number from the format's skew table, starting at 0
     * @return raw sector
     */
    default ByteBuffer toSector(ByteBuffer record, Position position, int translatedSector) {
        return toSector(record, position);
    }

    /**
     * Maps a translated sector to the slot of the sector within the track in the image.
     * <p>
     * The default returns the translated sector, which is right when all skew is in the format's skew table.
     *
     * @param track            track number
     * @param translatedSector sector number from the format's skew table, starting at 0
     * @return slot within the track, from 0 to {@code driveSpt - 1}
     */
    default int physicalSector(int track, int translatedSector) {
        return translatedSector;
    }

    /**
     * Extracts the 128-byte record from a raw sector. Header and checksum are not verified.
     *
     * @param sector   raw sector of {@code sectorSize} bytes
     * @param position track and logical sector of the record
     * @return record
     */
    ByteBuffer toRecord(ByteBuffer sector, Position position);
}
