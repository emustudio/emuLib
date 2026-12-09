/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import javax.annotation.concurrent.NotThreadSafe;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Combo box model keeping the 10 most recently added items, most recent first.
 * Access the model on the Swing event dispatch thread when it is attached to a component.
 * <p>
 * The first added item becomes selected; later additions do not change the selection.
 *
 * @param <T> item type
 */
@NotThreadSafe
public class CachedComboBoxModel<T> extends AbstractListModel<T> implements ComboBoxModel<T> {
    private static final int LIMIT = 10;
    private final List<T> items = new ArrayList<>();
    private Object selected;

    /**
     * Adds an item to the front. An already present item is moved to the front; the oldest item is dropped
     * when the limit is exceeded.
     *
     * @param item item to add
     * @throws NullPointerException if the item is null
     */
    public void add(T item) {
        int previousIndex = items.indexOf(Objects.requireNonNull(item));
        if (previousIndex >= 0) {
            items.remove(previousIndex);
            items.add(0, item);
            fireContentsChanged(this, 0, previousIndex);
        } else {
            if (items.size() == LIMIT) {
                items.remove(LIMIT - 1);
                fireIntervalRemoved(this, LIMIT - 1, LIMIT - 1);
            }
            items.add(0, item);
            fireIntervalAdded(this, 0, 0);
        }
        if (selected == null) {
            setSelectedItem(item);
        }
    }

    @Override
    public void setSelectedItem(Object item) {
        if (!Objects.equals(selected, item)) {
            selected = item;
            fireContentsChanged(this, -1, -1);
        }
    }

    @Override
    public Object getSelectedItem() {
        return selected;
    }

    @Override
    public int getSize() {
        return items.size();
    }

    @Override
    public T getElementAt(int index) {
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }
}
