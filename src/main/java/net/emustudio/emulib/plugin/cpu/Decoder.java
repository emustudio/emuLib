/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

/**
 * Decoder of instructions. The debugger uses it to show the program.
 */
public interface Decoder {

    /**
     * Decodes an instruction. It must not have side effects, so it reads the memory with
     * {@link net.emustudio.emulib.plugin.memory.MemoryContext#peek(int)}. Any thread can call it.
     *
     * @param address address of the first cell of the instruction
     * @return decoded instruction
     * @throws InvalidInstructionException if there is no valid instruction
     * @throws IndexOutOfBoundsException   if the memory ends before the end of the instruction
     */
    DecodedInstruction decode(int address) throws InvalidInstructionException;
}
