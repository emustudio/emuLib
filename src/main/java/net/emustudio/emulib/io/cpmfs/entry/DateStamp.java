/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import java.nio.ByteBuffer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static net.emustudio.emulib.number.Numbers.bcd2bin;
import static net.emustudio.emulib.number.Numbers.bin2bcd;

/**
 * A CP/M timestamp: a day number, an hour and a minute.
 * <p>
 * On disk, a stamp has {@link #SIZE} bytes: the day number as a 16-bit value (low byte first), then the hour and the
 * minute in packed BCD, for example {@code 23h} for 23. This is the format of CP/M 3, P2DOS, Z80DOS and DOS+, used by
 * {@link CpmNativeDate} and {@link CpmPlusDiscLabel}. {@link #read(ByteBuffer)} and {@link #write(ByteBuffer)}
 * convert it; the fields hold binary values. The specification counts days from 1 January 1978 as day 1, so day
 * {@code n} is {@code n - 1} days after {@link #FIRST_DAY}.
 * <p>
 * A day number of 0 ({@link #EMPTY}) means there is no stamp. Its {@link #dateTime} is 31 December 1977, the day
 * before day 1, so check {@link #days} rather than the date to find a missing stamp.
 * <p>
 * A stamp read from a disk can be invalid: its hour or minute byte is not BCD (a digit above 9, such as {@code 1Ah}),
 * or is out of range (above 23 or 59). Neither the BDOS nor the specification checks these bytes, so a foreign or
 * damaged disk can contain them. Such a stamp is kept rather than rejected. Otherwise, one bad stamp would make the
 * whole directory unreadable, and rewriting an SFCB for a new file would change the stamps of the other two files.
 * {@link #isValid()} is false, {@link #dateTime} is {@code null}, and {@link #write(ByteBuffer)} writes the original
 * bytes back.
 *
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats, "Date stamps" (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – native time stamps</a>
 */
public class DateStamp {
    /** 1 January 1978, day 1 of the CP/M day count. */
    public final static LocalDate FIRST_DAY = LocalDate.of(1978, 1, 1);
    /** All fields 0; written where there is no stamp. */
    public final static DateStamp EMPTY = new DateStamp(0, 0, 0);
    /** Size of a stamp on disk in bytes. */
    public final static int SIZE = 4;

    /** Day number as stored on disk, 0–65535. */
    public final int days;
    /**
     * Hour, 0–23, binary (not BCD). For an {@link #isValid() invalid} stamp, this is the BCD byte decoded digit by
     * digit, which can be out of range or wrong.
     */
    public final int hour;
    /**
     * Minute, 0–59, binary (not BCD). For an {@link #isValid() invalid} stamp, this is the BCD byte decoded digit by
     * digit, which can be out of range or wrong.
     */
    public final int minute;

    /**
     * {@link #FIRST_DAY} plus {@code days - 1} days, at {@link #hour}:{@link #minute}. For day 0 (no stamp), this is
     * 31 December 1977. {@code null} if the stamp is not {@link #isValid() valid}.
     */
    public final LocalDateTime dateTime;

    private final byte hourBcd;
    private final byte minuteBcd;

    /**
     * Creates a stamp.
     *
     * @param days   day number as stored on disk
     * @param hour   hour, binary
     * @param minute minute, binary
     * @throws java.time.DateTimeException if the hour or minute is out of range
     */
    public DateStamp(int days, int hour, int minute) {
        // atTime checks the range before bin2bcd could fail on it
        this(days, hour, minute, FIRST_DAY.plusDays(days - 1L).atTime(hour, minute),
                (byte) bin2bcd(hour), (byte) bin2bcd(minute));
    }

    private DateStamp(int days, int hour, int minute, LocalDateTime dateTime, byte hourBcd, byte minuteBcd) {
        this.days = days;
        this.hour = hour;
        this.minute = minute;
        this.dateTime = dateTime;
        this.hourBcd = hourBcd;
        this.minuteBcd = minuteBcd;
    }

    /**
     * Reads a 4-byte stamp at the buffer position and advances it.
     * <p>
     * Invalid hour or minute bytes do not throw; the stamp keeps them and {@link #isValid()} returns false.
     *
     * @param buffer buffer with at least {@link #SIZE} bytes remaining
     * @return the stamp
     */
    public static DateStamp read(ByteBuffer buffer) {
        int days = (buffer.get() & 0xFF) | ((buffer.get() & 0xFF) << 8);
        byte hourBcd = buffer.get();
        byte minuteBcd = buffer.get();
        int hour = bcd2bin(hourBcd);
        int minute = bcd2bin(minuteBcd);
        boolean valid = isBcd(hourBcd) && isBcd(minuteBcd) && hour <= 23 && minute <= 59;
        LocalDateTime dateTime = valid ? FIRST_DAY.plusDays(days - 1L).atTime(hour, minute) : null;
        return new DateStamp(days, hour, minute, dateTime, hourBcd, minuteBcd);
    }

    private static boolean isBcd(byte value) {
        return (value & 0x0F) <= 9 && ((value >>> 4) & 0x0F) <= 9;
    }

    /**
     * Writes this stamp as 4 bytes at the buffer position and advances it. An invalid stamp writes the bytes it was
     * read from.
     *
     * @param buffer buffer with at least {@link #SIZE} bytes remaining
     */
    public void write(ByteBuffer buffer) {
        buffer.put((byte) days).put((byte) (days >>> 8)).put(hourBcd).put(minuteBcd);
    }

    /**
     * Checks that the hour and minute are BCD and in range. Only stamps read by {@link #read(ByteBuffer)} can be
     * invalid.
     *
     * @return true if {@link #dateTime} is set
     */
    public boolean isValid() {
        return dateTime != null;
    }

    /**
     * Creates a DateStamp from the current system date and time.
     * <p>
     * Today is day 1 plus the days since {@link #FIRST_DAY}, so CP/M and {@link #dateTime} both read it as today.
     *
     * @return DateStamp representing current date/time in CP/M format
     */
    public static DateStamp now() {
        LocalDateTime now = LocalDateTime.now();
        int days = (int) ChronoUnit.DAYS.between(FIRST_DAY, now.toLocalDate()) + 1;
        return new DateStamp(days, now.getHour(), now.getMinute());
    }

    /**
     * Creates a DateStamp with only the date portion (hour and minute set to 0).
     * Used by NATIVE format where creation timestamp has only the date.
     *
     * @return DateStamp with only date portion
     */
    public DateStamp dateOnly() {
        return new DateStamp(days, 0, 0);
    }

    @Override
    public String toString() {
        if (dateTime == null) {
            return String.format("invalid (day %d, hour %02Xh, minute %02Xh)", days, hourBcd & 0xFF, minuteBcd & 0xFF);
        }
        return dateTime.toString();
    }
}
