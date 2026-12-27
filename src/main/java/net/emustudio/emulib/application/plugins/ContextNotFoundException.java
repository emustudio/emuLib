/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.plugins;

import net.emustudio.emulib.plugin.PluginInitializationException;

/**
 * Thrown if no connected plugin has the requested context.
 */
public class ContextNotFoundException extends PluginInitializationException {

    /**
     * Creates the exception.
     *
     * @param message text for the user
     */
    public ContextNotFoundException(String message) {
        super(message);
    }
}
