/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.Consumer;

/**
 * A button. It always has a text, so that it works in a terminal and for screen readers too.
 */
public interface Button extends Widget<Button> {

    /**
     * Changes the text.
     *
     * @param text new text; must not be empty
     * @return this
     * @throws IllegalArgumentException if the text is empty
     */
    Button text(String text);

    /**
     * Sets an icon. It is ignored in a terminal.
     *
     * @param image PNG image, usually from {@link Class#getResource(String)}
     * @return this
     */
    Button icon(URL image);

    /**
     * Sets a key which presses the button when the window is focused. The key is shown to the user.
     *
     * @param key key
     * @return this
     */
    Button shortcut(Key key);

    /**
     * Makes this the main button of the window: Enter presses it, unless the focused widget uses Enter itself. A window
     * should have at most one.
     *
     * @return this
     */
    Button primary();

    /**
     * Makes the button look pressed, e.g. because the user pressed the same key of the keyboard. It does not call
     * callbacks. A terminal ignores it.
     *
     * @param pressed true if it should look pressed; false if it should look so only when the user presses it
     * @return this
     */
    Button pressed(boolean pressed);

    /**
     * Sets a callback for the time when the user holds the button. Use it for buttons which work as long as they are held,
     * e.g. keys of a keyboard. A terminal releases the button at once.
     *
     * @param action called with true if the button was pressed, false if released
     * @return this
     */
    Button onPress(Consumer<Boolean> action);
}
