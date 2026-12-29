/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A list of items, which scrolls. One item can be selected, or more after {@link #multiSelect()}. Items which are wider
 * than the list are shortened.
 *
 * @param <T> type of items
 */
public interface ListBox<T> extends Widget<ListBox<T>> {

    /**
     * Replaces the items. Selected items which are among the new ones stay selected.
     *
     * @param items new items; can be empty
     * @return this
     */
    ListBox<T> items(List<T> items);

    /**
     * Sets how items are shown. {@link Object#toString()} is used at first.
     *
     * @param format returns the text of an item
     * @return this
     */
    ListBox<T> format(Function<? super T, String> format);

    /**
     * Sets the look of items.
     *
     * @param style returns the styles of an item; empty for a plain look
     * @return this
     */
    ListBox<T> itemStyle(Function<? super T, Set<Style>> style);

    /**
     * Sets explanations of items. A graphical window shows them when the mouse stops over an item, a terminal when the item
     * is selected.
     *
     * @param tooltip returns the explanation of an item; empty for none
     * @return this
     */
    ListBox<T> itemTooltip(Function<? super T, String> tooltip);

    /**
     * Selects only this item and scrolls to it.
     *
     * @param item one of the items
     * @return this
     * @throws IllegalArgumentException if it is not among the items
     */
    ListBox<T> select(T item);

    /**
     * Returns the selected item. If there are more, it is the first of them.
     *
     * @return selected item; empty if nothing is selected
     */
    Optional<T> getSelected();

    /**
     * Allows the user to select more items: by Ctrl or Shift and a click in a graphical window, by Space in a terminal.
     *
     * @return this
     */
    ListBox<T> multiSelect();

    /**
     * Returns all selected items.
     *
     * @return items in the order of the list; empty if nothing is selected
     */
    List<T> getAllSelected();

    /**
     * Sets a callback for a selection made by the user.
     *
     * @param action called with the item returned by {@link #getSelected()}
     * @return this
     */
    ListBox<T> onSelect(Consumer<? super T> action);

    /**
     * Sets a callback for a double click or Enter on an item.
     *
     * @param action called with the item
     * @return this
     */
    ListBox<T> onOpen(Consumer<? super T> action);

    /**
     * Opens an item by a single click already, like a link.
     *
     * @return this
     * @see #onOpen(Consumer)
     */
    ListBox<T> openOnClick();
}
