/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import net.emustudio.emulib.io.cpmfs.DateFormat;

import javax.annotation.concurrent.Immutable;
import java.nio.ByteBuffer;
import java.util.Objects;

import static net.emustudio.emulib.Numbers.bcd2bin;
import static net.emustudio.emulib.Numbers.bin2bcd;
import static net.emustudio.emulib.io.cpmfs.DateFormat.NATIVE;
import static net.emustudio.emulib.io.cpmfs.DateFormat.NATIVE2;
import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;


/**
 * A timestamp entry of the {@link DateFormat#NATIVE} or {@link DateFormat#NATIVE2} format.
 * <p>
 * The entry has status {@code 21h} ({@link #STATUS_DATESTAMP}) and is the fourth entry of a 128-byte directory
 * record. It holds the stamps of the three entries before it in the same record: slot 0 for the first entry, 1 for
 * the second and 2 for the third. Every entry has its own stamps, including later extents of a file.
 * <p>
 * {@link DateFormat#NATIVE} (Z80DOS, DOS+):
 * <pre>
 * 21 00 C1 C1 M1 M1 M1 M1 A1 A1 A1 A1 C2 C2 M2 M2
 * M2 M2 A2 A2 A2 A2 C3 C3 M3 M3 M3 M3 A3 A3 A3 A3
 * </pre>
 * The creation stamp {@code Cn} has only the 2-byte day number, so its time reads as 00:00. Modification
 * {@code Mn} and access {@code An} are full stamps.
 * <p>
 * {@link DateFormat#NATIVE2} (CP/M 3, P2DOS):
 * <pre>
 * 21 C1 C1 C1 C1 M1 M1 M1 M1 P1 00 C2 C2 C2 C2 M2
 * M2 M2 M2 P2 00 C3 C3 C3 C3 M3 M3 M3 M3 P3 00 00
 * </pre>
 * There is no access stamp, so slot {@link #ACCESS} is {@link DateStamp#EMPTY}. {@code Cn} is read as the creation
 * stamp even if a CP/M 3 disc label asks for access stamps. {@code Pn} is the CP/M 3 password mode of entry
 * {@code n}, with the same bits as the mode byte of a {@link CpmPlusPassword password entry}. It is kept, see
 * {@link #getPasswordMode(int)}, so that rewriting the entry does not drop the protection of a file.
 * <p>
 * A full stamp is the 2-byte day number (low byte first), then the hour and minute in BCD; see {@link DateStamp}.
 *
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc formats, "Date stamps" (seasip.info)</a>
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats, "Date stamps" (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – native time stamps</a>
 */
@Immutable
public class CpmNativeDate implements CpmEntry {
    /** Status byte of a timestamp entry. */
    public final static int STATUS_DATESTAMP = 0x21;

    /** Index of the creation stamp in a stamp set. */
    public final static int CREATE = 0;
    /** Index of the modification stamp in a stamp set. */
    public final static int MODIFY = 1;
    /** Index of the access stamp in a stamp set; {@link DateStamp#EMPTY} for {@link DateFormat#NATIVE2}. */
    public final static int ACCESS = 2;

    /**
     * Stamp sets of the three preceding directory entries. {@code datestamps[slot][kind]}, where {@code slot} is
     * 0–2 and {@code kind} is {@link #CREATE}, {@link #MODIFY} or {@link #ACCESS}.
     */
    public final DateStamp[][] datestamps;
    /** The layout of this entry, {@link DateFormat#NATIVE} or {@link DateFormat#NATIVE2}. */
    public final DateFormat format;
    private final byte[] passwordModes;

    /**
     * Creates a timestamp entry with password modes 0.
     *
     * @param file1  stamps of the first entry in the record: create, modify, access
     * @param file2  stamps of the second entry
     * @param file3  stamps of the third entry
     * @param format {@link DateFormat#NATIVE} or {@link DateFormat#NATIVE2}
     * @throws IllegalArgumentException if the format is neither of them
     */
    public CpmNativeDate(DateStamp[] file1, DateStamp[] file2, DateStamp[] file3, DateFormat format) {
        this(file1, file2, file3, new byte[3], format);
    }

    /**
     * Creates a timestamp entry.
     *
     * @param file1         stamps of the first entry in the record: create, modify, access
     * @param file2         stamps of the second entry
     * @param file3         stamps of the third entry
     * @param passwordModes the 3 password mode bytes {@code P1}–{@code P3}; {@link DateFormat#NATIVE} does not
     *                      store them
     * @param format        {@link DateFormat#NATIVE} or {@link DateFormat#NATIVE2}
     * @throws IllegalArgumentException if the format is neither of them, or there are not 3 password modes
     */
    public CpmNativeDate(DateStamp[] file1, DateStamp[] file2, DateStamp[] file3, byte[] passwordModes,
                         DateFormat format) {
        if ((format != NATIVE) && (format != NATIVE2)) {
            throw new IllegalArgumentException("Expected NATIVE or NATIVE2 date format!");
        }
        if (passwordModes.length != 3) {
            throw new IllegalArgumentException("Expected 3 password modes, got " + passwordModes.length);
        }

        this.format = Objects.requireNonNull(format);
        this.datestamps = new DateStamp[][]{
                Objects.requireNonNull(file1),
                Objects.requireNonNull(file2),
                Objects.requireNonNull(file3)
        };
        this.passwordModes = passwordModes.clone();
    }

    /**
     * Returns the CP/M 3 password mode {@code Pn} of an entry. It is always 0 for {@link DateFormat#NATIVE}.
     *
     * @param slot index of the entry in the record, 0–2
     * @return the password mode byte
     */
    public byte getPasswordMode(int slot) {
        return passwordModes[slot];
    }

    /**
     * Parses a timestamp entry.
     *
     * @param entry  buffer that starts with the 32-byte entry, positioned at 0
     * @param format {@link DateFormat#NATIVE} or {@link DateFormat#NATIVE2}
     * @return the timestamp entry
     * @throws IllegalArgumentException if the format is neither of them, or the status is not
     *                                  {@link #STATUS_DATESTAMP}
     */
    public static CpmNativeDate fromEntry(ByteBuffer entry, DateFormat format) {
        switch (format) {
            case NATIVE:
                return fromEntryNative(entry);
            case NATIVE2:
                return fromEntryNative2(entry);
            default:
                throw new IllegalArgumentException("Expected NATIVE or NATIVE2 date format!");
        }
    }

    private static CpmNativeDate fromEntryNative(ByteBuffer entry) {
        byte status = entry.get();
        if (status != STATUS_DATESTAMP) {
            throw new IllegalArgumentException("Invalid entry status (expected " + STATUS_DATESTAMP + ")");
        }
        entry.position(2);
        DateStamp[] file1 = parseNativeFile(entry);
        DateStamp[] file2 = parseNativeFile(entry);
        DateStamp[] file3 = parseNativeFile(entry);

        return new CpmNativeDate(file1, file2, file3, NATIVE);
    }

    private static CpmNativeDate fromEntryNative2(ByteBuffer entry) {
        byte status = entry.get();
        if (status != STATUS_DATESTAMP) {
            throw new IllegalArgumentException("Invalid entry status (expected " + STATUS_DATESTAMP + ")");
        }

        byte[] passwordModes = new byte[3];
        DateStamp[] file1 = parseNative2File(entry, passwordModes, 0);
        DateStamp[] file2 = parseNative2File(entry, passwordModes, 1);
        DateStamp[] file3 = parseNative2File(entry, passwordModes, 2);

        return new CpmNativeDate(file1, file2, file3, passwordModes, NATIVE2);
    }

    private static DateStamp[] parseNativeFile(ByteBuffer entry) {
        DateStamp create = new DateStamp(
                ((entry.get() & 0xFF) | ((entry.get() & 0xFF) << 8)),
                0, 0
        );
        DateStamp modify = parseDateStamp(entry);
        DateStamp access = parseDateStamp(entry);
        return new DateStamp[]{create, modify, access};
    }

    private static DateStamp[] parseNative2File(ByteBuffer entry, byte[] passwordModes, int slot) {
        DateStamp create = parseDateStamp(entry);
        DateStamp modify = parseDateStamp(entry);
        passwordModes[slot] = entry.get();
        entry.get(); // reserved
        return new DateStamp[]{create, modify, DateStamp.EMPTY};
    }

    private static DateStamp parseDateStamp(ByteBuffer entry) {
        return new DateStamp(
                ((entry.get() & 0xFF) | ((entry.get() & 0xFF) << 8)),
                bcd2bin(entry.get() & 0xFF),
                bcd2bin(entry.get() & 0xFF)
        );
    }

    /**
     * Encodes this entry in its {@link #format}. For {@link DateFormat#NATIVE}, only the day of the creation stamp
     * is written; for {@link DateFormat#NATIVE2}, the access stamp is not written.
     *
     * @return 32 bytes, positioned at 0
     */
    public ByteBuffer toEntry() {
        switch (format) {
            case NATIVE:
                return toEntryNative();
            case NATIVE2:
                return toEntryNative2();
            default:
                throw new IllegalStateException("This entry can be just NATIVE or NATIVE2");
        }
    }

    private ByteBuffer toEntryNative() {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put((byte) STATUS_DATESTAMP);
        entry.put((byte) 0);
        for (DateStamp[] ds : datestamps) {
            entry.put((byte) (ds[CREATE].days & 0xFF));
            entry.put((byte) (ds[CREATE].days >>> 8));
            entry.put((byte) (ds[MODIFY].days & 0xFF));
            entry.put((byte) (ds[MODIFY].days >>> 8));
            entry.put((byte) bin2bcd(ds[MODIFY].hour & 0xFF));
            entry.put((byte) bin2bcd(ds[MODIFY].minute & 0xFF));
            entry.put((byte) (ds[ACCESS].days & 0xFF));
            entry.put((byte) (ds[ACCESS].days >>> 8));
            entry.put((byte) bin2bcd(ds[ACCESS].hour & 0xFF));
            entry.put((byte) bin2bcd(ds[ACCESS].minute & 0xFF));
        }
        entry.position(0);
        entry.limit(ENTRY_SIZE);
        return entry;
    }

    private ByteBuffer toEntryNative2() {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put((byte) STATUS_DATESTAMP);
        for (int slot = 0; slot < datestamps.length; slot++) {
            DateStamp[] ds = datestamps[slot];
            entry.put((byte) (ds[CREATE].days & 0xFF));
            entry.put((byte) (ds[CREATE].days >>> 8));
            entry.put((byte) bin2bcd(ds[CREATE].hour & 0xFF));
            entry.put((byte) bin2bcd(ds[CREATE].minute & 0xFF));
            entry.put((byte) (ds[MODIFY].days & 0xFF));
            entry.put((byte) (ds[MODIFY].days >>> 8));
            entry.put((byte) bin2bcd(ds[MODIFY].hour & 0xFF));
            entry.put((byte) bin2bcd(ds[MODIFY].minute & 0xFF));
            entry.put(passwordModes[slot]);
            entry.put((byte) 0); // reserved
        }
        entry.position(0);
        entry.limit(ENTRY_SIZE);
        return entry;
    }
}
