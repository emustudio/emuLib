/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

/**
 * Listener of changes in the memory.
 */
@FunctionalInterface
public interface MemoryListener {

    /**
     * Cells changed because somebody wrote into them, or because another bank became visible at their addresses.
     * <p>
     * It is called on the thread which changed the memory, which is usually the emulation thread, after every single write. It
     * must be fast.
     *
     * @param from address of the first changed cell
     * @param to   address of the last changed cell, which is {@code from} if only one changed
     */
    void memoryChanged(int from, int to);
}
