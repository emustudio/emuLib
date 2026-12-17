/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

/**
 * How a disk stores file timestamps.
 * <p>
 * CP/M 2.2 has no timestamps. Third-party BDOS replacements and CP/M 3 added them in ways that are not compatible
 * with each other. The disk does not say which one it uses, so the {@link CpmFormat} profile names it.
 * <p>
 * The setting matters even when timestamps are not wanted. Each method reserves some directory entries, and
 * {@link CpmFileSystem} must not put file entries there. With the wrong setting, a new file can overwrite
 * timestamps, or a timestamp entry can be taken for a file.
 * <p>
 * {@link #NATIVE} and {@link #NATIVE2} both put a timestamp entry with status {@code 21h} at every fourth directory
 * entry, which is the last entry of each 128-byte record. It holds the stamps of the three entries before it, one
 * stamp set per directory entry rather than per file. The two differ in the layout of the entry; see
 * {@link net.emustudio.emulib.io.cpmfs.entry.CpmNativeDate}. A single stamp has the
 * {@link net.emustudio.emulib.io.cpmfs.entry.DateStamp} format in both.
 *
 * @see <a href="https://www.seasip.info/Cpm/dosses.html">BDOS replacements for CP/M 2 and 3 (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – native and DateStamper time
 * stamps</a>
 */
public enum DateFormat {
    /**
     * No timestamps. Every directory entry can hold a file.
     */
    NOT_USED,

    /**
     * Timestamps of Z80DOS and DOS+, as described on the seasip CP/M 2.2 page:
     * <pre>
     * 21 00 C1 C1 M1 M1 M1 M1 A1 A1 A1 A1 C2 C2 M2 M2
     * M2 M2 A2 A2 A2 A2 C3 C3 M3 M3 M3 M3 A3 A3 A3 A3
     * </pre>
     * {@code Cn} is the creation date of entry {@code n} (days only, 2 bytes), {@code Mn} the modification and
     * {@code An} the access date and time (4 bytes each).
     *
     * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc formats, "Date stamps" (seasip.info)</a>
     */
    NATIVE,

    /**
     * Timestamps of CP/M 3. P2DOS uses the same layout, and ZSDOS can use it through its stamp module:
     * <pre>
     * 21 C1 C1 C1 C1 M1 M1 M1 M1 P1 00 C2 C2 C2 C2 M2
     * M2 M2 M2 P2 00 C3 C3 C3 C3 M3 M3 M3 M3 P3 00 00
     * </pre>
     * {@code Cn} is the creation date and time of entry {@code n} and {@code Mn} the modification date and time
     * (4 bytes each). CP/M 3 can record the access time in {@code Cn} instead, if the
     * {@link net.emustudio.emulib.io.cpmfs.entry.CpmPlusDiscLabel disc label} asks for it; this package always
     * treats it as the creation time. {@code Pn} is the CP/M 3 password mode of the entry; cpm(5) lists these bytes
     * as unused.
     *
     * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats, "Date stamps"
     * (seasip.info)</a>
     */
    NATIVE2,

    /**
     * DateStamper timestamps. DateStamper is an add-on for CP/M 2.2, also supported by ZSDOS. It keeps the stamps
     * in a read-only file {@code !!!TIME&.DAT} that must be the first directory entry, with one 16-byte stamp per
     * directory entry.
     * <p>
     * This package does not read or write these stamps. It only keeps entry 0 of every directory record free of new
     * files, so that the {@code !!!TIME&.DAT} entry is never overwritten.
     *
     * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html#DateStamper_time_stamps">cpm(5),
     * "DateStamper time stamps"</a>
     */
    DATE_STAMPER
}
