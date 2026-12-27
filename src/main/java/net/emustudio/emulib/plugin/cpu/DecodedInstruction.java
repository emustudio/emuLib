/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.jcip.annotations.Immutable;

import java.util.Objects;

/**
 * Instruction prepared for users.
 */
@Immutable
public final class DecodedInstruction {
    private final int address;
    private final int length;
    private final String text;
    private final byte[] opcode;

    /**
     * Creates a decoded instruction.
     *
     * @param address address of the first cell
     * @param length  number of memory cells
     * @param text    instruction in the assembly language, such as {@code mvi a, 0x1F}
     * @param opcode  all bytes of the instruction, including operands
     * @throws IllegalArgumentException if the length is not positive
     */
    public DecodedInstruction(int address, int length, String text, byte[] opcode) {
        if (length < 1) {
            throw new IllegalArgumentException("Length of an instruction must be positive, but is " + length);
        }
        this.address = address;
        this.length = length;
        this.text = Objects.requireNonNull(text);
        this.opcode = opcode.clone();
    }

    /**
     * Returns the address of the instruction.
     *
     * @return address of the first cell
     */
    public int getAddress() {
        return address;
    }

    /**
     * Returns the length of the instruction in memory cells. A cell can be larger than a byte.
     *
     * @return number of cells, always positive
     */
    public int getLength() {
        return length;
    }

    /**
     * Returns the instruction in the assembly language.
     *
     * @return text
     */
    public String getText() {
        return text;
    }

    /**
     * Returns all bytes of the instruction, including operands.
     *
     * @return copy of the bytes, in the order in which they are in the memory
     */
    public byte[] getOpcode() {
        return opcode.clone();
    }

    @Override
    public String toString() {
        return text;
    }
}
