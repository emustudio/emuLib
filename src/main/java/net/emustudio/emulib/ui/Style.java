/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Meaning of a text. The look is up to emuStudio and depends on the theme or the terminal.
 */
public enum Style {
    /**
     * Important text.
     */
    BOLD,
    /**
     * Less important text, e.g. a hint.
     */
    MUTED,
    /**
     * Something the user should know about, but which is not a problem.
     */
    WARNING,
    /**
     * A problem.
     */
    ERROR,
    /**
     * A part which should catch the eye, e.g. the current item.
     */
    HIGHLIGHT,
    /**
     * Characters of the same width, e.g. for numbers in columns.
     */
    MONOSPACE
}
