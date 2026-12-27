/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.debugging;

/**
 * Compiled expression, see {@link Debugging#compile(String)}.
 */
@FunctionalInterface
public interface Expression {

    /**
     * Computes the current value. Any thread can call it, also while the CPU is running; the value can be out of date in
     * that case. The state of the computer is not changed.
     *
     * @return value as a text. If it cannot be computed, for example because of division by zero, it is a short text about
     * the error; no exception is thrown.
     */
    String evaluate();
}
