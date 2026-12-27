/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

/**
 * Thrown if there is no valid instruction at an address.
 */
public class InvalidInstructionException extends Exception {

    /**
     * Creates the exception.
     *
     * @param message text for the user
     */
    public InvalidInstructionException(String message) {
        super(message);
    }
}
