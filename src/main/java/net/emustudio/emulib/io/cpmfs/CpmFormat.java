/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.sectorops.SectorOps;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;
import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.RAW_BLOCK_POINTERS_COUNT;

/**
 * Layout of a CP/M disk image.
 * <p>
 * A CP/M disk does not describe itself. The BIOS of each system holds a Disk Parameter Header with the skew table
 * and a {@link DiskParameterBlock}, and the same bytes on disk mean different things under different parameters.
 * To read an image outside its original system, these parameters must therefore be supplied from outside, like the
 * {@code diskdefs} file of cpmtools. A format combines:
 * <ul>
 *   <li>the disk parameter block: record, block and directory geometry as CP/M sees it;</li>
 *   <li>the skew table, which the BIOS {@code SECTRAN} routine would apply;</li>
 *   <li>the raw sector size and {@link SectorOps}, which say how a record is stored in a raw sector of the image;</li>
 *   <li>the variants of directory fields: the meaning of Bc and the timestamp format.</li>
 * </ul>
 * <p>
 * The image is assumed to store every track as {@code driveSpt} raw sectors of {@link #sectorSize} bytes, one
 * CP/M record per raw sector. Deblocking, where one physical sector holds several records, is not supported.
 * <p>
 * Formats are usually loaded from a YAML catalog with {@link #load(Path)}.
 *
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) man page</a>
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 directory format</a>
 * @see DiskParameterBlock
 */
public class CpmFormat {
    /**
     * Size of a single CP/M logical record (always 128 bytes in all CP/M versions).
     */
    public static final int RECORD_SIZE = 128;

    /**
     * Number of 32-byte directory entries that fit into one 128-byte record.
     */
    public static final int ENTRIES_PER_RECORD = RECORD_SIZE / ENTRY_SIZE;

    /**
     * Format name from the catalog, such as {@code cpm2-simh}.
     */
    public final String id;

    /**
     * The CP/M Disk Parameter Block describing the logical disk geometry.
     */
    public final DiskParameterBlock dpb;

    /**
     * Block size in bytes, computed as {@code RECORD_SIZE * (BLM + 1)}. CP/M allows 1024, 2048, 4096, 8192 and
     * 16384.
     */
    public final int blockSize;

    /**
     * Blocks reserved for the directory, in increasing order, decoded from AL0/AL1 in the Disk Parameter Block.
     * The BDOS marks these blocks as used when it logs a drive in, so they are never given to a file.
     */
    public final List<Integer> directoryBlocks;

    /**
     * Whether block pointers in directory entries are stored as 16-bit words ({@code true})
     * or 8-bit bytes ({@code false}). This is determined by whether the highest block number
     * (DSM) exceeds 255.
     */
    public final boolean blockPointerIsWord;

    /**
     * Number of 128-byte logical records that fit into one block ({@code BLM + 1}).
     */
    public final int recordsPerBlock;

    /**
     * Number of 32-byte directory entries that fit into one block.
     */
    public final int entriesPerBlock;

    /**
     * Number of usable block pointers per directory entry. Each entry has 16 raw bytes for block pointers;
     * if pointers are words (16-bit), this is 8; if bytes (8-bit), this is 16.
     */
    public final int blockPointersCount;

    /**
     * Total number of tracks on the disk, including reserved (system/boot) tracks.
     * Computed from the total data capacity and the number of reserved tracks.
     */
    public final int tracks;

    /**
     * Physical (raw) sector size in bytes as used by the drive hardware.
     * This may differ from the CP/M logical record size of 128 bytes.
     */
    public final int sectorSize;

    /**
     * Sector skew factor, or {@code null} if an explicit skew table is used instead.
     * <p>
     * Skew spreads consecutive logical sectors over a track, so the computer has time to process a sector before
     * the next one passes under the head. A skew of 1 means no interleave.
     */
    public final Integer sectorSkew;

    /**
     * Translates each logical sector of a track (index) to a sector number, starting at 0, as the skew table of
     * the BIOS does. {@link SectorOps#physicalSector(int, int)} can map that number further.
     * <p>
     * Computed from {@link #sectorSkew}, or given directly by the configuration when the BIOS table is not a
     * simple interleave.
     */
    public final int[] sectorSkewTable;

    /**
     * How records are stored in raw sectors. Altair floppies, for example, wrap each record in a header and a
     * checksum.
     */
    public final SectorOps sectorOps;

    /**
     * If {@code true}, the Bc (byte count) field of a file entry is the number of <em>unused</em> bytes in the last
     * record rather than the number of used bytes. cpm(5) describes this for ISX, and cpmtools selects it with
     * {@code os isx} in diskdefs. Other systems store used bytes, or 0 for a full record.
     *
     * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – directory entries</a>
     * @see <a href="https://manpages.debian.org/testing/cpmtools/diskdefs.5.en.html">diskdefs(5)</a>
     * @see net.emustudio.emulib.io.cpmfs.entry.CpmFile#bc
     */
    public final boolean bcInterpretsAsUnused;

    /**
     * How the disk stores file timestamps. It also decides which directory entries are reserved for timestamps and
     * must not be used for files.
     */
    public final DateFormat dateFormat;

    /**
     * Constructs a new CP/M disk format.
     *
     * @param id                   format identifier string
     * @param dpb                  the Disk Parameter Block
     * @param sectorSize           physical sector size in bytes
     * @param sectorSkew           sector skew factor (must be {@code null} if skew table is non-empty)
     * @param sectorSkewTable      explicit skew table (must be empty if sectorSkew is non-null)
     * @param sectorOps            sector encode/decode operations
     * @param bcInterpretsAsUnused whether the Bc field counts unused bytes (ISX format)
     * @param dateFormat           date stamping format
     * @throws IllegalArgumentException if both sectorSkew and a non-empty sectorSkewTable are provided, if the skew is
     *                                  not positive, if the skew table does not give each of the {@code spt} logical
     *                                  sectors its own number from 0 to {@code driveSpt - 1}, or if a sector is too
     *                                  small for the sector operations
     */
    public CpmFormat(String id,
                     DiskParameterBlock dpb,
                     int sectorSize,
                     Integer sectorSkew,
                     List<Integer> sectorSkewTable,
                     SectorOps sectorOps,
                     boolean bcInterpretsAsUnused,
                     DateFormat dateFormat) {
        Objects.requireNonNull(sectorSkewTable, "sector skew table must be defined");
        if (sectorSkew != null && !sectorSkewTable.isEmpty()) {
            throw new IllegalArgumentException("sector skew and skew table cannot be defined at the same time");
        }
        if (sectorSkew != null && sectorSkew <= 0) {
            throw new IllegalArgumentException("sector skew must be positive, but is " + sectorSkew);
        }

        this.id = Objects.requireNonNull(id, "Unknown CP/M disk format ID");
        this.dpb = Objects.requireNonNull(dpb, "Unknown CP/M disk parameter block");
        this.sectorOps = Objects.requireNonNull(sectorOps, "Unknown disk sector ops");
        this.dateFormat = Objects.requireNonNull(dateFormat, "Unknown date format");
        this.sectorSkew = sectorSkew;

        // Compute or use the provided sector skew table
        if (sectorSkew != null) {
            this.sectorSkewTable = computeSectorSkewTable(sectorSkew, dpb.spt);
        } else if (!sectorSkewTable.isEmpty()) {
            this.sectorSkewTable = sectorSkewTable.stream().mapToInt(Integer::intValue).toArray();
        } else {
            // No skew configured: logical sector n is sector n
            this.sectorSkewTable = computeSectorSkewTable(1, dpb.spt);
        }
        checkSectorSkewTable(this.sectorSkewTable, dpb);
        if (sectorSize < sectorOps.minimumSectorSize()) {
            throw new IllegalArgumentException("sector size must be at least " + sectorOps.minimumSectorSize()
                    + " bytes, but is " + sectorSize);
        }

        // Block size = number of records per block * record size
        this.blockSize = RECORD_SIZE * (dpb.blm + 1);

        // Decode the AL0/AL1 directory allocation bitmap into a sorted list of block numbers.
        // AL0 and AL1 form a 16-bit bitmap where bit 15 (MSB of AL0) corresponds to block 0,
        // bit 14 to block 1, etc. A set bit means that block is reserved for the directory.
        //
        // Example:
        //   al0              al1
        //   b7b6b5b4b3b2b1b0 b7b6b5b4b3b2b1b0
        //    1 1 1 1 0 0 0 0  0 0 0 0 0 0 0 0
        // -> directory blocks = [0, 1, 2, 3]
        List<Integer> dblocks = new ArrayList<>();
        int tmpAl01 = ((dpb.al0 << 8) | dpb.al1) & 0xFFFF;
        for (int i = 0; i < 16; i++) {
            if ((tmpAl01 & 1) == 1) {
                dblocks.add(15 - i);
            }
            tmpAl01 = tmpAl01 >>> 1;
        }
        dblocks.sort(Integer::compareTo);

        this.directoryBlocks = Collections.unmodifiableList(dblocks);
        // Block pointers are 16-bit words if the highest block number doesn't fit in a single byte
        this.blockPointerIsWord = dpb.dsm > 255;
        this.recordsPerBlock = (dpb.blm + 1);
        this.entriesPerBlock = blockSize / ENTRY_SIZE;
        this.blockPointersCount = RAW_BLOCK_POINTERS_COUNT / (blockPointerIsWord ? 2 : 1);
        this.sectorSize = sectorSize;

        // Total tracks = data tracks + reserved (system/boot) tracks
        this.tracks = Math.toIntExact(dpb.ofs + (dataRecordCount() + dpb.spt - 1) / dpb.spt);
        this.bcInterpretsAsUnused = bcInterpretsAsUnused;
    }

    // Two logical sectors with the same number would overwrite each other
    private static void checkSectorSkewTable(int[] skewTable, DiskParameterBlock dpb) {
        if (skewTable.length != dpb.spt) {
            throw new IllegalArgumentException("sector skew table must have " + dpb.spt + " sectors, but has "
                    + skewTable.length);
        }
        Set<Integer> sectors = new HashSet<>();
        for (int sector : skewTable) {
            if (sector < 0 || sector >= dpb.driveSpt) {
                throw new IllegalArgumentException("sector " + sector + " is not from 0 to " + (dpb.driveSpt - 1));
            }
            if (!sectors.add(sector)) {
                throw new IllegalArgumentException("sector " + sector + " is in the skew table more than once");
            }
        }
    }

    /**
     * Computes a skew table from a skew factor, using the same algorithm as cpmtools.
     * <p>
     * Each logical sector goes {@code sectorSkew} sectors after the previous one, modulo the track length. If that
     * sector is already taken, which happens when the skew and the track length have a common factor, the next free
     * sector is used.
     *
     * @param sectorSkew      the interleave factor (e.g. 1 = no interleave, 2 = every other sector)
     * @param sectorsPerTrack total number of sectors on one track
     * @return the computed skew table
     */
    private static int[] computeSectorSkewTable(int sectorSkew, int sectorsPerTrack) {
        int[] skewTable = new int[sectorsPerTrack];
        int currentSkew = 0;
        for (int sector = 0; sector < sectorsPerTrack; sector++) {
            // Find the next unused physical sector number
            while (true) {
                int k = 0;
                while (k < sector && skewTable[k] != currentSkew) {
                    k++;
                }
                if (k < sector) {
                    // currentSkew is already assigned to an earlier logical sector; try the next one
                    currentSkew = (currentSkew + 1) % sectorsPerTrack;
                } else {
                    break;
                }
            }
            skewTable[sector] = currentSkew;
            // Advance by the skew factor for the next logical sector
            currentSkew = (currentSkew + sectorSkew) % sectorsPerTrack;
        }
        return skewTable;
    }

    /**
     * Loads all formats from a YAML catalog file.
     * <p>
     * The catalog has a top-level list {@code format}, possibly missing or empty:
     * <pre>{@code
     * format:
     *   - id: altair-floppy-mits       # required
     *     sectorSize: 137              # required
     *     sectorSkew: 17               # or a list in sectorSkewTable; without both, sectors are not interleaved
     *     sectorOps: altair-floppy-mits # name of sector operations, default dummy
     *     dateFormat: NOT_USED         # name of a DateFormat constant, default NOT_USED
     *     bcInterpretsAsUnused: false  # default false
     *     dpb:                         # required; numbers can be hexadecimal
     *       driveSpt: 32
     *       spt: 32
     *       bsh: 3                     # or blm
     *       dsm: 254
     *       drm: 255
     *       al0: 0xFF
     *       al1: 0
     *       ofs: 6
     *       exm: 0                     # optional, see DiskParameterBlock.exm
     * }</pre>
     *
     * @param file catalog file, in UTF-8
     * @return formats in the order of the file
     * @throws IllegalArgumentException if the file cannot be read or contains an invalid format
     */
    public static List<CpmFormat> load(Path file) {
        try {
            return CatalogMap.parse(Files.readString(file)).getMaps("format").stream()
                    .map(CpmFormat::fromCatalog)
                    .collect(Collectors.toList());
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Could not load CP/M formats from " + file + ": " + ex.getMessage(), ex);
        }
    }

    private static CpmFormat fromCatalog(CatalogMap format) {
        OptionalInt sectorSkew = format.getOptionalInt("sectorSkew");
        return new CpmFormat(
                format.getString("id"),
                DiskParameterBlock.fromCatalog(format.getMap("dpb")),
                format.getInt("sectorSize"),
                sectorSkew.isPresent() ? sectorSkew.getAsInt() : null,
                format.getIntegers("sectorSkewTable"),
                format.getOptionalString("sectorOps").map(SectorOps::fromString).orElse(SectorOps.DUMMY),
                format.getOptionalBoolean("bcInterpretsAsUnused").orElse(false),
                format.getOptionalString("dateFormat").map(DateFormat::valueOf).orElse(DateFormat.NOT_USED)
        );
    }

    // Records in the data area: blocks 0 to DSM. Reserved tracks are not included.
    final long dataRecordCount() {
        return (dpb.dsm + 1L) * recordsPerBlock;
    }

    /**
     * Checks whether an image of the given size contains every directory sector of this format.
     * <p>
     * This is a quick check that an image can belong to the format before its directory is read. It does not require
     * the full {@link #imageSize()}.
     *
     * @param imageSize image size in bytes
     * @return {@code true} if all directory sectors lie within the image
     */
    public boolean hasDirectory(long imageSize) {
        if (directoryBlocks.isEmpty()) return false;
        for (int block : directoryBlocks) {
            Position position = blockToPosition(block);
            for (int record = 0; record < recordsPerBlock; record++) {
                if (positionToOffset(position) + sectorSize > imageSize) return false;
                position.next(dpb.spt);
            }
        }
        return true;
    }

    /**
     * Returns the size of a full image: {@link #tracks} tracks of {@code driveSpt} raw sectors.
     *
     * @return image size in bytes
     */
    public long imageSize() {
        return (long) tracks * sectorSize * dpb.driveSpt;
    }

    /**
     * Converts a record position to the byte offset of its raw sector in the image.
     * <p>
     * Tracks are stored one after another, each as {@code driveSpt} raw sectors. The sector is translated with
     * {@link #sectorSkewTable} and {@link SectorOps#physicalSector(int, int)} first:
     * {@code offset = track * driveSpt * sectorSize + slot * sectorSize}.
     *
     * @param position the track and (logical) sector position
     * @return absolute byte offset in the disk image
     */
    public long positionToOffset(Position position) {
        return (long) dpb.driveSpt * sectorSize * position.track + (long) sectorSize * physicalSector(position);
    }

    // Slot of the record's raw sector within its track
    int physicalSector(Position position) {
        return sectorOps.physicalSector(position.track, sectorSkewTable[position.sector]);
    }

    /**
     * Returns the position of the first record of a block.
     * <p>
     * Block numbers count from the first track after the OFS reserved tracks, so block 0 starts at sector 0 of track
     * OFS. Records of a block are consecutive logical sectors and can continue on the next track; see
     * {@link Position#next(int)}. Reserved tracks cannot be reached through block numbers, which keeps the boot
     * tracks out of reach of file operations.
     *
     * @param blockNumber block number, from 0 to DSM
     * @return position of the first record of the block
     * @throws IllegalArgumentException if blockNumber exceeds DSM
     */
    public Position blockToPosition(int blockNumber) {
        if (blockNumber > dpb.dsm) {
            throw new IllegalArgumentException("Too big block number");
        }
        int linearSector = blockNumber * recordsPerBlock + dpb.spt * dpb.ofs;
        int sector = linearSector % dpb.spt;
        int track = linearSector / dpb.spt;
        return new Position(track, sector);
    }

    /**
     * Describes the raw geometry of a full image, for example after {@link DriveIO#format} created one.
     *
     * @return image size, sector size, sectors per track and tracks, one per line
     */
    public String geometrySummary() {
        return String.join(System.lineSeparator(),
                "File size: " + imageSize(),
                "Sector size: " + sectorSize,
                "Sectors per track: " + dpb.driveSpt,
                "Tracks: " + tracks);
    }

    @Override
    public String toString() {
        return "CP/M Format:\n" +
                "  ID: " + id + "\n" +
                "  tracks: " + tracks + "\n" +
                "  sectors per track (cp/m): " + dpb.spt + "\n" +
                "  sectors per track (drive): " + dpb.driveSpt + "\n" +
                "  sector size: " + sectorSize + "\n" +
                "  sector skew:" + sectorSkew + "\n" +
                "  sector skew table:" + Arrays.toString(sectorSkewTable) + "\n" +
                "  block size: " + blockSize + "\n" +
                "  block pointer is word: " + blockPointerIsWord + "\n" +
                "  records per block: " + recordsPerBlock + "\n" +
                "  entries per block: " + entriesPerBlock + "\n" +
                "  directory blocks: " + directoryBlocks + "\n" +
                "  date format: " + dateFormat;
    }
}
