/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

import net.emustudio.emulib.plugin.Context;

/**
 * Access to the memory for the CPU, devices and program loaders. Addresses are those which the CPU sees.
 * <p>
 * A memory with other functions, such as banks, extends this interface.
 * <p>
 * Methods which get an address out of the memory throw {@link IndexOutOfBoundsException}. When an instruction does it, the
 * CPU stops with {@link net.emustudio.emulib.plugin.cpu.CPU.RunState#STATE_STOPPED_ADDR_FALLOUT}.
 *
 * @param <C> type of a cell, for example {@link Byte}
 * @see AbstractMemoryContext
 */
public interface MemoryContext<C> extends Context {

    /**
     * Reads a cell. The read can have side effects, if the real memory has them.
     *
     * @param address address
     * @return value of the cell
     * @throws IndexOutOfBoundsException if the address is out of the memory
     */
    C read(int address);

    /**
     * Reads adjacent cells.
     *
     * @param address address of the first cell
     * @param count   number of cells
     * @return new array with exactly {@code count} values
     * @throws IndexOutOfBoundsException if any of the addresses is out of the memory
     */
    C[] read(int address, int count);

    /**
     * Writes a cell. Nothing happens if the cell is read-only.
     *
     * @param address address
     * @param value   value
     * @throws IndexOutOfBoundsException if the address is out of the memory
     */
    void write(int address, C value);

    /**
     * Writes adjacent cells. Cells which are read-only do not change.
     *
     * @param address address of the first cell
     * @param values  values
     * @throws IndexOutOfBoundsException if any of the addresses is out of the memory. No cell is written then.
     */
    void write(int address, C[] values);

    /**
     * Reads a cell without any side effect. The debugger and windows use it, because looking at the memory must not change
     * the machine.
     *
     * @param address address
     * @return value of the cell
     * @throws IndexOutOfBoundsException if the address is out of the memory
     */
    C peek(int address);

    /**
     * Returns the type of a cell. It is the {@code cellType} in the plugin descriptor.
     *
     * @return class of the values
     */
    Class<C> getCellType();

    /**
     * Adds a listener of changes.
     *
     * @param listener listener
     */
    void addMemoryListener(MemoryListener listener);

    /**
     * Removes a listener of changes.
     *
     * @param listener listener; nothing happens if it is not added
     */
    void removeMemoryListener(MemoryListener listener);
}
