/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Panels of which only one is visible. The first one is selected at first.
 */
public interface Tabs extends Widget<Tabs> {

    /**
     * Adds a new panel at the end.
     *
     * @param title title of the tab
     * @return new panel
     */
    Panel tab(String title);

    /**
     * Selects a tab.
     *
     * @param tab panel returned by {@link #tab(String)}
     * @return this
     * @throws IllegalArgumentException if the panel is not one of these tabs
     */
    Tabs select(Panel tab);
}
