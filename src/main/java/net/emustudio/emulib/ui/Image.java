/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A picture. A terminal does not show it, so important information must be in a text too.
 * <p>
 * It can have keys, e.g. a picture of the original keyboard.
 */
public interface Image extends Widget<Image> {

    /**
     * Changes the picture.
     *
     * @param image PNG or GIF image, usually from {@link Class#getResource(String)}. A GIF can be animated.
     * @return this
     */
    Image image(URL image);

    /**
     * Shows the picture in another size than it has. A picture with a higher resolution is then sharp on every display. If
     * the place is narrower, the picture is smaller and keeps its proportions.
     *
     * @param width  width, at least 1
     * @param height height, at least 1
     * @return this
     * @throws IllegalArgumentException      if a size is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image size(int width, int height) {
        throw new UnsupportedOperationException("The application does not support a size of a picture");
    }

    /**
     * Sets how the keys look when the user points at them or presses them. Both pictures must be as large as the main one;
     * a key in that state is drawn from the same place of the other picture.
     *
     * @param hovered picture with all keys under the mouse
     * @param pressed picture with all keys pressed
     * @return this
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image keyImages(URL hovered, URL pressed) {
        throw new UnsupportedOperationException("The application does not support keys of a picture");
    }

    /**
     * Makes a part of the picture a key. It is pressed as long as the user holds the mouse button. Keys do not take the
     * focus.
     *
     * @param name     name of the key, for users who cannot see the picture
     * @param x        left edge of the key in the picture, in pixels
     * @param y        upper edge of the key in the picture, in pixels
     * @param width    width of the key, at least 1
     * @param height   height of the key, at least 1
     * @param onChange called with true if the key was pressed, false if released
     * @return this
     * @throws IllegalArgumentException      if a size is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image key(String name, int x, int y, int width, int height, Consumer<Boolean> onChange) {
        throw new UnsupportedOperationException("The application does not support keys of a picture");
    }

    /**
     * Makes a part of the picture a key which stays pressed after a click, until the next click. Use it for keys which the
     * user holds together with another one, e.g. Shift.
     *
     * @param name     name of the key, for users who cannot see the picture
     * @param x        left edge of the key in the picture, in pixels
     * @param y        upper edge of the key in the picture, in pixels
     * @param width    width of the key, at least 1
     * @param height   height of the key, at least 1
     * @param onChange called with true if the key was pressed, false if released
     * @return this
     * @throws IllegalArgumentException      if a size is lower than 1
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image lockingKey(String name, int x, int y, int width, int height, Consumer<Boolean> onChange) {
        throw new UnsupportedOperationException("The application does not support keys of a picture");
    }

    /**
     * Releases all keys which stay pressed. It does not call their callbacks.
     *
     * @return this
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image releaseKeys() {
        throw new UnsupportedOperationException("The application does not support keys of a picture");
    }

    /**
     * Shows which keys are pressed by something else than the mouse, e.g. by the keyboard of the user. All other keys look
     * released, unless the user presses them in the picture. It does not call their callbacks.
     *
     * @param names names of all pressed keys; empty if there is none
     * @return this
     * @throws IllegalArgumentException      if the picture does not have a key with such name
     * @throws UnsupportedOperationException if the application is older than this method
     */
    default Image pressedKeys(Set<String> names) {
        throw new UnsupportedOperationException("The application does not support pressed keys of a picture");
    }
}
