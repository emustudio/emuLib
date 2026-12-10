/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.plugin.compiler.CompiledProgram;

/**
 * Memory plugin root interface.
 * <p>
 * Memory can define a "memory context", which can enable additional non-standard functionality, which can be used
 * by other plugins.
 *
 * @see MemoryContext
 */
@SuppressWarnings("unused")
public interface Memory extends Plugin {

    /** Whether this plugin can place the compiled payload through the configured memory destination. */
    default boolean canLoadProgram(CompiledProgram.Payload payload, MemoryContext<?> destination) {
        return false;
    }

    /** Loads the compiled payload through the memory destination selected by the virtual computer. */
    default void loadProgram(CompiledProgram.Payload payload, MemoryContext<?> destination) {
        throw new UnsupportedOperationException("Memory does not support loading this compiled program");
    }

    @Override
    default boolean isAutomationSupported() {
        return true;
    }
}

