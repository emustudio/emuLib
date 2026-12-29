/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Listener of keys pressed and released by the user.
 */
@FunctionalInterface
public interface KeyListener {

    /**
     * Called on the UI thread when a key is pressed or released.
     *
     * @param event what happened
     * @return true if the listener used the key. Otherwise the key keeps its usual meaning, e.g. Escape closes the window
     * or the key is a shortcut of a button.
     */
    boolean keyChanged(KeyEvent event);
}
