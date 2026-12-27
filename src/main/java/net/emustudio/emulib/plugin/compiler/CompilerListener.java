/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

/**
 * Listener of a compilation. The compiler calls it on the thread which called {@link Compiler#compile}.
 */
public interface CompilerListener {

    /**
     * The compilation started.
     */
    default void onStart() {
    }

    /**
     * The compiler has a message for the user.
     *
     * @param message message
     */
    default void onMessage(CompilerMessage message) {
    }

    /**
     * The compilation finished. The compiled program and the annotations are already available.
     *
     * @param successful false if the source code could not be compiled
     */
    default void onFinish(boolean successful) {
    }
}
