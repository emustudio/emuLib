/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.Consumer;

/**
 * A switch with two states. It looks like a check box, in a {@link Toolbar} like a button which stays pressed.
 */
public interface Toggle extends Widget<Toggle> {

    /**
     * Turns the switch on or off.
     *
     * @param on new state
     * @return this
     */
    Toggle on(boolean on);

    /**
     * Tells whether the switch is on.
     *
     * @return true if it is on
     */
    boolean isOn();

    /**
     * Sets an icon. It is ignored in a terminal.
     *
     * @param image PNG image, usually from {@link Class#getResource(String)}
     * @return this
     */
    Toggle icon(URL image);

    /**
     * Sets a key which changes the state when the window is focused. The key is shown to the user.
     *
     * @param key key
     * @return this
     */
    Toggle shortcut(Key key);

    /**
     * Sets a callback for a change made by the user.
     *
     * @param action called with the new state
     * @return this
     */
    Toggle onChange(Consumer<Boolean> action);
}
