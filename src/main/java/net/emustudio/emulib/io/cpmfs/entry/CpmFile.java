/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import net.jcip.annotations.Immutable;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A file directory entry, also called an extent.
 * <p>
 * A file entry has 32 bytes ({@link #ENTRY_SIZE}). The layout is the same in CP/M 1.4, 2.2 and 3 and in the
 * third-party BDOS replacements (P2DOS, Z80DOS, ZSDOS), so one class reads all of them:
 * <pre>
 * St F0 F1 F2 F3 F4 F5 F6 F7 E0 E1 E2 Xl Bc Xh Rc
 * Al Al Al Al Al Al Al Al Al Al Al Al Al Al Al Al
 * </pre>
 * <ul>
 *   <li>St – status, which is the user number ({@link #status}).</li>
 *   <li>F0–F7, E0–E2 – file name and extension in 7-bit ASCII, padded with spaces. Bit 7 of each byte is an
 *   attribute ({@link #flags}).</li>
 *   <li>Xl (EX) and Xh (S2) – low 5 bits and high 6 bits of the extent number ({@link #ex}, {@link #s2}).</li>
 *   <li>Bc (S1) – bytes used in the last record ({@link #bc}).</li>
 *   <li>Rc – records used in the last logical extent of this entry ({@link #rc}).</li>
 *   <li>Al – 16 bytes of block pointers ({@link #al}): 16 one-byte pointers, or 8 two-byte pointers (low byte
 *   first) when the disk has more than 256 blocks.</li>
 * </ul>
 * The names follow cpm(5). The seasip pages call the same bytes UU, F1–F8, T1–T3, EX, S1, S2, RC and AL.
 *
 * <h2>Extents</h2>
 * A logical extent is 16 KB (128 records), the amount a CP/M 1.4 entry could address. Larger blocks let one entry
 * address more, so an entry holds up to {@code EXM + 1} logical extents, where EXM is the extent mask from the
 * {@link net.emustudio.emulib.io.cpmfs.DiskParameterBlock DPB}. A file larger than one entry gets more entries.
 * EX and S2 hold the number of the <em>last</em> logical extent in the entry, so:
 * <ul>
 *   <li>{@link #extentNumber} {@code = 32 * S2 + EX} orders the entries of a file;</li>
 *   <li>{@link #entryNumber} {@code = (32 * S2 + EX) / (EXM + 1)} is the index of the entry within the file;</li>
 *   <li>{@link #numberOfRecords} {@code = (EX & EXM) * 128 + RC} is the number of records in the entry, because
 *   the low EXM bits of EX count the full logical extents before the last one.</li>
 * </ul>
 *
 * <h2>Attributes</h2>
 * The meaning of the attribute bits depends on the system. This class keeps the ones listed in cpm(5); bit 7 of
 * the other name bytes is dropped when the entry is read:
 * <ul>
 *   <li>F0 – wheel byte required (BackGrounder ii), {@link #FLAG_WHEEL_REQUIRED}</li>
 *   <li>F1 – public file (P2DOS, ZSDOS) or foreground-only command (BackGrounder ii), {@link #FLAG_PUBLIC_FILE}</li>
 *   <li>F2 – date stamp (ZSDOS) or background-only command (BackGrounder ii), {@link #FLAG_DATE_STAMP}</li>
 *   <li>F7 – wheel protect (ZSDOS), {@link #FLAG_WHEEL_PROTECT}</li>
 *   <li>E0 – read-only, {@link #FLAG_READ_ONLY}</li>
 *   <li>E1 – system file, hidden from {@code DIR}, {@link #FLAG_INVISIBLE}</li>
 *   <li>E2 – archived (CP/M 3), {@link #FLAG_ARCHIVED}</li>
 * </ul>
 * Each constant is the index of the name byte that carries the attribute, and also the bit number in
 * {@link #flags}.
 *
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – CP/M disk and file system
 * format</a>
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc formats (seasip.info)</a>
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats (seasip.info)</a>
 */
@Immutable
public class CpmFile implements CpmEntry {
    /** F0: the wheel byte must be set to run the file (BackGrounder ii). */
    public static final int FLAG_WHEEL_REQUIRED = 0;
    /** F1: public file, visible in all user areas (P2DOS, ZSDOS); foreground-only command (BackGrounder ii). */
    public static final int FLAG_PUBLIC_FILE = 1;
    /** F2: date stamp (ZSDOS); background-only command (BackGrounder ii). */
    public static final int FLAG_DATE_STAMP = 2;
    /** F7: wheel protect (ZSDOS). */
    public static final int FLAG_WHEEL_PROTECT = 7;
    /** E0 (T1'): read-only file. */
    public static final int FLAG_READ_ONLY = 8;
    /** E1 (T2'): system file, not shown by {@code DIR}. */
    public static final int FLAG_INVISIBLE = 9;
    /** E2 (T3'): archived, i.e. the file was backed up (CP/M 3). */
    public static final int FLAG_ARCHIVED = 10;

    /** Size of a directory entry in bytes; a 128-byte record holds 4 entries. */
    public final static int ENTRY_SIZE = 32;
    /** Number of Al bytes in an entry. */
    public final static int RAW_BLOCK_POINTERS_COUNT = 16;
    // Characters that cpm(5) does not allow in the name or the extension, and everything except printable ASCII
    private final static Pattern INVALID_CHARS = Pattern.compile("[<>.,;:=?*\\[\\]]|[^ -~]");

    /**
     * Status byte: the user number, 0–15 (0–31 on some systems), or {@code E5h} for a deleted entry.
     */
    public final byte status;

    /**
     * File name without the extension, at most 8 characters. Upper case if created by
     * {@link #CpmFile(byte, String, int, int, byte, byte, byte, List)}; as stored, including the space padding,
     * if read by {@link #fromEntry(ByteBuffer, byte)}.
     */
    public final String fileName;
    /** File extension, at most 3 characters; see {@link #fileName} for case and padding. */
    public final String fileExt;
    /** Attributes. Bit {@code n} is bit 7 of name byte {@code n}; see the {@code FLAG_*} constants. */
    public final int flags;

    /** EX (Xl): the low 5 bits of {@link #extentNumber}. */
    public final byte ex;
    /** S2 (Xh): the high 6 bits of {@link #extentNumber}. */
    public final byte s2;
    /**
     * Index of this entry within the file, {@code (32 * S2 + EX) / (EXM + 1)}. The first entry of a file has
     * number 0.
     */
    public final int entryNumber;
    /** Number of the last logical (16 KB) extent stored in this entry, {@code 32 * S2 + EX}. */
    public final int extentNumber;

    /** Rc: the number of 128-byte records in the last logical extent of this entry. */
    public final byte rc;
    /**
     * Bc: the number of bytes used in the last record. 0 means all 128 bytes, because CP/M 2.2 has no byte count
     * and leaves the field 0. The ISX format stores the number of unused bytes instead (see
     * {@link net.emustudio.emulib.io.cpmfs.CpmFormat#bcInterpretsAsUnused}).
     */
    public final byte bc;
    /**
     * Number of records in this entry, {@code (EX & EXM) * 128 + RC}. An entry holds up to EXM + 1 logical extents;
     * the low bits of EX ({@code EX & EXM}) count the full ones before the last, which has RC records.
     */
    public final int numberOfRecords;
    /** The 16 raw Al bytes. Whether they hold one-byte or two-byte block pointers depends on the format. */
    public final List<Byte> al;

    /**
     * Creates an entry to be written to the directory.
     * <p>
     * The name is converted to upper case, because the CP/M command processor converts typed names to upper case
     * and could not reach a file with a lower-case name.
     *
     * @param status       status byte, normally the user number
     * @param fileName     file name with an optional extension, such as {@code FILE.COM}
     * @param flags        attributes, see the {@code FLAG_*} constants
     * @param extentNumber number of the last logical extent in this entry, {@code 32 * S2 + EX}
     * @param exm          extent mask (EXM) of the disk
     * @param bc           bytes used in the last record (Bc)
     * @param rc           records in the last logical extent (Rc)
     * @param al           the 16 raw Al bytes
     * @throws IllegalArgumentException if the name is not valid, see {@link #checkFileName(String)}
     */
    public CpmFile(byte status, String fileName, int flags, int extentNumber, byte exm, byte bc, byte rc, List<Byte> al) {
        this.al = Collections.unmodifiableList(Objects.requireNonNull(al));
        checkFileName(fileName);
        int lastDot = fileName.lastIndexOf('.');
        String name = fileName.substring(0, (lastDot == -1) ? fileName.length() : lastDot);
        String ext = (lastDot == -1) ? "" : fileName.substring(lastDot + 1);
        this.fileName = name.toUpperCase(Locale.ENGLISH);
        this.fileExt = ext.toUpperCase(Locale.ENGLISH);

        this.ex = (byte) (extentNumber & 0x1F);
        this.s2 = (byte) ((extentNumber >> 5) & 0x3F);
        this.extentNumber = extentNumber;

        this.status = status;
        this.flags = flags;
        this.entryNumber = ((32 * s2) + ex) / (exm + 1);
        this.bc = bc;
        this.rc = rc;
        this.numberOfRecords = (ex & exm) * 128 + (rc & 0xFF);
    }

    /**
     * Checks that a file name can be written to a directory entry.
     * <p>
     * An entry has 8 bytes for the name and 3 for the extension, padded with spaces. A longer name or extension
     * would be cut or would run into the next field, so it is rejected rather than changed. The characters
     * {@code < > . , ; : = ? * [ ]} are rejected as well, because cpm(5) forbids them: the CP/M command processor
     * reads them as delimiters or wildcards and could not reach the file. The dot before the extension is allowed.
     * Other characters must be printable ASCII, because an entry has only 7 bits per character.
     * <p>
     * The name must not be empty or start with a space. A blank first character in the name field marks a broken
     * entry for {@link net.emustudio.emulib.io.cpmfs.CpmFileSystem#validateDirectory()}, which accepts such names
     * only for empty files found on existing Altair images, so a file written under such a name would make the image
     * look invalid.
     *
     * @param fileName file name with an optional extension, such as {@code FILE.COM}
     * @throws IllegalArgumentException if the name is empty or starts with a space, if the name or the extension is
     *                                  too long, or if it has a forbidden character
     * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – directory entries</a>
     */
    public static void checkFileName(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        String name = fileName.substring(0, (lastDot == -1) ? fileName.length() : lastDot);
        String ext = (lastDot == -1) ? "" : fileName.substring(lastDot + 1);
        if (name.isEmpty() || name.charAt(0) == ' ') {
            throw new IllegalArgumentException("File name must not be empty or start with a space: '" + fileName + "'");
        }
        if (name.length() > 8 || ext.length() > 3) {
            throw new IllegalArgumentException("File name must have up to 8 characters and an extension of up to 3: " + fileName);
        }
        if (INVALID_CHARS.matcher(name).find() || INVALID_CHARS.matcher(ext).find()) {
            throw new IllegalArgumentException("File name contains invalid chars: " + fileName);
        }
    }

    // Names read from the disk are not checked, so that a listing does not fail on an entry written by another tool
    private CpmFile(byte status, String fileName, String fileExt, int flags,
                    byte ex, byte s2, byte exm, byte bc, byte rc, List<Byte> al) {
        this.al = Collections.unmodifiableList(Objects.requireNonNull(al));

        this.status = status;
        this.fileName = Objects.requireNonNull(fileName);
        this.fileExt = Objects.requireNonNull(fileExt);
        this.flags = flags;

        this.ex = ex;
        this.s2 = s2;
        this.entryNumber = ((32 * s2) + ex) / (exm + 1);
        this.extentNumber = (32 * s2) + ex;

        this.bc = bc;
        this.rc = rc;
        this.numberOfRecords = (ex & exm) * 128 + (rc & 0xFF);
    }

    /**
     * Parses a file entry.
     * <p>
     * Bit 7 of the name bytes is moved to {@link #flags}. Only bits 0–4 of EX and bits 0–5 of S2 are kept, because
     * cpm(5) defines the rest as 0.
     *
     * @param entry 32 bytes of a directory entry, read from the current position
     * @param exm   extent mask (EXM) of the disk, needed for {@link #entryNumber} and {@link #numberOfRecords}
     * @return the entry
     */
    public static CpmFile fromEntry(ByteBuffer entry, byte exm) {
        byte status = entry.get();

        byte[] fileNameBytes = new byte[11];
        entry.get(fileNameBytes);

        int WR = (fileNameBytes[FLAG_WHEEL_REQUIRED] & 0x80) == 0x80 ? (1 << FLAG_WHEEL_REQUIRED) : 0;
        int PF = (fileNameBytes[FLAG_PUBLIC_FILE] & 0x80) == 0x80 ? (1 << FLAG_PUBLIC_FILE) : 0;
        int DS = (fileNameBytes[FLAG_DATE_STAMP] & 0x80) == 0x80 ? (1 << FLAG_DATE_STAMP) : 0;
        int WP = (fileNameBytes[FLAG_WHEEL_PROTECT] & 0x80) == 0x80 ? (1 << FLAG_WHEEL_PROTECT) : 0;
        int RO = (fileNameBytes[FLAG_READ_ONLY] & 0x80) == 0x80 ? (1 << FLAG_READ_ONLY) : 0;
        int IN = (fileNameBytes[FLAG_INVISIBLE] & 0x80) == 0x80 ? (1 << FLAG_INVISIBLE) : 0;
        int AR = (fileNameBytes[FLAG_ARCHIVED] & 0x80) == 0x80 ? (1 << FLAG_ARCHIVED) : 0;

        int flags = WR | PF | DS | WP | RO | IN | AR;

        for (int i = 0; i < fileNameBytes.length; i++) {
            fileNameBytes[i] = (byte) (fileNameBytes[i] & 0x7F);
        }
        String fileNameExt = new String(fileNameBytes);
        String fileName = fileNameExt.substring(0, 8);
        String fileExt = fileNameExt.substring(8);

        byte ex = (byte) (entry.get() & 0x1F); // only bits 0-4 are valid
        byte bc = entry.get();
        byte s2 = (byte) (entry.get() & 0x3F); // only bits 0-5 are valid
        byte rc = entry.get();

        List<Byte> extents = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            byte bp = entry.get();
            extents.add(bp);
        }

        return new CpmFile(status, fileName, fileExt, flags, ex, s2, exm, bc, rc, extents);
    }

    /**
     * Column header for {@link #toLongString()}.
     *
     * @return two lines: column names and a separator
     */
    public static String getLongHeader() {
        return "St |File name    |Flags   |Ex |S2 |Rc |Bc |Al\n" +
                "---------------------------------------------";
    }

    /**
     * Returns the file name in the {@code NAME.EXT} form, without padding. The dot is left out if there is no
     * extension.
     *
     * @return the file name
     */
    public String getFileName() {
        String result = fileName.trim();

        String ext = fileExt.trim();
        if (!ext.isEmpty()) {
            result += "." + ext;
        }
        return result;
    }

    /**
     * Encodes this entry.
     *
     * @return 32 bytes, positioned at 0
     */
    public ByteBuffer toEntry() {
        return toEntry(status);
    }

    /**
     * Encodes this entry with another status. Writing {@code E5h} deletes the entry, as the CP/M BDOS does.
     *
     * @param newStatus status byte to write
     * @return 32 bytes, positioned at 0
     */
    public ByteBuffer toEntry(byte newStatus) {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put(newStatus);

        byte[] fileNameBytes = new byte[11];
        int i;
        for (i = 0; i < fileName.length(); i++) {
            fileNameBytes[i] = (byte) (fileName.charAt(i) & 0x7F);
        }
        for (; i < 8; i++) {
            fileNameBytes[i] = 0x20; // space
        }
        for (; i < 8 + fileExt.length(); i++) {
            fileNameBytes[i] = (byte) (fileExt.charAt(i - 8) & 0x7F);
        }
        for (; i < 11; i++) {
            fileNameBytes[i] = 0x20; // space
        }

        for (i = 0; i < fileNameBytes.length; i++) {
            fileNameBytes[i] |= (flags & (1 << i)) != 0 ? (byte) 0x80 : 0;
        }
        entry.put(fileNameBytes);

        entry.put(ex);
        entry.put(bc);
        entry.put(s2);
        entry.put(rc);

        for (byte alByte : al) {
            entry.put(alByte);
        }
        entry.position(0);
        entry.limit(ENTRY_SIZE);
        return entry;
    }

    /**
     * Returns the attributes as seven characters, a space for each attribute that is not set: {@code W} wheel
     * required, {@code P} public, {@code D} date stamp, {@code w} wheel protect, {@code R} read-only, {@code I}
     * system (invisible), {@code A} archived.
     *
     * @return the attributes
     */
    public String getFlagsString() {
        return ((flags & (1 << FLAG_WHEEL_REQUIRED)) != 0 ? "W" : " ") +
                ((flags & (1 << FLAG_PUBLIC_FILE)) != 0 ? "P" : " ") +
                ((flags & (1 << FLAG_DATE_STAMP)) != 0 ? "D" : " ") +
                ((flags & (1 << FLAG_WHEEL_PROTECT)) != 0 ? "w" : " ") +
                ((flags & (1 << FLAG_READ_ONLY)) != 0 ? "R" : " ") +
                ((flags & (1 << FLAG_INVISIBLE)) != 0 ? "I" : " ") +
                ((flags & (1 << FLAG_ARCHIVED)) != 0 ? "A" : " ");
    }

    /**
     * Formats the raw fields of this entry as one table row (status, name, attributes, EX, S2, Rc, Bc and Al in
     * hexadecimal), for inspecting a directory.
     *
     * @return the row
     * @see #getLongHeader()
     */
    public String toLongString() {
        return String.format("%02x |", status & 0xFF) +
                String.format("%12s |", getFileName()) +
                String.format("%7s |", getFlagsString()) +
                String.format("%02x |", ex & 0xFF) +
                String.format("%02x |", s2 & 0xFF) +
                String.format("%02x |", rc & 0xFF) +
                String.format("%02x |", bc & 0xFF) +
                al.stream().map(b -> String.format("%02X", b & 0xFF)).collect(Collectors.joining(" "));
    }

    @Override
    public String toString() {
        return getLongHeader() + "\n" + toLongString();
    }
}
