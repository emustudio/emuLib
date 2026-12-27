/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Makes windows of a plugin. It works in every {@link net.emustudio.emulib.application.RunMode run mode}.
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
}
