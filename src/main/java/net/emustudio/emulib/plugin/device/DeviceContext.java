/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.device;

import net.emustudio.emulib.plugin.Context;

import javax.annotation.concurrent.ThreadSafe;

/**
 * Addressed data exchange with a device. Each context defines its address space and the values it
 * transfers. Addresses can represent I/O ports, registers, or positions in a device.
 * A device may expose multiple contexts for separate address spaces.
 *
 * @param <R> type read from the device, or {@link Void} for a write-only device
 * @param <W> type written to the device, or {@link Void} for a read-only device
 */
@ThreadSafe
public interface DeviceContext<R, W> extends Context {

    /**
     * Returns the exact read value class after type erasure.
     *
     * @return the read value class, or {@code Void.class} for a write-only endpoint
     */
    Class<? super R> getReadType();

    /**
     * Returns the exact write value class after type erasure.
     *
     * @return the write value class, or {@code Void.class} for a read-only endpoint
     */
    Class<? super W> getWriteType();

    /**
     * Returns whether this device responds to a read at the full I/O port address.
     * The default accepts every address in the port slots where the device is attached.
     *
     * @param port full I/O port address
     * @return true if the device responds to the read
     */
    default boolean acceptsRead(int port) {
        return true;
    }

    /**
     * Returns whether this device responds to a write at the full I/O port address.
     * The default accepts every address in the port slots where the device is attached.
     *
     * @param port full I/O port address
     * @return true if the device responds to the write
     */
    default boolean acceptsWrite(int port) {
        return true;
    }

    /**
     * Reads one value at the given address. A read may change device state.
     *
     * @param address address in this context's address space
     * @return the result of the read
     * @throws UnsupportedOperationException if this context is write-only
     */
    R readData(int address);

    /**
     * Writes one value at the given address.
     *
     * @param address address in this context's address space
     * @param value the value to write
     * @throws UnsupportedOperationException if this context is read-only
     */
    void writeData(int address, W value);
}

