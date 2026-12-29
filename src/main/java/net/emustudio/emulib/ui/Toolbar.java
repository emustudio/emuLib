/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;

/**
 * A line of buttons and other small controls. Each method adds a new one at the end.
 */
public interface Toolbar extends Widget<Toolbar> {

    /**
     * Adds a button. If it gets an {@link Button#icon(java.net.URL) icon}, a graphical window can show the text only as a
     * tooltip.
     *
     * @param text   text of the button; must not be empty
     * @param action called when the user presses the button
     * @return new button
     * @throws IllegalArgumentException if the text is empty
     */
    Button button(String text, Runnable action);

    /**
     * Adds a two-state button, which is off at first.
     *
     * @param text text of the button; must not be empty
     * @return new toggle
     * @throws IllegalArgumentException if the text is empty
     */
    Toggle toggle(String text);

    /**
     * Adds a choice of one item. The first item is selected at first. If it gets an {@link Choice#icon(java.net.URL) icon},
     * a graphical window shows the label only as a tooltip.
     *
     * @param label label; empty for none
     * @param items items; can be empty
     * @param <T>   type of items
     * @return new choice
     */
    <T> Choice<T> choice(String label, List<T> items);

    /**
     * Adds a slider. A graphical window shows it as a button which opens a vertical slider with the text and the value;
     * the value of a slider from 0 to 100 is shown in percent. If it gets an {@link Slider#icon(java.net.URL) icon}, the
     * text of the button is shown only as a tooltip. A terminal shows the slider directly in the toolbar.
     *
     * @param text text of the slider; must not be empty
     * @param min  the lowest value, which is selected at first
     * @param max  the highest value
     * @return new slider
     * @throws IllegalArgumentException      if the text is empty, or the lowest value is greater than the highest
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Slider slider(String text, int min, int max) {
        throw new UnsupportedOperationException("The application does not support sliders in a toolbar");
    }

    /**
     * Adds a text.
     *
     * @param text text
     * @return new label
     */
    Label label(String text);

    /**
     * Adds a line between groups of controls.
     *
     * @return this
     */
    Toolbar separator();

    /**
     * Adds free space, which moves the following controls to the end of the toolbar.
     *
     * @return this
     */
    Toolbar space();
}
