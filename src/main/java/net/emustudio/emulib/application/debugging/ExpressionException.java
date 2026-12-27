/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

/**
 * An expression is not valid.
 */
public class ExpressionException extends Exception {
    private final int position;

    /**
     * Creates the exception.
     *
     * @param message  what is wrong
     * @param position index of the first wrong character in the expression, from 0
     */
    public ExpressionException(String message, int position) {
        super(message);
        this.position = position;
    }

    /**
     * Returns the place of the error.
     *
     * @return index of the first wrong character in the expression, from 0
     */
    public int getPosition() {
        return position;
    }
}
