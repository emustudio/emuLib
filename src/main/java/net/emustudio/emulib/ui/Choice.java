/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Selection of one item from a few, e.g. a drop-down list.
 *
 * @param <T> type of items
 */
public interface Choice<T> extends Widget<Choice<T>> {

    /**
     * Replaces the items. If the selected item is not among the new ones, the first one is selected.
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
     * Selects an item.
     *
     * @param item one of the items
     * @return this
     * @throws IllegalArgumentException if it is not among the items
     */
    Choice<T> select(T item);

    /**
     * Returns the selected item.
     *
     * @return selected item; empty only if there are no items
     */
    Optional<T> getSelected();

    /**
     * Sets a callback for a selection made by the user.
     *
     * @param action called with the selected item
     * @return this
     */
    Choice<T> onChange(Consumer<? super T> action);
}
