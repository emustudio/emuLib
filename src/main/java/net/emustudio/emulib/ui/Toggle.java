/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.Consumer;

/**
 * A switch with two states. It looks like a check box. In a {@link Toolbar}, or if it was added by
 * {@link Container#toggleButton(String)}, it looks like a button which stays pressed.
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
     * Makes the switch look as if it was on, e.g. because the user holds the same key of the keyboard. It does not change
     * the state and does not call callbacks. A check box and a terminal ignore it.
     *
     * @param pressed true if it should look so; false if it should look by its state
     * @return this
     */
    Toggle pressed(boolean pressed);

    /**
     * Sets an icon. A check box ignores it. The icon is above the text, or instead of it in a toolbar. A terminal does not
     * show the icon, but the text of a {@link Container#toggleButton(String) toggle button} with an icon is below its box.
     *
     * @param image PNG image, usually from {@link Class#getResource(String)}
     * @return this
     */
    Toggle icon(URL image);

    /**
     * Sets an icon for each state, e.g. a lever which is down or up. Otherwise it is the same as {@link #icon(URL)}.
     *
     * @param off PNG image shown when the switch is off
     * @param on  PNG image shown when the switch is on
     * @return this
     */
    Toggle icon(URL off, URL on);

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
