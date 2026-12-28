/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * A screen of pixels, e.g. of a home computer. emuStudio enlarges the picture to the size of the window and keeps the
 * ratio of its sides.
 */
public interface PixelScreen extends Widget<PixelScreen> {

    /**
     * Shows a picture. The pixels are copied, so the array can be used for the next picture. If pictures come faster than
     * they are drawn, only the last one is shown.
     *
     * @param pixels colors {@code 0xRRGGBB} by rows, from the upper left corner; the length must be width × height
     * @throws IllegalArgumentException if the length is different
     */
    void draw(int[] pixels);

    /**
     * Changes the size and makes the screen black.
     *
     * @param width  width in pixels, at least 1
     * @param height height in pixels, at least 1
     * @throws IllegalArgumentException if a size is lower than 1
     */
    void resize(int width, int height);

    /**
     * Draws the screen in a picture, e.g. of the original monitor. The picture is as large as the place for the screen
     * allows, and keeps its proportions.
     * <p>
     * The pixels fill the given area of the picture, so the area gives the ratio of sides of the screen.
     *
     * @param image  PNG image, usually from {@link Class#getResource(String)}
     * @param x      left edge of the area in the picture, in pixels
     * @param y      upper edge of the area in the picture, in pixels
     * @param width  width of the area, at least 1
     * @param height height of the area, at least 1
     * @return this
     * @throws IllegalArgumentException      if a size is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default PixelScreen background(URL image, int x, int y, int width, int height) {
        throw new UnsupportedOperationException("The application does not support a background of a pixel screen");
    }

    /**
     * Makes a round knob in the background picture turn. The user drags it up or down, or uses the mouse wheel. Its value
     * is from 0 to 100, and the picture shows it at 50.
     *
     * @param name     name of the knob, shown as its tooltip
     * @param x        center of the knob in the picture, in pixels
     * @param y        center of the knob in the picture, in pixels
     * @param radius   radius of the part which turns, at least 1
     * @param onChange called with the new value, also while the knob is turning
     * @return this
     * @throws IllegalArgumentException      if the radius is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default PixelScreen knob(String name, int x, int y, int radius, IntConsumer onChange) {
        throw new UnsupportedOperationException("The application does not support knobs of a pixel screen");
    }

    /**
     * Makes a round switch in the background picture turn on and off by a click. The picture shows it turned on.
     *
     * @param name     name of the switch, shown as its tooltip
     * @param x        center of the switch in the picture, in pixels
     * @param y        center of the switch in the picture, in pixels
     * @param radius   radius of the part which turns, at least 1
     * @param onChange called with true if the switch was turned on, false if off
     * @return this
     * @throws IllegalArgumentException      if the radius is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default PixelScreen knobSwitch(String name, int x, int y, int radius, Consumer<Boolean> onChange) {
        throw new UnsupportedOperationException("The application does not support switches of a pixel screen");
    }

    /**
     * Turns a round lamp in the background picture on or off. The picture shows it turned on.
     *
     * @param x      center of the lamp in the picture, in pixels
     * @param y      center of the lamp in the picture, in pixels
     * @param radius radius of the lamp, at least 1
     * @param on     true if the lamp shines
     * @return this
     * @throws IllegalArgumentException      if the radius is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default PixelScreen lamp(int x, int y, int radius, boolean on) {
        throw new UnsupportedOperationException("The application does not support lamps of a pixel screen");
    }

    /**
     * Sets a listener of keys, which are pressed when this screen is focused. A click on the screen focuses it.
     *
     * @param listener listener
     * @return this
     */
    PixelScreen onKey(KeyListener listener);
}
