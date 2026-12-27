/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.device;

import net.emustudio.emulib.plugin.Context;

/**
 * Data lines of a device.
 * <p>
 * A device is attached like the real one: in {@link net.emustudio.emulib.plugin.Plugin#initialize()} it gets the context of a
 * bus or of a CPU, and gives it its own context together with ports it wants to use. The context of the bus or of the CPU has
 * a method for it, for example {@code attachDevice(int port, DeviceContext<Byte> context)}. The CPU then calls
 * {@link #read(int)} and {@link #write(int, Object)} on the emulation thread.
 *
 * @param <T> type of data, for example {@link Byte}
 */
public interface DeviceContext<T> extends Context {

    /**
     * Returns the type of data. It is the {@code cellType} in the plugin descriptor.
     *
     * @return class of the values which are read and written
     */
    Class<T> getDataType();

    /**
     * Tells whether the device can be read at all. The other side asks only once, when the device is attached.
     *
     * @return true if {@link #read(int)} is supported; always the same
     */
    boolean canRead();

    /**
     * Tells whether the device can be written at all. The other side asks only once, when the device is attached.
     *
     * @return true if {@link #write(int, Object)} is supported; always the same
     */
    boolean canWrite();

    /**
     * Reads a value from the device.
     *
     * @param address address or port. A device with only one ignores it.
     * @return value
     * @throws UnsupportedOperationException if {@link #canRead()} is false
     * @throws IllegalArgumentException      if the device cannot be read at this address
     */
    T read(int address);

    /**
     * Writes a value to the device. Nothing happens if the device cannot be written at this address.
     *
     * @param address address or port. A device with only one ignores it.
     * @param value   value
     * @throws UnsupportedOperationException if {@link #canWrite()} is false
     */
    void write(int address, T value);
}
