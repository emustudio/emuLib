/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.function.Consumer;

/**
 * A screen of pixels, e.g. of a home computer. emuStudio enlarges the picture to the size of the window and keeps the
 * ratio of its sides. {@link Image#pixelScreen(Area, int, int)} puts a screen in a picture, e.g. of the original monitor.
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
     * Sets a listener of keys, which are pressed when this screen is focused. A click on the screen focuses it.
     *
     * @param listener listener
     * @return this
     */
    PixelScreen onKey(KeyListener listener);

    /**
     * Sets a callback for the keyboard focus. When the screen loses the focus or closes, releases of the keys held at that
     * moment will not come, so a plugin which remembers held keys, e.g. of a keyboard matrix, should release them all.
     *
     * @param action called with true if the screen got the focus, false if it lost it or closed
     * @return this
     */
    PixelScreen onFocus(Consumer<Boolean> action);
}
