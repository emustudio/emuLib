/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * Standard input and output of emuStudio, shared by all plugins in automation.
 */
public interface Console {

    /**
     * Returns the standard input.
     * <p>
     * Every plugin gets its own copy of the whole input: its stream begins with the first byte, no matter when the plugin
     * starts reading and what the other plugins have read. All calls by one plugin return the same stream.
     * <p>
     * A plugin must not wait for data on the emulation thread, because the CPU could not be paused or stopped. It reads the
     * stream in its own thread.
     *
     * @return input stream; reading blocks until data are available, and closing it does not close the standard input
     */
    InputStream in();

    /**
     * Returns the standard output. All plugins write to the same one.
     *
     * @return output stream; every {@code write} call is atomic, and closing it does not close the standard output
     */
    OutputStream out();
}
