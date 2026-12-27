/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.application.debugging.Debugging;
import net.emustudio.emulib.application.plugins.ContextPool;
import net.emustudio.emulib.ui.Dialogs;
import net.emustudio.emulib.ui.GUI;

/**
 * Services which emuStudio offers to a plugin.
 * <p>
 * Every plugin gets its own instance in the constructor. A plugin must not give it to other plugins, because emuStudio
 * uses it to recognize the caller: for example, the {@link #getContextPool() context pool} returns contexts of the
 * plugins which are connected to the caller.
 * <p>
 * Any thread can call all methods at any time.
 */
public interface ApplicationApi {

    /**
     * Returns the way emuStudio runs.
     *
     * @return run mode, always the same
     */
    RunMode getRunMode();

    /**
     * Returns contexts of the connected plugins.
     *
     * @return context pool
     */
    ContextPool getContextPool();

    /**
     * Returns the control of the whole computer.
     *
     * @return machine control
     */
    MachineControl getMachineControl();

    /**
     * Returns notes attached to memory addresses.
     *
     * @return annotations. The calling plugin owns those which it adds.
     */
    Annotations getAnnotations();

    /**
     * Returns the console, which plugins use for input and output in automation.
     *
     * @return console
     * @throws IllegalStateException if emuStudio is not in automation, see {@link RunMode#isAutomation()}
     */
    Console getConsole();

    /**
     * Returns named values and expressions for the debugger and the status panel of the CPU.
     *
     * @return debugging
     */
    Debugging getDebugging();

    /**
     * Returns the factory of plugin windows.
     *
     * @return user interface; it works in every run mode
     */
    GUI getGUI();

    /**
     * Returns messages and questions for the user.
     *
     * @return dialogs; in automation they do not wait for the user
     */
    Dialogs getDialogs();
}
