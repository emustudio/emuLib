/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Two panels with a divider, which the user can move.
 */
public interface Split extends Widget<Split> {

    /**
     * Returns the left or the upper panel.
     *
     * @return first panel, always the same
     */
    Panel first();

    /**
     * Returns the right or the lower panel.
     *
     * @return second panel, always the same
     */
    Panel second();

    /**
     * Moves the divider. It is in the middle at first.
     *
     * @param first part of the space given to the first panel, between 0 and 1
     * @return this
     * @throws IllegalArgumentException if the number is out of range
     */
    Split ratio(double first);
}
