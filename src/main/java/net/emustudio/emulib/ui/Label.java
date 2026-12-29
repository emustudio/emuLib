/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A text which the user cannot edit.
 */
public interface Label extends Widget<Label> {

    /**
     * Changes the text.
     *
     * @param text new text; it can have more lines
     * @return this
     */
    Label text(String text);

    /**
     * Breaks lines which are too long, between words. Lines are not broken at first.
     *
     * @param characters the longest line, at least 1
     * @return this
     * @throws IllegalArgumentException if the number is lower than 1
     */
    Label wrap(int characters);

    /**
     * Shortens the text in the middle if there is not enough space for it, e.g. {@code a-very-…-name.tap}. The user can read
     * the whole text in a tooltip, or select it. Use it for texts of unknown length, such as names of files. The label then
     * does not make its container wider.
     *
     * @return this
     */
    Label shorten();

    /**
     * Puts the text to the middle of the free width, e.g. as a caption above other widgets. It is on the left at first.
     *
     * @return this
     */
    Label center();
}
