/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A field with one line of text, which also offers some texts. The user can choose one of them, or write another one.
 */
public interface ComboField extends Widget<ComboField> {

    /**
     * Replaces the offered texts. The text in the field stays.
     *
     * @param items offered texts; can be empty
     * @return this
     */
    ComboField items(List<String> items);

    /**
     * Sets how offered texts are shown, e.g. with an explanation. The field gets the offered text itself. Texts are
     * shown as they are at first.
     *
     * @param format returns what is shown for an offered text
     * @return this
     */
    ComboField format(Function<String, String> format);

    /**
     * Changes the text in the field.
     *
     * @param text new text; it does not have to be among the offered ones
     * @return this
     */
    ComboField text(String text);

    /**
     * Returns the text in the field, including one which the user is just editing.
     *
     * @return text
     */
    String getText();

    /**
     * Sets a callback for an edit or a choice made by the user.
     *
     * @param action called with the new text
     * @return this
     */
    ComboField onChange(Consumer<String> action);
}
