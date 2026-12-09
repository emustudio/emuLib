/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

import net.emustudio.emulib.plugin.Context;
import net.emustudio.emulib.plugin.compiler.CompiledProgram;

/** Optional capability for memory plugins that can load a compiled program. */
public interface ProgramLoaderContext extends Context {
    boolean supports(CompiledProgram.Payload payload);

    /** Whether this loader can place a program through the given memory address view. */
    default boolean supportsAddressView(MemoryContext<?> addressView) {
        return addressView == this;
    }

    /**
     * Places data according to this plugin's memory policy. The address view is the compiler's
     * configured memory connection, which can translate addresses before writing to this plugin.
     * With no view, the plugin uses its own memory context.
     */
    void load(CompiledProgram.Payload payload, MemoryContext<?> addressView);
}
