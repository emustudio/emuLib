/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.IntConsumer;

/**
 * Selection of a value by moving a handle, e.g. volume.
 */
public interface Slider extends Widget<Slider> {

    /**
     * Moves the handle.
     *
     * @param value new value
     * @return this
     * @throws IllegalArgumentException if the value is out of the range
     */
    Slider value(int value);

    /**
     * Returns the value.
     *
     * @return value
     */
    int getValue();

    /**
     * Sets an icon of the button which opens a slider in a {@link Toolbar#slider(String, int, int) toolbar}. Other
     * sliders and a terminal ignore it.
     *
     * @param image SVG or PNG image, usually from {@link Class#getResource(String)}
     * @return this
     */
    default Slider icon(URL image) {
        return this;
    }

    /**
     * Sets a callback for a move made by the user.
     *
     * @param action called with the new value, also while the handle is moving
     * @return this
     */
    Slider onChange(IntConsumer action);
}
