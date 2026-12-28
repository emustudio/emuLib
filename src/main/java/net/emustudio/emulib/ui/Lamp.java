/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;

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

    /**
     * Draws the lamp by pictures, e.g. of a lamp of the original device. The label is above them. A terminal does not show
     * the pictures, but the label is above the lamp there too.
     *
     * @param off PNG image of the lamp without light, usually from {@link Class#getResource(String)}
     * @param on  PNG image of the lamp with light
     * @return this
     */
    Lamp images(URL off, URL on);
}
