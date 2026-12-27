/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.Immutable;

import java.nio.file.Path;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Result of a successful compilation.
 *
 * @param <P> type of the payload, which should be immutable; for example {@link ByteCode}
 */
@Immutable
public final class CompiledProgram<P> {
    private final P payload;
    private final Path outputFile;
    private final OptionalInt entryPoint;

    /**
     * Creates a compiled program.
     *
     * @param payload    program itself
     * @param outputFile file into which the compiler saved the program
     * @param entryPoint address of the first instruction, or empty if the compiler does not know it
     */
    public CompiledProgram(P payload, Path outputFile, OptionalInt entryPoint) {
        this.payload = Objects.requireNonNull(payload);
        this.outputFile = Objects.requireNonNull(outputFile);
        this.entryPoint = Objects.requireNonNull(entryPoint);
    }

    /**
     * Returns the program itself.
     *
     * @return payload
     */
    public P getPayload() {
        return payload;
    }

    /**
     * Returns the file into which the compiler saved the program.
     *
     * @return output file
     */
    public Path getOutputFile() {
        return outputFile;
    }

    /**
     * Returns the address of the first instruction. After the memory loaded the program, the next reset sets the CPU to it.
     *
     * @return address, or empty if the compiler does not know it
     */
    public OptionalInt getEntryPoint() {
        return entryPoint;
    }
}
