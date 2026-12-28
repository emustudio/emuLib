/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A window. Windows do not block each other, except for {@link GUI#dialog(String) dialogs}.
 * <p>
 * When the window closes, its resources are disposed, but the description stays: widgets keep their values, they can be
 * changed, and {@link #show()} opens the window again with the current content. emuStudio closes the windows of a plugin
 * when the computer is closed.
 */
public interface Window extends Container<Window> {

    /**
     * Opens the window. If it is already open, it is brought to the front. A {@link GUI#dialog(String) dialog} waits here
     * until it is closed; in automation, a dialog of a plugin is not opened.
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
     * Allows or forbids the user to close the window. {@link #close()} works in both cases. The user can close a window at
     * first.
     *
     * @param closable true if the user can close it
     * @return this
     */
    Window closable(boolean closable);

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
