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
     * Tells whether the device has a value to read. The other side should ask before {@link #read(int)} if a missing value
     * matters, for example if the program waits for a key. The method returns at once and does not take the value.
     * <p>
     * Devices whose value is always valid do not have to override it.
     *
     * @param address address or port. A device with only one ignores it.
     * @return state of the input; {@link ReadState#READY} if the device does not override this method
     * @throws UnsupportedOperationException if {@link #canRead()} is false
     * @throws IllegalArgumentException      if the device cannot be read at this address
     */
    default ReadState getReadState(int address) {
        if (!canRead()) {
            throw new UnsupportedOperationException("The device cannot be read");
        }
        return ReadState.READY;
    }

    /**
     * Reads a value from the device. It must not wait for the value, because the CPU could not be paused or stopped. If no
     * value is ready, see {@link #getReadState(int)}, the device returns what the real one would, for example 0 or the last
     * value.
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

    /**
     * State of the input of a device.
     */
    enum ReadState {
        /**
         * A value can be read.
         */
        READY,
        /**
         * There is no value yet, but it can come later.
         */
        WAITING,
        /**
         * There is no value and none will come, for example at the end of an input file.
         */
        ENDED
    }
}
