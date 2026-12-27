/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Container with a title. Widgets are below each other.
 */
public interface Section extends Container<Section> {

    /**
     * Changes the title.
     *
     * @param title new title
     * @return this
     */
    Section title(String title);
}
