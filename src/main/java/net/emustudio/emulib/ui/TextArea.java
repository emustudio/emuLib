/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.function.Consumer;

/**
 * More lines of text, which scroll. The user can select and copy the text.
 */
public interface TextArea extends Widget<TextArea> {

    /**
     * Replaces the whole text.
     *
     * @param text new text
     * @return this
     */
    TextArea text(String text);

    /**
     * Adds a text to the end. If the end was visible, the area scrolls to the new end.
     *
     * @param text text; a new line must be a part of it
     * @return this
     */
    TextArea append(String text);

    /**
     * Returns the text.
     *
     * @return whole text
     */
    String getText();

    /**
     * Allows or forbids editing.
     *
     * @param editable true if the user can edit the text
     * @return this
     */
    TextArea editable(boolean editable);

    /**
     * Sets a callback for an edit made by the user.
     *
     * @param action called with the whole text after each edit
     * @return this
     */
    TextArea onChange(Consumer<String> action);
}
