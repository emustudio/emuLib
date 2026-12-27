/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

/**
 * How emuStudio runs. It does not change until emuStudio exits.
 */
public enum RunMode {
    /**
     * Graphical user interface.
     */
    GUI(true, false),
    /**
     * User interface in a terminal.
     */
    CLI(false, false),
    /**
     * Automation with visible windows. The user is not asked anything.
     */
    GUI_AUTO(true, true),
    /**
     * Automation in a terminal, without any interaction with the user.
     */
    CLI_AUTO(false, true);

    private final boolean gui;
    private final boolean automation;

    RunMode(boolean gui, boolean automation) {
        this.gui = gui;
        this.automation = automation;
    }

    /**
     * Tells whether windows are graphical.
     *
     * @return true for {@link #GUI} and {@link #GUI_AUTO}
     */
    public boolean isGui() {
        return gui;
    }

    /**
     * Tells whether plugins must work without the user.
     *
     * @return true for {@link #GUI_AUTO} and {@link #CLI_AUTO}
     */
    public boolean isAutomation() {
        return automation;
    }
}
