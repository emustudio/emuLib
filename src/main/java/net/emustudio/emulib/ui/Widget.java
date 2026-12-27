/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A part of a window. Methods which change it return the same widget, so calls can be chained.
 *
 * @param <W> type of the widget
 */
public interface Widget<W extends Widget<W>> {

    /**
     * Lets the widget take the free space of its container: the width in a row, the height elsewhere. If more widgets
     * grow, they share the space equally.
     *
     * @return this
     */
    W grow();

    /**
     * Sets the style. It replaces the previous one.
     *
     * @param styles styles; none means a plain look
     * @return this
     */
    W style(Style... styles);

    /**
     * Sets a short explanation. A graphical window shows it when the mouse stops over the widget, a terminal when the
     * widget is focused.
     *
     * @param text explanation; empty for none
     * @return this
     */
    W tooltip(String text);

    /**
     * Allows or forbids the user to use the widget and everything inside it. Widgets are enabled at first.
     *
     * @param enabled true if the user can use it
     * @return this
     */
    W enabled(boolean enabled);

    /**
     * Shows or hides the widget. A hidden widget takes no space. Widgets are visible at first.
     *
     * @param visible true if the widget should be visible
     * @return this
     */
    W visible(boolean visible);

    /**
     * Moves the keyboard focus to this widget, if its window is open.
     */
    void focus();
}
