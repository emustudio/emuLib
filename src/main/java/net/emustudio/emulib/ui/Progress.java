/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A bar which shows how much of a work is done.
 */
public interface Progress extends Widget<Progress> {

    /**
     * Sets the part which is done.
     *
     * @param done number between 0 and 1
     * @return this
     * @throws IllegalArgumentException if the number is out of range
     */
    Progress value(double done);

    /**
     * Shows that the work goes on, but nobody knows how much is left. {@link #value(double)} ends it.
     *
     * @return this
     */
    Progress unknown();

    /**
     * Sets a text shown with the bar, e.g. {@code 01:15 / 04:30}. The percentage is shown at first.
     *
     * @param text text
     * @return this
     */
    Progress text(String text);
}
