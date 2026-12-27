/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A window of a plugin. Windows of a plugin do not block each other or emuStudio.
 * <p>
 * When the window closes, its resources are disposed, but the description stays: widgets keep their values, they can be
 * changed, and {@link #show()} opens the window again with the current content. emuStudio closes the windows of a plugin
 * when the computer is closed.
 */
public interface Window extends Container<Window> {

    /**
     * Opens the window. If it is already open, it is brought to the front.
     */
    void show();

    /**
     * Closes the window. If it is already closed, nothing happens.
     */
    void close();

    /**
     * Tells whether the window is open.
     *
     * @return true if it is open
     */
    boolean isOpen();

    /**
     * Changes the title.
     *
     * @param title new title
     * @return this
     */
    Window title(String title);

    /**
     * Sets a clean-up, e.g. stopping of an update. It is called after every closing, no matter whether the user or the
     * plugin closed the window.
     *
     * @param action called after closing
     * @return this
     */
    Window onClose(Runnable action);

    /**
     * Sets a listener of keys, which are pressed when this window is focused. If a widget inside it uses the key, e.g. a
     * text field, the listener does not get it.
     *
     * @param listener listener
     * @return this
     */
    Window onKey(KeyListener listener);
}
