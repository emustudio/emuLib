/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import java.nio.ByteBuffer;

/**
 * One 32-byte CP/M directory entry.
 * <p>
 * The first byte, the status, tells how to read the remaining 31 bytes:
 * <ul>
 *   <li>{@code 00h}–{@code 0Fh}: file extent in user area 0–15 ({@link CpmFile})</li>
 *   <li>{@code 10h}–{@code 1Fh}: CP/M 3 password for a file in user area 0–15 ({@link CpmPlusPassword})</li>
 *   <li>{@code 20h}: CP/M 3 disc label ({@link CpmPlusDiscLabel})</li>
 *   <li>{@code 21h}: timestamps for the previous three entries ({@link CpmNativeDate})</li>
 *   <li>{@code E5h}: unused entry</li>
 * </ul>
 * Some CP/M 2.2 systems also use statuses {@code 10h}–{@code 1Fh} for files in user areas 16–31. This package reads
 * those entries as CP/M 3 passwords.
 *
 * @see <a href="https://www.seasip.info/Cpm/format22.html">CP/M 2.2 disc format</a>
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3 disc format</a>
 */
public interface CpmEntry {

    /**
     * Returns the status byte of an entry without consuming it.
     * <p>
     * The buffer position is reset to 0, so the entry can be parsed afterwards.
     *
     * @param entry directory entry, positioned at its first byte
     * @return status byte
     */
    static byte getStatus(ByteBuffer entry) {
        try {
            return entry.get();
        } finally {
            entry.position(0);
        }
    }
}
