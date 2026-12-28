/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.sectorops.SectorOps;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.*;

import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;
import static net.emustudio.emulib.io.cpmfs.CpmFileSystem.STATUS_UNUSED;

/**
 * Reads and writes CP/M records and blocks in a disk image file.
 * <p>
 * CP/M reads and writes 128-byte records ({@link CpmFormat#RECORD_SIZE}) grouped into allocation blocks. A disk
 * image stores raw sectors instead. A raw sector can be larger than a record and can carry controller-specific
 * headers, checksums and stop bytes. This class finds the byte offset of a {@link Position} using
 * {@link CpmFormat#positionToOffset(Position)}, and converts between records and raw sectors using the format's
 * {@link SectorOps}. It does not interpret the directory; {@link CpmFileSystem} does.
 * <p>
 * An instance works in one of two modes:
 * <ul>
 *   <li><b>Direct</b> ({@link #DriveIO(Path, CpmFormat, OpenOption...)}): every write goes straight to the file,
 *   and {@link #close()} closes the file. Use it for an image that no emulated drive has mounted.</li>
 *   <li><b>Staged</b> ({@link #forMountedImage(CpmFormat, FileChannel)}): writes stay in memory until
 *   {@link #commit()}. A host-side change, such as saving a file, writes data blocks first and directory entries
 *   after them. Staging lets that change reach an image used by the emulated computer completely or not at all.</li>
 * </ul>
 * <p>
 * Reads do not verify checksums, stop bytes or other sector headers, so images with damaged or non-standard
 * headers can still be read.
 */
public class DriveIO implements AutoCloseable {
    /**
     * CP/M format of the image.
     */
    public final CpmFormat cpmFormat;

    /**
     * Sector layout of the image; the same as {@code cpmFormat.sectorOps}.
     */
    public final SectorOps sectorOps;

    private final FileChannel channel;
    // Staged raw sectors by byte offset in the image; null in direct mode.
    private final Map<Long, ByteBuffer> pendingWrites;

    /**
     * Opens a disk image in direct mode.
     *
     * @param imageFile   disk image file
     * @param cpmFormat   CP/M format of the image
     * @param openOptions options passed to {@link FileChannel#open(Path, OpenOption...)}; without
     *                    {@link java.nio.file.StandardOpenOption#WRITE WRITE}, the image is read-only
     * @throws IOException if the file cannot be opened
     */
    public DriveIO(Path imageFile, CpmFormat cpmFormat, OpenOption... openOptions) throws IOException {
        this(Objects.requireNonNull(cpmFormat, "CP/M format is required"), FileChannel.open(Objects.requireNonNull(imageFile, "Image file is not set"), openOptions), null);
    }

    private DriveIO(CpmFormat cpmFormat, FileChannel channel, Map<Long, ByteBuffer> pendingWrites) {
        this.cpmFormat = cpmFormat;
        this.sectorOps = cpmFormat.sectorOps;
        this.channel = channel;
        this.pendingWrites = pendingWrites;
    }

    /**
     * Creates a staged instance over a channel opened by a mounted drive.
     * <p>
     * Writes stay in memory until {@link #commit()}. Reads return staged sectors first, so later steps of one
     * operation see the writes of earlier steps. If the operation fails before {@code commit()}, the image is not
     * changed. {@link #close()} does not close the channel, because the drive that opened and locked it still uses
     * it.
     *
     * @param format  CP/M format of the image
     * @param channel open channel to the image; it must stay open until {@link #commit()} returns
     * @return staged drive I/O
     */
    public static DriveIO forMountedImage(CpmFormat format, FileChannel channel) {
        return new DriveIO(format, channel, new LinkedHashMap<>());
    }

    /**
     * Creates a new disk image file with an empty CP/M directory.
     * <p>
     * First, the whole image is filled with {@code E5h}, which is the status byte of an unused directory entry
     * ({@link CpmFileSystem#STATUS_UNUSED}). This leaves the directory empty. Then every record of the data area,
     * from block 0 to block DSM, is written again through the format's {@link SectorOps}. Some BIOSes verify sector
     * headers, stop bytes and checksums on every read, including reads of an empty directory, and would reject a raw
     * {@code E5h} sector. The reserved (system) tracks keep the plain {@code E5h} fill, so the image cannot boot.
     * <p>
     * The file must not exist. If formatting fails, the partially written file is deleted.
     *
     * @param imageFile disk image file to create
     * @param cpmFormat CP/M format with the geometry and sector layout
     * @throws java.nio.file.FileAlreadyExistsException if the file already exists
     * @throws IOException                              if the file cannot be written
     */
    public static void format(Path imageFile, CpmFormat cpmFormat) throws IOException {
        long fileSize = cpmFormat.imageSize();
        ByteBuffer unused = ByteBuffer.allocate(8192);
        Arrays.fill(unused.array(), (byte) STATUS_UNUSED);

        DriveIO io = new DriveIO(imageFile, cpmFormat, CREATE_NEW, WRITE);
        try (FileChannel channel = io.channel) {
            for (long remaining = fileSize; remaining > 0; remaining -= unused.capacity()) {
                unused.clear().limit((int) Math.min(remaining, unused.capacity()));
                while (unused.hasRemaining()) {
                    channel.write(unused);
                }
            }

            // Some BIOSes check sector headers, stop bytes and checksums even on an empty disk.
            unused.clear().limit(CpmFormat.RECORD_SIZE);
            Position position = cpmFormat.blockToPosition(0);
            long records = cpmFormat.dataRecordCount();
            for (long i = 0; i < records; i++) {
                io.writeRecord(position, unused);
                position.next(cpmFormat.dpb.spt);
            }
        } catch (IOException | RuntimeException failure) {
            try {
                Files.deleteIfExists(imageFile);
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    /**
     * Reads one CP/M record.
     * <p>
     * Reads the raw sector at the position and extracts the record using
     * {@link SectorOps#toRecord(ByteBuffer, Position)}. In staged mode, a staged sector is read instead of the file.
     * The returned record never shares bytes with a staged sector, so changing it does not change a pending write.
     * Checksums and headers are not verified.
     *
     * @param position track and logical sector of the record
     * @return record data, at most {@link CpmFormat#RECORD_SIZE} bytes
     * @throws IOException if the sector cannot be read, for example because the image ends before it
     */
    public ByteBuffer readRecord(Position position) throws IOException {
        long offset = cpmFormat.positionToOffset(position);
        ByteBuffer staged = pendingWrites == null ? null : pendingWrites.get(offset);
        ByteBuffer sector = staged == null ? readBytes(offset, cpmFormat.sectorSize) : copy(staged);
        ByteBuffer record = sectorOps.toRecord(sector, position);
        // DUMMY sector ops return the whole sector, which can be longer than a record
        return record.limit(Math.min(record.limit(), record.position() + CpmFormat.RECORD_SIZE));
    }

    /**
     * Writes one CP/M record.
     * <p>
     * The record is encoded into a raw sector using {@link SectorOps#toSector(ByteBuffer, Position, int)}. The
     * encoder also receives the translated sector number from the format's skew table, because some layouts store
     * it in the sector header. A sector shorter than {@link CpmFormat#sectorSize}, such as the last record of a file
     * from {@link SectorOps#DUMMY}, is filled up with zeros, so no stale bytes of an earlier file stay after it.
     * <p>
     * In staged mode, the sector is copied, so the caller can reuse {@code data} before {@link #commit()}. A record
     * equal to the current record at the position is not written. Encoding rebuilds the
     * whole sector header, so rewriting an unchanged record could replace header bytes written by the guest BIOS.
     * Skipping it also keeps {@link #commit()} limited to sectors that really change.
     *
     * @param position track and logical sector of the record
     * @param data     record data, up to {@link CpmFormat#RECORD_SIZE} bytes
     * @throws IOException if the sector cannot be written
     */
    public void writeRecord(Position position, ByteBuffer data) throws IOException {
        long offset = cpmFormat.positionToOffset(position);
        if (pendingWrites != null && (pendingWrites.containsKey(offset) || offset + cpmFormat.sectorSize <= channel.size())
                && readRecord(position).equals(data)) return;
        int translatedSector = cpmFormat.sectorSkewTable[position.sector];
        ByteBuffer sector = sectorOps.toSector(data.duplicate(), position, translatedSector);
        if (sector.remaining() < cpmFormat.sectorSize) {
            sector = ByteBuffer.allocate(cpmFormat.sectorSize).put(sector).rewind();
        }
        if (pendingWrites == null) {
            writeBytes(offset, sector);
        } else {
            pendingWrites.put(offset, copy(sector));
        }
    }

    // DUMMY sector ops return a view of the record, so a staged sector must not share bytes with the caller
    private static ByteBuffer copy(ByteBuffer sector) {
        return ByteBuffer.allocate(sector.remaining()).put(sector.duplicate()).flip();
    }

    /**
     * Reads all records of an allocation block.
     * <p>
     * CP/M places a block on consecutive logical sectors, continuing on the next track when a track ends. The skew
     * applies to each record separately, so the records of one block are usually not adjacent in the image.
     *
     * @param blockNumber block number, from 0 to DSM
     * @return the block's records, in order
     * @throws IOException if a sector cannot be read
     */
    public List<ByteBuffer> readBlock(int blockNumber) throws IOException {
        Position position = cpmFormat.blockToPosition(blockNumber);
        List<ByteBuffer> block = new ArrayList<>();
        for (int counter = 0; counter < cpmFormat.recordsPerBlock; counter++) {
            block.add(readRecord(position));
            position.next(cpmFormat.dpb.spt);
        }
        return block;
    }

    /**
     * Writes records to an allocation block, starting with its first record.
     * <p>
     * A file's last block can be partly used, so fewer records than {@link CpmFormat#recordsPerBlock} may be
     * given. The remaining records of the block are not changed.
     *
     * @param blockNumber block number, from 0 to DSM
     * @param records     records to write, in order
     * @throws IOException              if a sector cannot be written
     * @throws IllegalArgumentException if there are more records than fit into a block
     */
    public void writeBlock(int blockNumber, List<ByteBuffer> records) throws IOException {
        if (records.size() > cpmFormat.recordsPerBlock) {
            throw new IllegalArgumentException("Too many sectors per block");
        }

        Position position = cpmFormat.blockToPosition(blockNumber);
        for (ByteBuffer record : records) {
            writeRecord(position, record);
            position.next(cpmFormat.dpb.spt);
        }
    }

    /**
     * Writes staged sectors to the image and forces them to the storage device.
     * <p>
     * The current content of every staged sector is saved first. If a write fails, the saved content is written
     * back and the file is truncated to its original size, so the image does not keep a half-written change. If
     * this rollback also fails, the thrown exception says the image could not be rolled back. Does nothing in
     * direct mode.
     *
     * @throws IOException if the staged sectors cannot be written
     */
    public void commit() throws IOException {
        if (pendingWrites == null || pendingWrites.isEmpty()) return;

        long originalSize = channel.size();
        Map<Long, ByteBuffer> originals = new LinkedHashMap<>();
        for (var entry : pendingWrites.entrySet()) {
            long offset = entry.getKey();
            int count = (int) Math.min(entry.getValue().remaining(), Math.max(0, originalSize - offset));
            if (count > 0) originals.put(offset, readBytes(offset, count));
        }
        try {
            for (var entry : pendingWrites.entrySet()) writeBytes(entry.getKey(), entry.getValue().duplicate());
            channel.force(true);
        } catch (IOException failure) {
            try {
                for (var entry : originals.entrySet()) writeBytes(entry.getKey(), entry.getValue());
                channel.truncate(originalSize);
                channel.force(true);
            } catch (IOException rollbackFailure) {
                var uncertain = new IOException("Disk write failed and could not be rolled back", failure);
                uncertain.addSuppressed(rollbackFailure);
                throw uncertain;
            }
            throw failure;
        }
        pendingWrites.clear();
    }

    private ByteBuffer readBytes(long offset, int count) throws IOException {
        ByteBuffer data = ByteBuffer.allocate(count);
        while (data.hasRemaining()) {
            if (channel.read(data, offset + data.position()) <= 0) {
                throw new IOException("Could not read disk image at byte " + offset);
            }
        }
        return data.flip();
    }

    private void writeBytes(long offset, ByteBuffer data) throws IOException {
        while (data.hasRemaining()) {
            int written = channel.write(data, offset);
            if (written <= 0) throw new IOException("Could not write disk image at byte " + offset);
            offset += written;
        }
    }

    /**
     * Closes the image file in direct mode.
     * <p>
     * In staged mode, the channel belongs to the mounted drive and stays open. Writes that were not committed are
     * dropped.
     *
     * @throws IOException if the file cannot be closed
     */
    @Override
    public void close() throws IOException {
        if (pendingWrites == null) channel.close();
    }
}
