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
     * windows are still drawn while it waits.
     * <p>
     * In {@link net.emustudio.emulib.application.RunMode#isAutomation() automation}, with or without a graphical
     * interface, a dialog of a plugin is not opened, because there is no user who could close it. {@link Window#show()}
     * returns at once and a warning is logged. The plugin must continue as if the user cancelled the dialog. As the
     * dialog was not open, {@link Window#onClose(Runnable)} is not called, and widgets keep their values.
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
