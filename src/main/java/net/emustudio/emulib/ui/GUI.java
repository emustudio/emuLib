/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Makes the user interface of a plugin, and of emuStudio itself. All widgets are created from here: windows, dialogs and
 * panels are containers, and a {@link Container} makes all other widgets. It works in every
 * {@link net.emustudio.emulib.application.RunMode run mode}.
 * <p>
 * In automation with a graphical interface, emuStudio calls {@code showGUI()} of every memory and device which supports
 * it. In automation without it, {@code showGUI()} is not called.
 */
public interface GUI {

    /**
     * Makes a new window. It is empty and hidden until {@link Window#show()} is called.
     *
     * @param title window title
     * @return new window
     */
    Window window(String title);

    /**
     * Makes a new dialog, which is a window for a question or a setting. It is empty and hidden until
     * {@link Window#show()} is called.
     * <p>
     * While the dialog is open, the user cannot use other windows. {@link Window#show()} returns after the dialog is
     * closed, in any thread; so the caller must not hold a lock which the UI thread might need. If the UI thread calls it,
     * windows are still drawn while it waits. Where no window can be shown, it returns at once, like if the user closed the
     * dialog.
     * <p>
     * For messages and simple questions use {@link Dialogs}.
     *
     * @param title dialog title
     * @return new dialog
     */
    Window dialog(String title);

    /**
     * Makes a new panel which is not in any window. Widgets are below each other. It is for parts of the main window; only
     * emuStudio can show it.
     *
     * @return new panel, empty at first
     */
    Panel panel();
}
