/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.PluginSettings;

import java.util.Objects;

/**
 * Base class of the main class of a plugin. It keeps the arguments of the constructor and reads the descriptor.
 */
public abstract class AbstractPlugin implements Plugin {
    /**
     * ID which emuStudio assigned to this plugin.
     */
    protected final long pluginId;

    /**
     * Services of emuStudio.
     */
    protected final ApplicationApi applicationApi;

    /**
     * Settings of this plugin.
     */
    protected final PluginSettings settings;

    /**
     * Creates the plugin.
     *
     * @param pluginId       ID of the plugin
     * @param applicationApi services of emuStudio
     * @param settings       settings of the plugin
     */
    protected AbstractPlugin(long pluginId, ApplicationApi applicationApi, PluginSettings settings) {
        this.pluginId = pluginId;
        this.applicationApi = Objects.requireNonNull(applicationApi);
        this.settings = Objects.requireNonNull(settings);
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException if the descriptor is missing or invalid
     * @see PluginDescriptor#forClass(Class)
     */
    @Override
    public PluginDescriptor getDescriptor() {
        return PluginDescriptor.forClass(getClass());
    }
}
