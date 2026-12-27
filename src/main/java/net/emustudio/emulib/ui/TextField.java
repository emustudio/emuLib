/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.function.Consumer;

/**
 * A field with one line of text.
 */
public interface TextField extends Widget<TextField> {

    /**
     * Changes the text.
     *
     * @param text new text
     * @return this
     */
    TextField text(String text);

    /**
     * Returns the text, including one which the user is just editing.
     *
     * @return text
     */
    String getText();

    /**
     * Allows or forbids editing. The user can select and copy the text in both cases.
     *
     * @param editable true if the user can edit the text
     * @return this
     */
    TextField editable(boolean editable);

    /**
     * Sets the usual length of the text, which determines the width of the field.
     *
     * @param characters number of characters, at least 1
     * @return this
     */
    TextField length(int characters);

    /**
     * Sets a callback for an edit made by the user.
     *
     * @param action called with the new text after each edit
     * @return this
     */
    TextField onChange(Consumer<String> action);

    /**
     * Sets a callback for the Enter key.
     *
     * @param action called with the text
     * @return this
     */
    TextField onEnter(Consumer<String> action);
}
