/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.function.Consumer;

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
     * Lets the window dock to other windows of the same group. If another window of the group is open, {@link #show()}
     * puts this one next to it and they move together. The user can undock a window and dock it back.
     * <p>
     * The windows can belong to more plugins of the computer. Each of them is still opened and closed on its own. It is
     * used the next time the window opens. Dialogs do not dock, and a terminal shows the windows as usual.
     *
     * @param group name of the group; the same for all windows which dock together
     * @return this
     */
    Window dock(String group);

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

    /**
     * Sets a callback for the keyboard focus. When the window loses the focus or closes, releases of the keys held at that
     * moment will not come, so a plugin which remembers held keys, e.g. of a keyboard matrix, should release them all.
     *
     * @param action called with true if the window got the focus, false if it lost it or closed
     * @return this
     */
    Window onFocus(Consumer<Boolean> action);
}
