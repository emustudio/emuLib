/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.device;

import net.emustudio.emulib.plugin.Plugin;

/**
 * Main interface of a device plugin. It is used by emuStudio only; other plugins see the {@link DeviceContext}.
 */
public interface Device extends Plugin {

    /**
     * Tells whether the device has a window.
     *
     * @return true if {@link #showGUI()} can be called; always the same
     */
    boolean isGuiSupported();

    /**
     * Shows the window of the device, made with {@link net.emustudio.emulib.ui.GUI}. If it is already open, it is brought to
     * the front. emuStudio calls it when the user asks for it, or at the start of automation with a GUI.
     */
    void showGUI();
}
