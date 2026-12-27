/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A lamp with a label, which shows whether something is on. {@link Style#ERROR} means that light is a warning.
 */
public interface Lamp extends Widget<Lamp> {

    /**
     * Turns the lamp on or off.
     *
     * @param on true for light
     * @return this
     */
    Lamp on(boolean on);

    /**
     * Tells whether the lamp is on.
     *
     * @return true if it is on
     */
    boolean isOn();
}
