/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

/**
 * Main interface of every plugin. Only emuStudio calls it; other plugins use {@link Context contexts}.
 * <p>
 * The main class of a plugin implements {@link net.emustudio.emulib.plugin.compiler.Compiler},
 * {@link net.emustudio.emulib.plugin.cpu.CPU}, {@link net.emustudio.emulib.plugin.memory.Memory} or
 * {@link net.emustudio.emulib.plugin.device.Device}, is named in the {@link PluginDescriptor plugin descriptor}, and has
 * this public constructor:
 * <pre>{@code
 * public MyPlugin(long pluginId, ApplicationApi applicationApi, PluginSettings settings)
 * }</pre>
 * <p>
 * Lifecycle:
 * <ol>
 *     <li>emuStudio calls the constructors. A plugin registers its contexts here and only here. It must not get contexts
 *     of other plugins yet, because they might not exist.</li>
 *     <li>emuStudio calls {@link #initialize()} of the compiler, then of the memory, the CPU and the devices, in any
 *     order. Plugins get contexts and register debugging symbols here.</li>
 *     <li>The computer runs. {@link #reset()} can be called many times.</li>
 *     <li>emuStudio calls {@link #destroy()}.</li>
 * </ol>
 */
public interface Plugin {

    /**
     * Returns the descriptor of this plugin.
     *
     * @return descriptor, always the same
     */
    PluginDescriptor getDescriptor();

    /**
     * Tells whether the plugin can work without any interaction with the user, with or without a GUI. Its input and
     * output are then files or the {@link net.emustudio.emulib.application.Console console}.
     * <p>
     * emuStudio refuses automation if any plugin of the computer returns false.
     *
     * @return true if the plugin supports automation
     */
    boolean isAutomationSupported();

    /**
     * Prepares the plugin for work. It is called once.
     *
     * @throws PluginInitializationException if the plugin cannot work, for example because it is not connected to a
     *                                       plugin it needs. The message is shown to the user.
     */
    void initialize() throws PluginInitializationException;

    /**
     * Brings the plugin to the state the real device has after a reset. The CPU does not run at that time.
     */
    void reset();

    /**
     * Releases everything the plugin holds: threads, files, windows. It is called once, when the computer is closed, even if
     * {@link #initialize()} failed.
     */
    void destroy();
}
