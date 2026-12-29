/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Selection of one item from a few, e.g. a drop-down list.
 *
 * @param <T> type of items
 */
public interface Choice<T> extends Widget<Choice<T>> {

    /**
     * Replaces the items. If the selected item is not among the new ones, the first one which can be selected is
     * selected, see {@link #itemEnabled(Predicate)}. If there is none, no item is selected.
     *
     * @param items new items; can be empty
     * @return this
     */
    Choice<T> items(List<T> items);

    /**
     * Sets how items are shown. {@link Object#toString()} is used at first.
     *
     * @param format returns the text of an item
     * @return this
     */
    Choice<T> format(Function<? super T, String> format);

    /**
     * Sets explanations of items. A graphical window shows them when the mouse stops over an item in the open list.
     *
     * @param tooltip returns the explanation of an item; empty for none
     * @return this
     */
    Choice<T> itemTooltip(Function<? super T, String> tooltip);

    /**
     * Sets which items the user can select. All of them at first. If the selected item is not one of them, the first item
     * which can be selected is selected. If there is none, no item is selected.
     *
     * @param enabled returns true if an item can be selected. It can be called on any thread.
     * @return this
     */
    Choice<T> itemEnabled(Predicate<? super T> enabled);

    /**
     * Selects an item.
     *
     * @param item one of the items
     * @return this
     * @throws IllegalArgumentException if it is not among the items, or if it cannot be selected
     */
    Choice<T> select(T item);

    /**
     * Returns the selected item.
     *
     * @return selected item; empty only if there is no item which can be selected
     */
    Optional<T> getSelected();

    /**
     * Sets an icon of a choice in a {@link Toolbar#choice(String, List) toolbar}. A graphical window shows it in front of
     * the selected item, and the label only as a tooltip. Other choices and a terminal ignore it.
     *
     * @param image SVG or PNG image, usually from {@link Class#getResource(String)}
     * @return this
     */
    default Choice<T> icon(URL image) {
        return this;
    }

    /**
     * Sets a callback for a selection made by the user.
     *
     * @param action called with the selected item
     * @return this
     */
    Choice<T> onChange(Consumer<? super T> action);
}
