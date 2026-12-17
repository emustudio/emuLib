/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * A CP/M timestamp: a day number, an hour and a minute.
 * <p>
 * On disk, a stamp has 4 bytes: the day number as a 16-bit value (low byte first), then the hour and the minute in
 * BCD. This is the format of CP/M 3, P2DOS, Z80DOS and DOS+, used by {@link CpmNativeDate} and
 * {@link CpmPlusDiscLabel}. The specification counts days from 1 January 1978 as day 1. This class holds binary
 * values; the entry classes convert from and to BCD. A day number of 0 ({@link #EMPTY}) is used where there is no
 * stamp.
 * <p>
 * <b>Known difference:</b> {@link #dateTime} and {@link #now()} count 1 January 1978 as day 0, so they are one day
 * off from the specification. Stamps written here read back correctly here, but a stamp written by CP/M shows one
 * day later than CP/M meant, and CP/M shows a stamp written here one day earlier.
 *
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats, "Date stamps" (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – native time stamps</a>
 */
public class DateStamp {
    /** 1 January 1978, the date CP/M counts days from. */
    public final static LocalDate FIRST_DAY = LocalDate.of(1978, 1, 1);
    /** All fields 0; written where there is no stamp. */
    public final static DateStamp EMPTY = new DateStamp(0, 0, 0);

    /** Day number as stored on disk, 0–65535. */
    public final int days;
    /** Hour, 0–23, binary (not BCD). */
    public final int hour;
    /** Minute, 0–59, binary (not BCD). */
    public final int minute;

    /** {@link #FIRST_DAY} plus {@link #days} days, at {@link #hour}:{@link #minute}. See the class note on day 0. */
    public final LocalDateTime dateTime;

    /**
     * Creates a stamp.
     *
     * @param days   day number as stored on disk
     * @param hour   hour, binary
     * @param minute minute, binary
     * @throws java.time.DateTimeException if the hour or minute is out of range
     */
    public DateStamp(int days, int hour, int minute) {
        this.days = days;
        this.hour = hour;
        this.minute = minute;
        this.dateTime = FIRST_DAY.plusDays(days).atTime(hour, minute);
    }

    /**
     * Creates a DateStamp from the current system date and time.
     * <p>
     * Days are counted the same way as in {@link #dateTime}, so the result reads back as today.
     *
     * @return DateStamp representing current date/time in CP/M format
     */
    public static DateStamp now() {
        LocalDateTime now = LocalDateTime.now();
        int days = (int) ChronoUnit.DAYS.between(FIRST_DAY, now.toLocalDate());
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
        return dateTime.toString();
    }
}
