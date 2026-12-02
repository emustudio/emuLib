/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.memory.MemoryContext;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Optional expression functions for debuggers with a CPU-visible byte memory view. */
public final class ByteMemoryExpressions {
    private ByteMemoryExpressions() {
    }

    /** Returns plain-text help for the byte memory functions. */
    public static String help() {
        return String.join("\n",
                "mem[address]           Read one byte.",
                "mem16[address]         Read two bytes, little-endian.",
                "mem16be[address]       Read two bytes, big-endian.",
                "mem32[address]         Read four bytes, little-endian.",
                "mem32be[address]       Read four bytes, big-endian.");
    }

    /**
     * Resolves a byte memory function for {@link ExpressionParser}. The returned function uses
     * {@link MemoryContext#peek(int)} to inspect the requested bytes during evaluation.
     *
     * @param name case-insensitive function name
     * @param machine machine name for diagnostics
     * @param memory CPU-visible memory view
     * @param location machine-specific conversion of evaluated arguments to a byte address
     * @return the function, or {@code null} if the name is unrecognized
     * @throws IllegalArgumentException if the function is recognized and the memory is not byte-addressable
     */
    public static Function<List<Object>, Object> resolve(String name, String machine, MemoryContext<?> memory,
                                                        ToIntFunction<List<Object>> location) {
        String function = name.toLowerCase(Locale.ROOT);
        int width;
        switch (function) {
            case "mem":
                width = 1;
                break;
            case "mem16":
            case "mem16be":
                width = 2;
                break;
            case "mem32":
            case "mem32be":
                width = 4;
                break;
            default:
                return null;
        }
        if (memory.getCellTypeClass() != Byte.class) {
            throw new IllegalArgumentException("Byte memory unavailable for " + machine);
        }
        boolean bigEndian = function.endsWith("be");
        return args -> {
            int address = location.applyAsInt(args);
            if (memory.getCellTypeClass() != Byte.class || address < 0 || address > memory.getSize() - width) {
                throw new IllegalArgumentException("Memory address outside byte memory");
            }
            long value = 0;
            for (int index = 0; index < width; index++) {
                int shift = 8 * (bigEndian ? width - index - 1 : index);
                value |= ((Byte) memory.peek(address + index) & 0xFFL) << shift;
            }
            return value;
        };
    }
}
