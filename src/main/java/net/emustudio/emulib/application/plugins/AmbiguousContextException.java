/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.plugins;

import net.emustudio.emulib.plugin.PluginInitializationException;

/**
 * Thrown if more connected contexts match the request. The user has to give different IDs to the connections.
 */
public class AmbiguousContextException extends PluginInitializationException {

    /**
     * Creates the exception.
     *
     * @param message text for the user
     */
    public AmbiguousContextException(String message) {
        super(message);
    }
}
