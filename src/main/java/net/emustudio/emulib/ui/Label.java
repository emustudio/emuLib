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
}
