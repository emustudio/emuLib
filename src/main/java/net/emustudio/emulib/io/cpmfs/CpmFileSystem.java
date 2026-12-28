/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.entry.*;

import net.jcip.annotations.NotThreadSafe;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.text.Format;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static net.emustudio.emulib.io.cpmfs.CpmFormat.ENTRIES_PER_RECORD;
import static net.emustudio.emulib.io.cpmfs.CpmFormat.RECORD_SIZE;
import static net.emustudio.emulib.io.cpmfs.DateFormat.*;
import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;
import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.RAW_BLOCK_POINTERS_COUNT;
import static net.emustudio.emulib.io.cpmfs.entry.CpmNativeDate.*;
import static net.emustudio.emulib.io.cpmfs.entry.CpmPlusDiscLabel.STATUS_LABEL;


/**
 * Lists, reads, writes and removes files on a CP/M disk image.
 * <p>
 * CP/M keeps no allocation map on disk. The directory, stored in the blocks marked by AL0/AL1 in the
 * {@link DiskParameterBlock}, is the only record of which blocks are in use. Each file is described by one or more
 * 32-byte directory entries, called extents ({@link CpmFile}). An extent holds the file name, the extent number,
 * record and byte counts, and pointers to the file's allocation blocks. {@link CpmEntry} lists the other entry types.
 * <p>
 * File names are compared without regard to case, because the CP/M command processor converts names to upper
 * case. Most operations look at all user areas. {@link #readFileBytes(int, String)},
 * {@link #writeUserZeroFile(String, byte[])} and {@link #removeFile(int, String)} work in one user area.
 * <p>
 * Limitations:
 * <ul>
 *   <li>Existing files cannot be overwritten or extended.</li>
 *   <li>New files are written to user area 0 without attributes (read-only, system, archive).</li>
 *   <li>Timestamps are maintained only for {@link DateFormat#NATIVE} and {@link DateFormat#NATIVE2}.
 *   {@link DateFormat#DATE_STAMPER} timestamps in {@code !!!TIME&.DAT} are neither read nor updated.</li>
 *   <li>The reserved (system) tracks are never written.</li>
 * </ul>
 * <p>
 * Every change goes through {@link DriveIO}. To make a change on a mounted image all-or-nothing, use a staged
 * {@code DriveIO} and commit it after the operation.
 *
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc format</a>
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3 disc format</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) from cpmtools</a>
 */
@NotThreadSafe
public class CpmFileSystem {
    /**
     * Status byte of an unused or deleted directory entry. {@link DriveIO#format(java.nio.file.Path, CpmFormat)}
     * fills new images with it.
     */
    public final static int STATUS_UNUSED = 0xE5;
    // Highest user area in CP/M 2.2 and CP/M 3
    private final static int MAX_USER_NUMBER = 0x0F;
    private final static int PASSWORD_STATUS = 0x10; // status of a CP/M 3 password entry without the user number
    // A logical extent always covers 16 KiB, whatever the block size
    private static final int RECORDS_PER_LOGICAL_EXTENT = 16 * 1024 / RECORD_SIZE;

    // EX has 5 bits of the extent number and S2 has 6, so a file has at most 32 MiB
    private static final int MAX_EXTENT_NUMBER = 0x7FF;

    private final static Format format = DateTimeFormatter.ofPattern("dd-MMM-yy hh.mma").toFormat();

    /**
     * CP/M format of the image.
     */
    public final CpmFormat cpmFormat;
    private final DriveIO driveIO;

    // One directory entry covers (EXM + 1) logical extents. If EXM is below the maximum for the block size,
    // the entry fills up before all its block pointers are used. For example, DeRamp CP/M 3 has 2K blocks and
    // EXM = 0, so an entry uses only 8 of its 16 pointers.
    private final int maxBlocksPerExtent;

    /**
     * Creates a filesystem view of a disk image.
     *
     * @param driveIO access to the disk image; its CP/M format defines the layout
     */
    public CpmFileSystem(DriveIO driveIO) {
        this.driveIO = Objects.requireNonNull(driveIO);
        this.cpmFormat = driveIO.cpmFormat;
        int recordsPerExtent = (cpmFormat.dpb.exm + 1) * RECORDS_PER_LOGICAL_EXTENT;
        this.maxBlocksPerExtent = Math.min(cpmFormat.blockPointersCount, recordsPerExtent / cpmFormat.recordsPerBlock);
    }

    // Adds the used part of a record. A byte count of 0 means the whole record. It is negative if an entry has more unused
    // bytes than a record can have.
    private static void getContent(ByteBuffer buffer, int byteCount, List<byte[]> result) {
        byte[] b = new byte[Math.min(byteCount <= 0 ? RECORD_SIZE : byteCount, buffer.remaining())];
        buffer.get(b);
        result.add(b);
    }

    /**
     * Checks for an empty file whose name is blank and has only an extension, such as {@code .COM}.
     * <p>
     * Existing Altair images contain such entries, so {@link #validateDirectory()} must not reject them as a sign
     * of a wrong format.
     */
    private static boolean isEmptyExtensionOnlyFile(ByteBuffer entry) {
        // Existing Altair images can contain empty files named .COM, .HEX or .PRN.
        if ((entry.get(9) & 0x7F) == ' ') return false;
        for (int i = 2; i < 9; i++) {
            if ((entry.get(i) & 0x7F) != ' ') return false;
        }
        for (int i = 12; i < ENTRY_SIZE; i++) {
            if (entry.get(i) != 0) return false;
        }
        return true;
    }

    /**
     * Lists files in all user areas, one item per file.
     * <p>
     * Only the first extent of each file (entry number 0) is returned. Its sizes describe only that extent.
     *
     * @return the first extent of each file
     */
    public Stream<CpmFile> listExistingFiles() {
        return listValidFiles().filter(file -> file.entryNumber == 0);
    }

    /**
     * Checks whether a file exists in any user area. Case is ignored.
     *
     * @param fileName file name, such as {@code PIP.COM}
     * @return {@code true} if the file exists
     */
    public boolean exists(String fileName) {
        String name = findName(fileName, status -> status <= MAX_USER_NUMBER);
        return listExistingFiles().anyMatch(file -> file.getFileName().equalsIgnoreCase(name));
    }

    /**
     * Returns the CP/M 3 disc label.
     *
     * @return the label and its settings as text, or an empty string if the disk has no label
     */
    public String getLabel() {
        return directoryEntries()
                .filter(entry -> (CpmEntry.getStatus(entry) & 0xFF) == STATUS_LABEL)
                .map(entry -> CpmPlusDiscLabel.fromEntry(entry).toString())
                .findAny().orElse("");
    }

    /**
     * Reads a file from the user area that has it.
     * <p>
     * Each user area has its own files, so the same name can belong to different files in different user areas.
     * Their extents cannot be joined, so such a name is rejected; use {@link #readFileBytes(int, String)} then.
     *
     * @param fileName file name; case is ignored
     * @return file content
     * @throws IOException              if the image cannot be read
     * @throws IllegalArgumentException if the file does not exist, or if it exists in more than one user area
     */
    public byte[] readFileBytes(String fileName) throws IOException {
        String name = findName(fileName, status -> status <= MAX_USER_NUMBER);
        List<String> users = listValidFiles()
                .filter(file -> file.getFileName().equalsIgnoreCase(name))
                .map(file -> file.status & 0xFF)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.toList());
        if (users.size() > 1) {
            throw new IllegalArgumentException("File '" + fileName + "' exists in user areas " +
                    String.join(", ", users) + "; read it from one user area");
        }
        return readFileBytes(fileName, user -> true);
    }

    /**
     * Reads a file from one user area.
     *
     * @param user     user area, 0–15
     * @param fileName file name; case is ignored
     * @return file content
     * @throws IOException              if the image cannot be read
     * @throws IllegalArgumentException if the file does not exist in the user area
     */
    public byte[] readFileBytes(int user, String fileName) throws IOException {
        return readFileBytes(fileName, userArea -> userArea == user);
    }

    /**
     * Reads the extents of a file in extent-number order and joins their records.
     * <p>
     * The directory does not keep extents in file order, so they are sorted by extent number first. Each block
     * pointer is one byte, or two bytes (low byte first) if DSM is above 255. Pointer 0 marks an unused slot, because
     * block 0 always belongs to the directory. An entry holds {@code (EX & EXM) * 128 + RC} records
     * ({@link CpmFile#numberOfRecords}), which limits how many records are read from its blocks, since the last
     * block is usually only partly used.
     * <p>
     * The last record of the file is cut to the byte count (Bc) of the last extent. CP/M 2.2 leaves Bc at 0, which
     * means the whole record. CP/M 2.2 text files then end with {@code 1Ah} (Ctrl-Z) followed by padding, which is
     * returned as well.
     */
    private byte[] readFileBytes(String fileName, IntPredicate matchesUser) throws IOException {
        String name = findName(fileName, status -> status <= MAX_USER_NUMBER && matchesUser.test(status));
        List<CpmFile> entries = listValidFiles()
                .filter(file -> matchesUser.test(file.status & 0xFF) && file.getFileName().equalsIgnoreCase(name))
                .sorted(Comparator.comparingInt(f -> f.extentNumber))
                .collect(Collectors.toList());

        if (entries.isEmpty()) {
            throw new IllegalArgumentException("File '" + fileName + "' not found!");
        }

        List<byte[]> parts = new ArrayList<>();
        for (int extentIdx = 0; extentIdx < entries.size(); extentIdx++) {
            CpmFile extent = entries.get(extentIdx);
            boolean isLastExtent = (extentIdx == entries.size() - 1);
            int recordsLeft = extent.numberOfRecords;
            int lastRecordByteCount = extent.bc & 0xFF;
            if (cpmFormat.bcInterpretsAsUnused) {
                lastRecordByteCount = RECORD_SIZE - lastRecordByteCount;
            }

            for (int i = 0; i < RAW_BLOCK_POINTERS_COUNT; i++) {
                int nextBlock = extent.al.get(i) & 0xFF;
                if (cpmFormat.blockPointerIsWord) {
                    nextBlock = ((extent.al.get(++i) & 0xFF) << 8) | nextBlock;
                }
                if (nextBlock == 0) {
                    continue;
                }
                if (recordsLeft <= 0) {
                    break;
                }

                List<ByteBuffer> records = driveIO.readBlock(nextBlock);
                int recordsCount = records.size();

                int count = 0;
                for (ByteBuffer b : records) {
                    if (count >= recordsLeft) {
                        break;
                    }
                    count++;
                    // bc (byte count) only applies to the very last record of the very last extent
                    boolean isLastRecord = isLastExtent && (recordsLeft - count <= 0)
                            && (i + 1 >= RAW_BLOCK_POINTERS_COUNT || allZeroBlockPointers(extent.al, i + 1));
                    getContent(b, isLastRecord ? lastRecordByteCount : 0, parts);
                }

                recordsLeft -= recordsCount;
            }
        }

        int totalSize = 0;
        for (byte[] part : parts) {
            totalSize += part.length;
        }
        byte[] result = new byte[totalSize];
        int offset = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, result, offset, part.length);
            offset += part.length;
        }
        return result;
    }

    private boolean allZeroBlockPointers(List<Byte> al, int fromIndex) {
        for (int j = fromIndex; j < RAW_BLOCK_POINTERS_COUNT; j++) {
            if ((al.get(j) & 0xFF) != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Reads a file from the user area that has it, as text in the platform's default charset.
     *
     * @param fileName file name; case is ignored
     * @return file content
     * @throws IOException              if the image cannot be read
     * @throws IllegalArgumentException if the file does not exist, or if it exists in more than one user area
     * @see #readFileBytes(String)
     */
    public String readFile(String fileName) throws IOException {
        return new String(readFileBytes(fileName));
    }

    /**
     * Writes a new file to user area 0.
     *
     * @param fileName file name with up to 8 characters, optionally followed by a dot and up to 3 characters
     * @param content  file content
     * @throws IOException              if a file with the name exists in any user area, if the content is longer than
     *                                  32 MiB, if the disk or directory is full, or if the image cannot be written
     * @throws IllegalArgumentException if the name is not valid, see {@link CpmFile#checkFileName(String)}
     * @see #writeUserZeroFile(String, byte[])
     */
    public void writeFileBytes(String fileName, byte[] content) throws IOException {
        String storedName = toStoredName(fileName);
        writeFileBytes(storedName, content, exists(storedName));
    }

    /**
     * Writes a new file to user area 0. Files with the same name in other user areas are unaffected.
     *
     * @param fileName file name with up to 8 characters, optionally followed by a dot and up to 3 characters
     * @param content  file content
     * @throws IOException              if the file exists in user area 0, if the content is longer than 32 MiB, if the
     *                                  disk or directory is full, or if the image cannot be written
     * @throws IllegalArgumentException if the name is not valid, see {@link CpmFile#checkFileName(String)}
     */
    public void writeUserZeroFile(String fileName, byte[] content) throws IOException {
        String storedName = toStoredName(fileName);
        writeFileBytes(storedName, content, fileExists(0, storedName));
    }

    // Different names can have the same directory entry, for example "FILE", "file" and "FILE."
    private String toStoredName(String fileName) {
        return new CpmFile((byte) 0, fileName, 0, 0, cpmFormat.dpb.exm, (byte) 0, (byte) 0, List.of()).getFileName();
    }

    // Returns the name as it is on the disk. The disk can have names which cannot be written, such as "FILE.", and they
    // have precedence. Other names are looked up under the name which writing would give them.
    private String findName(String fileName, IntPredicate matchesStatus) {
        boolean onDisk = directoryEntries()
                .filter(entry -> matchesStatus.test(CpmEntry.getStatus(entry) & 0xFF))
                .anyMatch(entry -> CpmFile.fromEntry(entry, cpmFormat.dpb.exm).getFileName().equalsIgnoreCase(fileName));
        if (onDisk) {
            return fileName;
        }
        try {
            return toStoredName(fileName);
        } catch (IllegalArgumentException e) {
            return fileName;
        }
    }

    private boolean hasLabel() {
        return directoryEntries().anyMatch(entry -> (CpmEntry.getStatus(entry) & 0xFF) == STATUS_LABEL);
    }

    /**
     * Checks that the directory makes sense for this format.
     * <p>
     * A wrong format often still reads as a directory with plausible entries. Every entry is therefore checked:
     * its status, the characters of its name, and that its blocks are at most DSM, outside the directory area and
     * not used by another entry. Call this before changing an image whose format was chosen by a user.
     *
     * @throws IOException if an entry is invalid, or if the image cannot be read
     */
    public void validateDirectory() throws IOException {
        Set<Integer> allocated = new HashSet<>();
        if (!directoryEntries().allMatch(entry -> validDirectoryEntry(entry, allocated))) {
            throw new IOException("Image directory does not match the selected CP/M format");
        }
    }

    private boolean validDirectoryEntry(ByteBuffer entry, Set<Integer> allocated) {
        int status = CpmEntry.getStatus(entry) & 0xFF;
        if (status > MAX_USER_NUMBER) return status <= 0x21 || status == STATUS_UNUSED;
        for (int i = 1; i < 12; i++) {
            int character = entry.get(i) & 0x7F;
            if (character < ' ' || character == 0x7F) return false;
        }
        if ((entry.get(1) & 0x7F) == ' ' && !isEmptyExtensionOnlyFile(entry)) return false;
        return allocationBlocks(CpmFile.fromEntry(entry, cpmFormat.dpb.exm)).allMatch(block ->
                block <= cpmFormat.dpb.dsm && !cpmFormat.directoryBlocks.contains(block) && allocated.add(block));
    }

    private boolean fileExists(int user, String fileName) {
        String name = findName(fileName, status -> status == user);
        return listValidFiles().anyMatch(file -> (file.status & 0xFF) == user && file.getFileName().equalsIgnoreCase(name));
    }

    /**
     * Writes a new file: the name, size and free directory entries are checked first, then data blocks are written, then
     * the directory entries that point to them. If the operation fails part way, no directory entry points to the
     * new blocks, so they stay free.
     */
    private void writeFileBytes(String fileName, byte[] content, boolean exists) throws IOException {
        if (exists) {
            throw new IOException("File cpm://" + fileName + " already exists. Overwrites are not supported");
        }

        List<List<ByteBuffer>> contentInBlocks = splitToBlocks(content);
        List<List<List<ByteBuffer>>> contentInExtents = splitToExtents(contentInBlocks);
        int lastEntry = contentInExtents.size() - 1;
        if (getExtentNumber(lastEntry, countRecords(contentInExtents.get(lastEntry))) > MAX_EXTENT_NUMBER) {
            throw new IOException("File cpm://" + fileName + " is too big for CP/M");
        }
        long freeExtents = findFreeDataExtents()
                .flatMap(block -> block.v)
                .flatMap(sector -> sector.v)
                .limit(contentInExtents.size())
                .count();
        if (freeExtents < contentInExtents.size()) {
            throw new IOException("No free space in directory");
        }

        List<List<Byte>> bp = writeContent(contentInBlocks);
        if (contentInExtents.size() != bp.size()) {
            throw new IllegalStateException("Mismatch in number of used extents");
        }

        writeExtentsToDirectory(fileName, bp, contentInExtents);
    }

    /**
     * Writes a new text file to user area 0, encoded in the platform's default charset.
     *
     * @param fileName file name with up to 8 characters, optionally followed by a dot and up to 3 characters
     * @param content  file content
     * @throws IOException              if a file with the name exists in any user area, if the disk or directory is
     *                                  full, or if the image cannot be written
     * @throws IllegalArgumentException if the name is not valid, see {@link CpmFile#checkFileName(String)}
     */
    public void writeFile(String fileName, String content) throws IOException {
        writeFileBytes(fileName, content.getBytes());
    }

    /**
     * Writes one directory entry per group of block pointers into free entry slots.
     * <p>
     * Free slots are grouped by directory block and by record within the block, because a directory record is
     * read and written as a whole. Each entry gets:
     * <ul>
     *   <li>EX and S2: the number of the last logical extent the entry covers. Entry {@code n} covers logical
     *   extents {@code n * (EXM + 1)} and up.</li>
     *   <li>RC: the number of records in that last logical extent.</li>
     *   <li>Bc: bytes used in the last record, or unused bytes if {@link CpmFormat#bcInterpretsAsUnused}. A full
     *   last record is written as 0, which cpm(5) defines as 128 bytes for compatibility with CP/M 2.2. Every entry
     *   except the last one of a file ends with a full record, so its Bc is 0.</li>
     * </ul>
     *
     * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc format</a>
     * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – Bc</a>
     */
    private void writeExtentsToDirectory(String fileName, List<List<Byte>> bp,
                                         List<List<List<ByteBuffer>>> contentInExtents) throws IOException {
        Iterator<I<Stream<I<Stream<Integer>>>>> freeExtentsBlocks = findFreeDataExtents().iterator();
        if (!freeExtentsBlocks.hasNext()) {
            throw new IllegalStateException("No free space in directory");
        }

        I<Stream<I<Stream<Integer>>>> freeExtentsBlock = freeExtentsBlocks.next();
        Iterator<I<Stream<Integer>>> freeExtentsSectors = freeExtentsBlock.v.iterator();
        while (!freeExtentsSectors.hasNext()) {
            if (!freeExtentsBlocks.hasNext()) {
                throw new IllegalStateException("No free space in directory");
            }
            freeExtentsBlock = freeExtentsBlocks.next();
            freeExtentsSectors = freeExtentsBlock.v.iterator();
        }
        I<Stream<Integer>> freeExtentsSector = freeExtentsSectors.next();
        Iterator<Integer> freeExtents = freeExtentsSector.v.iterator();

        for (int i = 0; i < bp.size(); i++) {
            List<List<ByteBuffer>> blocksPerExtent = contentInExtents.get(i);
            List<Byte> bpPerExtent = bp.get(i);

            while (!freeExtents.hasNext()) {
                while (!freeExtentsSectors.hasNext()) {
                    if (!freeExtentsBlocks.hasNext()) {
                        throw new IllegalStateException("No free space in directory");
                    }
                    freeExtentsBlock = freeExtentsBlocks.next();
                    freeExtentsSectors = freeExtentsBlock.v.iterator();
                }
                freeExtentsSector = freeExtentsSectors.next();
                freeExtents = freeExtentsSector.v.iterator();
            }

            int freeExtentIndex = freeExtents.next(); // extent index in sector

            int totalRecords = countRecords(blocksPerExtent);
            int extentNumber = getExtentNumber(i, totalRecords);
            byte rc = (byte) (totalRecords - getLastLogicalExtent(totalRecords) * RECORDS_PER_LOGICAL_EXTENT);
            int lastRecordSize = 0;
            if (totalRecords > 0) {
                List<ByteBuffer> lastBlock = blocksPerExtent.get(blocksPerExtent.size() - 1);
                lastRecordSize = lastBlock.get(lastBlock.size() - 1).remaining();
            }
            int bytes = cpmFormat.bcInterpretsAsUnused ? RECORD_SIZE - lastRecordSize : lastRecordSize;
            byte bc = (byte) (bytes % RECORD_SIZE);

            // no flags setting supported yet
            CpmFile file = new CpmFile(
                    (byte) 0, fileName, 0,
                    extentNumber, cpmFormat.dpb.exm, bc, rc, bpPerExtent
            );

            // write extent to the directory block
            List<ByteBuffer> directoryBlock = driveIO.readBlock(freeExtentsBlock.index);
            ByteBuffer directorySector = directoryBlock.get(freeExtentsSector.index);
            directorySector.position(freeExtentIndex * ENTRY_SIZE);
            directorySector.put(file.toEntry());
            directorySector.position(0); // so reading is possible

            // write timestamps (SFCB entry at index 3 in the same record)
            writeTimestampIfNeeded(directorySector, freeExtentIndex);

            driveIO.writeBlock(freeExtentsBlock.index, directoryBlock); // no caching, never mind..
        }
    }

    private static int countRecords(List<List<ByteBuffer>> blocks) {
        return blocks.stream().mapToInt(List::size).sum();
    }

    // Returns the last logical extent of a directory entry with the given number of records, relative to its first one.
    private static int getLastLogicalExtent(int records) {
        return (records - 1) / RECORDS_PER_LOGICAL_EXTENT;
    }

    private int getExtentNumber(int entryNumber, int records) {
        return entryNumber * (cpmFormat.dpb.exm + 1) + getLastLogicalExtent(records);
    }

    /**
     * Stamps a new directory entry with the current time, for {@link DateFormat#NATIVE} and
     * {@link DateFormat#NATIVE2}.
     * <p>
     * The stamps live in the SFCB (CP/M 3 calls it the stamp file control block), entry 3 of the same record, which
     * holds the stamps of entries 0–2. If entry 3 is unused, an empty SFCB is created there. If it is used by
     * something else, such as a file on a disk without timestamps, the new entry gets no stamps. The creation and
     * modification stamps of the slot are set to now; the access stamp is left empty, since the file has not been
     * read. {@link DateFormat#NATIVE} keeps only the day of the creation stamp.
     * <p>
     * In {@link DateFormat#NATIVE2}, the CP/M 3 password modes of the other two slots are kept. The new entry gets
     * mode 0, because a new file has no password entry yet.
     *
     * @param directorySector the directory record
     * @param entryIndex      index of the new entry in the record, 0–2
     * @see net.emustudio.emulib.io.cpmfs.entry.CpmNativeDate
     */
    private void writeTimestampIfNeeded(ByteBuffer directorySector, int entryIndex) {
        if (cpmFormat.dateFormat != NATIVE && cpmFormat.dateFormat != NATIVE2) {
            return;
        }
        if (entryIndex < 0 || entryIndex > 2) {
            return; // safety check; should not happen
        }

        int sfcbOffset = 3 * ENTRY_SIZE; // SFCB is always at index 3 in the record

        // Read existing SFCB or create an empty one
        DateStamp[][] stamps;
        byte[] passwordModes = new byte[3];
        directorySector.position(sfcbOffset);
        int sfcbStatus = directorySector.get(sfcbOffset) & 0xFF;
        if (sfcbStatus == CpmNativeDate.STATUS_DATESTAMP) {
            byte[] sfcbBytes = new byte[ENTRY_SIZE];
            directorySector.position(sfcbOffset);
            directorySector.get(sfcbBytes);
            CpmNativeDate existing = CpmNativeDate.fromEntry(ByteBuffer.wrap(sfcbBytes), cpmFormat.dateFormat);
            stamps = existing.datestamps;
            passwordModes = getPasswordModes(existing);
        } else if (sfcbStatus != STATUS_UNUSED) {
            directorySector.position(0);
            return;
        } else {
            DateStamp[] empty = {DateStamp.EMPTY, DateStamp.EMPTY, DateStamp.EMPTY};
            stamps = new DateStamp[][]{
                    empty.clone(), empty.clone(), empty.clone()
            };
        }

        // Update the slot with current timestamp
        DateStamp now = DateStamp.now();

        if (cpmFormat.dateFormat == NATIVE) {
            // NATIVE: create = date only (2 bytes), modify = date+time (4 bytes), access = empty
            stamps[entryIndex] = new DateStamp[]{now.dateOnly(), now, DateStamp.EMPTY};
        } else {
            // NATIVE2: create = date+time (4 bytes), modify = date+time (4 bytes), no access
            stamps[entryIndex] = new DateStamp[]{now, now, DateStamp.EMPTY};
        }
        passwordModes[entryIndex] = 0;

        // Write SFCB back
        CpmNativeDate sfcb = new CpmNativeDate(stamps[0], stamps[1], stamps[2], passwordModes, cpmFormat.dateFormat);
        ByteBuffer sfcbEntry = sfcb.toEntry();
        directorySector.position(sfcbOffset);
        directorySector.put(sfcbEntry);
        directorySector.position(0);
    }

    /**
     * Removes a file from all user areas.
     * <p>
     * As in the CP/M BDOS, only the directory is changed: every entry with this name and a status below
     * {@code 20h} gets the status {@code E5h}, which frees its blocks. Statuses {@code 00h}–{@code 0Fh} are user
     * areas 0–15. Statuses {@code 10h}–{@code 1Fh} are CP/M 3 password entries (16 + user), which the CP/M 3 BDOS
     * deletes together with the file, or user areas 16–31 of P2DOS. Disc labels ({@code 20h}), timestamp entries
     * ({@code 21h}) and other special entries are kept even if their name matches. The data in the blocks is left as
     * it is. For {@link DateFormat#NATIVE} and {@link DateFormat#NATIVE2}, the timestamps of the removed entries are
     * cleared as well, so that a new file in the same slot does not inherit them.
     * <p>
     * Nothing happens if the file does not exist.
     *
     * @param fileName file name; case is ignored
     * @throws UncheckedIOException if the image cannot be read
     * @throws RuntimeException     if the image cannot be written
     * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats, "Directory entries" (seasip.info)</a>
     */
    public void removeFile(String fileName) {
        removeFile(findName(fileName, status -> status < STATUS_LABEL), status -> status < STATUS_LABEL);
    }

    /**
     * Removes a file from one user area.
     * <p>
     * If the disk has a CP/M 3 disc label, the password entry of the file is removed too. Without a label, there are
     * no passwords, and an entry with the status 16 + user belongs to another user area of P2DOS.
     *
     * @param user     user area, 0–15
     * @param fileName file name; case is ignored
     * @throws IOException if the file does not exist in the user area
     * @see #removeFile(String)
     */
    public void removeFile(int user, String fileName) throws IOException {
        if (!fileExists(user, fileName)) throw new IOException("File no longer exists in user area " + user);
        boolean hasPasswords = hasLabel();
        removeFile(findName(fileName, status -> status == user),
                status -> status == user || (hasPasswords && status == PASSWORD_STATUS + user));
    }

    private void removeFile(String fileName, IntPredicate matchesStatus) {
        boolean hasTimestamps = (cpmFormat.dateFormat == NATIVE || cpmFormat.dateFormat == NATIVE2);

        // Directory blocks can hold more entries than DRM allows; the rest are ignored.
        int entriesLeft = cpmFormat.dpb.drm + 1;
        Iterator<I<Stream<ByteBuffer>>> blocks = readDirectoryBlocks().iterator();
        while (blocks.hasNext()) {
            I<Stream<ByteBuffer>> block = blocks.next();
            List<ByteBuffer> records = new ArrayList<>();
            boolean changed = false;
            for (ByteBuffer record : block.v.collect(Collectors.toList())) {
                List<ByteBuffer> entries = getEntries(record).collect(Collectors.toList());
                boolean[] removedSlots = new boolean[3];
                for (int i = 0; i < Math.min(entriesLeft, entries.size()); i++) {
                    ByteBuffer entry = entries.get(i);
                    if (!matchesStatus.test(CpmEntry.getStatus(entry) & 0xFF)) continue;
                    CpmFile file = CpmFile.fromEntry(entry.duplicate(), cpmFormat.dpb.exm);
                    if (file.getFileName().equalsIgnoreCase(fileName)) {
                        entry.put(0, (byte) STATUS_UNUSED);
                        changed = true;
                        if (i < removedSlots.length) {
                            removedSlots[i] = true;
                        }
                    }
                }
                entriesLeft = Math.max(0, entriesLeft - entries.size());
                if (hasTimestamps) {
                    clearTimestampSlots(entries, removedSlots);
                }
                records.add(toRecord(entries.stream()));
            }
            if (changed) {
                try {
                    driveIO.writeBlock(block.index, records);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
    }

    /**
     * Clears the SFCB stamps and password modes of removed entries, so that a file written later into the same
     * entry does not inherit them. Records without an SFCB are left as they are.
     *
     * @param entryList    the 4 entries of a directory record
     * @param removedSlots which of the entries 0–2 were removed
     */
    private void clearTimestampSlots(List<ByteBuffer> entryList, boolean[] removedSlots) {
        boolean anyRemoved = false;
        for (boolean removed : removedSlots) {
            if (removed) {
                anyRemoved = true;
                break;
            }
        }
        if (!anyRemoved) {
            return;
        }

        ByteBuffer sfcbBuffer = entryList.get(3);
        sfcbBuffer.position(0);
        int sfcbStatus = sfcbBuffer.get(0) & 0xFF;

        if (sfcbStatus != CpmNativeDate.STATUS_DATESTAMP) {
            return; // no SFCB to clear
        }

        byte[] sfcbBytes = new byte[ENTRY_SIZE];
        sfcbBuffer.position(0);
        sfcbBuffer.get(sfcbBytes);
        CpmNativeDate existing = CpmNativeDate.fromEntry(ByteBuffer.wrap(sfcbBytes), cpmFormat.dateFormat);
        DateStamp[][] stamps = existing.datestamps;
        byte[] passwordModes = getPasswordModes(existing);

        DateStamp[] emptySlot = {DateStamp.EMPTY, DateStamp.EMPTY, DateStamp.EMPTY};
        for (int j = 0; j < removedSlots.length; j++) {
            if (removedSlots[j]) {
                stamps[j] = emptySlot.clone();
                passwordModes[j] = 0;
            }
        }

        CpmNativeDate sfcb = new CpmNativeDate(stamps[0], stamps[1], stamps[2], passwordModes, cpmFormat.dateFormat);
        ByteBuffer newSfcbEntry = sfcb.toEntry();
        sfcbBuffer.position(0);
        sfcbBuffer.put(newSfcbEntry);
        sfcbBuffer.position(0);

        entryList.set(3, sfcbBuffer);
    }

    private static byte[] getPasswordModes(CpmNativeDate sfcb) {
        byte[] passwordModes = new byte[3];
        for (int slot = 0; slot < passwordModes.length; slot++) {
            passwordModes[slot] = sfcb.getPasswordMode(slot);
        }
        return passwordModes;
    }

    /**
     * Lists file timestamps for {@link DateFormat#NATIVE} and {@link DateFormat#NATIVE2} disks.
     * <p>
     * Walks the directory record by record. In a record whose fourth entry is an SFCB (status {@code 21h}), the
     * stamps are paired with the three entries before it; records without an SFCB are skipped. Only the first entry
     * of each file in user areas 0–15 is listed (entry number 0; with EXM &gt; 0 its EX can be above 0), so a file
     * appears once, with the stamps of its first entry. Each line holds the file name and the creation, modification
     * and access stamps. A missing stamp (day 0) is shown as blanks, such as the access stamp in
     * {@link DateFormat#NATIVE2}. A stamp with invalid BCD bytes is shown as {@code invalid}.
     *
     * @return one line per file, or an empty list if the format has no such timestamps
     * @throws UncheckedIOException if the image cannot be read
     * @see net.emustudio.emulib.io.cpmfs.entry.CpmNativeDate
     */
    public List<String> listNativeDates() {
        if (cpmFormat.dateFormat != NATIVE && cpmFormat.dateFormat != NATIVE2) {
            return Collections.emptyList();
        }

        return readDirectoryBlocks()
                .flatMap(i -> i.v)
                .limit((cpmFormat.dpb.drm + ENTRIES_PER_RECORD) / ENTRIES_PER_RECORD)
                .flatMap(record -> {
                    List<ByteBuffer> entries = getEntries(record).collect(Collectors.toList());
                    ByteBuffer sfcbEntry = entries.get(3);
                    if ((CpmEntry.getStatus(sfcbEntry) & 0xFF) != STATUS_DATESTAMP) {
                        return Stream.empty();
                    }
                    DateStamp[][] datestamps = CpmNativeDate.fromEntry(sfcbEntry, cpmFormat.dateFormat).datestamps;
                    List<String> lines = new ArrayList<>();
                    for (int j = 0; j < datestamps.length; j++) {
                        ByteBuffer entry = entries.get(j);
                        if ((CpmEntry.getStatus(entry) & 0xFF) > MAX_USER_NUMBER) continue;
                        CpmFile file = CpmFile.fromEntry(entry, cpmFormat.dpb.exm);
                        if (file.entryNumber != 0) continue;

                        String dates = dformat(datestamps[j][CREATE]) +
                                " | " + dformat(datestamps[j][MODIFY]) +
                                " | " + dformat(datestamps[j][ACCESS]);
                        lines.add(String.format("%12s : %s", file.getFileName(), dates));
                    }
                    return lines.stream();
                })
                .collect(Collectors.toList());
    }

    private static String dformat(DateStamp stamp) {
        int width = formatDateTime(DateStamp.EMPTY).length();
        if (stamp.days == 0) return " ".repeat(width);
        if (!stamp.isValid()) return String.format("%-" + width + "s", "invalid");
        return formatDateTime(stamp);
    }

    private static String formatDateTime(DateStamp stamp) {
        return format.format(stamp.dateTime).replace("AM", "a").replace("PM", "p");
    }

    /**
     * Lists the CP/M 3 password entries (status {@code 10h}–{@code 1Fh}).
     *
     * @return one line per password entry
     * @throws UncheckedIOException if the image cannot be read
     */
    public List<String> listPasswords() {
        return readDirectoryBlocks()
                .flatMap(i -> i.v.flatMap(this::getEntries))
                .limit(cpmFormat.dpb.drm + 1)
                .filter(entry -> {
                    int status = CpmEntry.getStatus(entry) & 0xFF;
                    return status >= 0x10 && status <= 0x1F;
                })
                .map(entry -> CpmPlusPassword.fromEntry(entry).toString())
                .collect(Collectors.toList());
    }

    /**
     * Writes the blocks to free allocation blocks and returns the raw block pointers for each directory entry.
     * <p>
     * A new entry is started after {@link #maxBlocksPerExtent} blocks. The pointers of the last entry are padded with
     * zeros to the 16 bytes of the allocation map.
     */
    private List<List<Byte>> writeContent(List<List<ByteBuffer>> contentInBlocks) throws IOException {
        // will not update timestamps
        List<Integer> freeBlocks = findFreeBlocks().limit(contentInBlocks.size()).collect(Collectors.toList());
        if (freeBlocks.size() < contentInBlocks.size()) {
            throw new IOException("Not enough free space!");
        }

        List<Byte> bpPerEntry = new ArrayList<>();
        List<List<Byte>> bp = new ArrayList<>(List.of(bpPerEntry));
        int bpIndex = 0;

        for (int i = 0; i < contentInBlocks.size(); i++) {
            int blockNumber = freeBlocks.get(i);
            driveIO.writeBlock(blockNumber, contentInBlocks.get(i));

            if (bpIndex == maxBlocksPerExtent) {
                bpPerEntry = new ArrayList<>();
                bp.add(bpPerEntry);
                bpIndex = 0;
            }

            if (cpmFormat.blockPointerIsWord) {
                bpPerEntry.add((byte) (blockNumber & 0xFF));
                bpPerEntry.add((byte) (blockNumber >>> 8));
            } else {
                bpPerEntry.add((byte) (blockNumber & 0xFF));
            }
            bpIndex++;
        }
        // pad remaining block pointers with zeros (raw bytes)
        int remainingRawBytes = (cpmFormat.blockPointersCount - bpIndex) * (cpmFormat.blockPointerIsWord ? 2 : 1);
        for (int i = 0; i < remainingRawBytes; i++) {
            bpPerEntry.add((byte) 0);
        }
        return bp;
    }

    // Groups blocks by directory entry, at most maxBlocksPerExtent blocks per entry.
    private <T> List<List<T>> splitToExtents(List<T> contentInBlocks) {
        List<T> blocksPerExtent = new ArrayList<>();
        List<List<T>> extents = new ArrayList<>(List.of(blocksPerExtent));

        int bpIndex = 0;
        for (T block : contentInBlocks) {
            if (bpIndex == maxBlocksPerExtent) {
                blocksPerExtent = new ArrayList<>();
                extents.add(blocksPerExtent);
                bpIndex = 0;
            }
            blocksPerExtent.add(block);
            bpIndex++;
        }
        return extents;
    }

    /**
     * Returns blocks that no file entry points to, in increasing order.
     * <p>
     * CP/M has no free-block map on disk; the BDOS builds its allocation vector from the directory when a drive is
     * logged in. This method does the same. Blocks up to the last directory block are never returned.
     * <p>
     * Entries with status {@code 10h}–{@code 1Fh} are files in the user areas 16–31 of P2DOS, so they count as well. If the
     * disk has a CP/M 3 disc label, they are password entries, which have no blocks.
     */
    private Stream<Integer> findFreeBlocks() {
        int firstOtherStatus = hasLabel() ? PASSWORD_STATUS : STATUS_LABEL;
        Set<Integer> reservedBlocks = directoryEntries()
                .filter(entry -> (CpmEntry.getStatus(entry) & 0xFF) < firstOtherStatus)
                .map(entry -> CpmFile.fromEntry(entry, cpmFormat.dpb.exm))
                .flatMapToInt(this::allocationBlocks)
                .boxed().collect(Collectors.toSet());

        // first data block is located after directory blocks
        int firstBlock = cpmFormat.directoryBlocks.stream().max(Comparator.naturalOrder()).orElse(0) + 1;
        return Stream.iterate(firstBlock, b -> b + 1)
                .limit(cpmFormat.dpb.dsm + 1 - firstBlock)
                .filter(b -> !reservedBlocks.contains(b));
    }

    // Block numbers used by an entry. Pointers are 16-bit little-endian if DSM > 255; 0 means "no block".
    private IntStream allocationBlocks(CpmFile file) {
        return (cpmFormat.blockPointerIsWord
                ? IntStream.range(0, RAW_BLOCK_POINTERS_COUNT / 2).map(i ->
                ((file.al.get(2 * i + 1) & 0xFF) << 8) | (file.al.get(2 * i) & 0xFF))
                : file.al.stream().mapToInt(block -> block & 0xFF)).filter(block -> block != 0);
    }

    /**
     * Returns free directory entries that can hold a file, label or password, grouped by directory block and by
     * record within the block.
     * <p>
     * Entry indexes restart at 0 in every record. Only the first DRM + 1 entries of the directory are used. The
     * directory blocks can hold more, but CP/M does not read the rest, so a file there would be invisible and its
     * blocks would look free. Entries reserved for timestamps are left out as well:
     * <ul>
     *   <li>{@link DateFormat#NATIVE}, {@link DateFormat#NATIVE2}: entry 3 of every record holds the timestamps of
     *   entries 0–2 and must never become a file entry.</li>
     *   <li>{@link DateFormat#DATE_STAMPER}: the first directory entry must stay {@code !!!TIME&.DAT}. Entry 0
     *   of every record is skipped, which covers it.</li>
     * </ul>
     *
     * @return free entry indexes per directory block and record
     */
    private Stream<I<Stream<I<Stream<Integer>>>>> findFreeDataExtents() {
        int entriesPerBlock = cpmFormat.recordsPerBlock * ENTRIES_PER_RECORD;
        return readDirectoryBlocks().map(block -> {
            int firstEntryInBlock = cpmFormat.directoryBlocks.indexOf(block.index) * entriesPerBlock;
            AtomicInteger sectorIndex = new AtomicInteger();
            return new I<>(block.index, block.v
                    .map(this::getEntries)
                    .map(filesInSector -> {
                        int recordIndex = sectorIndex.getAndIncrement();
                        int firstEntryInRecord = firstEntryInBlock + recordIndex * ENTRIES_PER_RECORD;
                        AtomicInteger entryIndex = new AtomicInteger();
                        return new I<>(recordIndex, filesInSector
                                .map(f -> new I<>(entryIndex.getAndIncrement(), f))
                                .filter(f -> firstEntryInRecord + f.index <= cpmFormat.dpb.drm)
                                .filter(f -> (cpmFormat.dateFormat != NATIVE && cpmFormat.dateFormat != NATIVE2) || ((f.index + 1) % 4 != 0))
                                .filter(f -> cpmFormat.dateFormat != DATE_STAMPER || (f.index != 0))
                                .filter(f -> (CpmEntry.getStatus(f.v) & 0xFF) == STATUS_UNUSED)
                                .map(f -> f.index));
                    }));
        });
    }

    // Splits content into 128-byte records grouped into blocks. Each record buffer has a capacity of 128 bytes.
    // The last one is limited to the bytes actually used and is zero after that limit.
    private List<List<ByteBuffer>> splitToBlocks(byte[] content) {
        if (content.length == 0) return List.of();
        ByteBuffer contentData = ByteBuffer.wrap(content);

        ByteBuffer record = ByteBuffer.allocate(RECORD_SIZE);
        List<ByteBuffer> block = new ArrayList<>(List.of(record));
        List<List<ByteBuffer>> blocks = new ArrayList<>();
        blocks.add(block);

        int byteIndex = 0;
        int recordsInBlock = 1;
        while (contentData.remaining() > 0) {
            if (byteIndex == RECORD_SIZE) {
                record.flip(); // prepare for reading

                if (recordsInBlock == cpmFormat.recordsPerBlock) {
                    block = new ArrayList<>();
                    blocks.add(block);
                    recordsInBlock = 0;
                }
                record = ByteBuffer.allocate(RECORD_SIZE);
                block.add(record);
                byteIndex = 0;
                recordsInBlock++;
            }
            record.put(contentData.get());
            byteIndex++;
        }
        record.flip();
        return blocks;
    }

    /**
     * Reads the directory blocks listed in AL0/AL1, each as a stream of records.
     *
     * @return directory blocks, indexed by block number
     */
    private Stream<I<Stream<ByteBuffer>>> readDirectoryBlocks() {
        return cpmFormat.directoryBlocks
                .stream()
                .map(d -> {
                    try {
                        return new I<>(d, driveIO.readBlock(d).stream());
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
    }

    private Stream<ByteBuffer> getEntries(ByteBuffer record) {
        List<ByteBuffer> entries = new ArrayList<>();
        for (int i = 0; i < ENTRIES_PER_RECORD; i++) {
            byte[] entry = new byte[ENTRY_SIZE];
            record.get(entry);
            entries.add(ByteBuffer.wrap(entry));
        }
        return entries.stream();
    }

    private ByteBuffer toRecord(Stream<ByteBuffer> entries) {
        ByteBuffer record = ByteBuffer.allocate(RECORD_SIZE);
        entries.forEach(record::put);
        record.position(0);
        record.limit(RECORD_SIZE);
        return record;
    }

    /**
     * Lists every file extent in all user areas (status 0–15), in directory order.
     * <p>
     * A file with several directory entries appears several times. Use {@link #listExistingFiles()} for one item per
     * file.
     *
     * @return file extents
     * @throws UncheckedIOException if the image cannot be read
     */
    public Stream<CpmFile> listValidFiles() {
        return directoryEntries()
                .filter(entry -> (CpmEntry.getStatus(entry) & 0xFF) <= MAX_USER_NUMBER)
                .map(entry -> CpmFile.fromEntry(entry, cpmFormat.dpb.exm));
    }

    // All DRM + 1 directory entries. Directory blocks can hold more entries than DRM allows; the rest are ignored.
    private Stream<ByteBuffer> directoryEntries() {
        return readDirectoryBlocks().flatMap(block -> block.v.flatMap(this::getEntries))
                .limit(cpmFormat.dpb.drm + 1);
    }

    /**
     * Indexed value
     *
     * @param <T> value type
     */
    static class I<T> {
        public final int index;
        public final T v;

        public I(int index, T v) {
            this.index = index;
            this.v = v;
        }
    }
}
