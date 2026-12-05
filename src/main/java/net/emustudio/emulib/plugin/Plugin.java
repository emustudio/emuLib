/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.emustudio.emulib.application.ApplicationApi;

import javax.swing.*;
import java.util.concurrent.CompletableFuture;

/**
 * Plugin main interface. This interface is available only to emuStudio, not to other plugins. Plugins communicate
 * with each other using special entities called "contexts".
 * <p>
 * CONTRACT:
 * <p>
 * Each plugin must meet several requirements:
 * <p>
 * - this interface, or its derivative, must be implemented by one and only one class (so-called "root class")
 * - the plugin JAR declares the root class and plugin type in {@value PluginDescriptor#RESOURCE}
 * - the root class has to have single constructor with 3 parameters (see below).
 * <p>
 * The constructor signature has to look like this:
 * <p>
 * <code>
 * SamplePlugin(long pluginId, ApplicationApi emustudio, PluginSettings settings) {
 * ...
 * }
 * </code>
 * <p>
 * 1. <code>pluginId</code> is a unique plugin identification. Operations around plugin contexts require it as input argument.
 * <p>
 * 2. <code>emustudio</code> is the API provided by emuStudio application, to be used by plugins.
 * <p>
 * 3. <code>settings</code> plugin's settings. A plugin can use it for reading/writing its custom settings. Updated settings
 * are saved immediately in the configuration file, in the same thread.
 * <p>
 * NOTE: Plugins should register the contexts they provide into the {@link net.emustudio.emulib.application.ContextPool},
 * which can be obtained from {@link ApplicationApi} API.
 * <p>
 * Plugins must not try to obtain contexts from the context pool from plugin constructor. The reason is that the order
 * of plugin context registration is fixed, and in the plugin construction time some contexts don't need to be available
 * yet. Plugin contexts can be safely obtained within {@link Plugin#initialize()} method.
 */
@SuppressWarnings("unused")
public interface Plugin {

    /**
     * Initialize plugin.
     * <p>
     * Called once, after all plugins were created. Here the plugin can request already registered contexts from the
     * {@link ApplicationApi#getContextPool()}.
     *
     * @throws PluginInitializationException thrown when initialization process was not successful
     */
    default void initialize() throws PluginInitializationException {
    }

    /**
     * Reset plugin to its "initial state", as it was after calling {@link Plugin#initialize()}.
     */
    default void reset() {
    }

    /**
     * Starts configured work after reset during automatic emulation, independently of the GUI.
     * Complete the returned future when the plugin is ready for the first guest instruction.
     */
    default CompletableFuture<Void> startAutomation() {
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Requests cooperative stop, including when startup failed or was skipped. Return promptly
     * and complete the future when the plugin's automation workers have stopped accessing the machine.
     */
    default CompletableFuture<Void> stopAutomation() {
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Destroys all plugin resources (unregister contexts, stop threads, dispose windows).
     * <p>
     * Called when the user closes the emulator.
     */
    default void destroy() {
    }

    /**
     * Show GUI of plugin settings. Called only if {@link #isShowSettingsSupported()} returns true.
     *
     * @param parent emuStudio main window
     */
    default void showSettings(JFrame parent) {
    }

    /**
     * Check if {@link #showSettings(JFrame)} is supported by this plugin.
     *
     * @return true if the plugin has a GUI for settings; false otherwise
     */
    default boolean isShowSettingsSupported() {
        return false;
    }

    /**
     * Get the runtime title of this plugin. Defaults to the title in the plugin descriptor.
     *
     * @return run-time title of the plugin
     */
    default String getTitle() {
        return PluginDescriptor.forClass(getClass()).map(PluginDescriptor::title).orElseGet(getClass()::getSimpleName);
    }

    /**
     * Get the short description from the plugin descriptor.
     *
     * @return plugin description
     */
    default String getDescription() {
        return PluginDescriptor.forClass(getClass()).map(PluginDescriptor::description).orElse("");
    }

    /**
     * Get the plugin's user documentation URL from the plugin descriptor.
     *
     * @return documentation URL, or an empty string if none is available
     */
    default String getDocumentationUrl() {
        return PluginDescriptor.forClass(getClass()).map(PluginDescriptor::documentationUrl).orElse("");
    }

    /**
     * Get the version from the plugin descriptor. Missing version metadata returns {@code "(unknown)"}.
     *
     * @return version string
     */
    default String getVersion() {
        return PluginDescriptor.forClass(getClass()).map(PluginDescriptor::version).orElse("(unknown)");
    }

    /**
     * Get the copyright text from the plugin descriptor. Missing copyright metadata returns {@code "(unknown)"}.
     *
     * @return copyright string
     */
    default String getCopyright() {
        return PluginDescriptor.forClass(getClass()).map(PluginDescriptor::copyright).orElse("(unknown)");
    }

    /**
     * Determines if this plugin supports emulation automation.
     *
     * @return true if the plugin supports emulation automation; false otherwise
     */
    default boolean isAutomationSupported() {
        return false;
    }
}
