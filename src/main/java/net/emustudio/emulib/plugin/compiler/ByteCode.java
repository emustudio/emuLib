/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.jcip.annotations.Immutable;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Compiled program for a memory of bytes. It is the usual payload of a {@link CompiledProgram}.
 */
@Immutable
public final class ByteCode {
    private final List<Block> blocks;

    /**
     * Creates a program from blocks.
     *
     * @param blocks blocks. If they overlap, the later one is valid.
     */
    public ByteCode(List<Block> blocks) {
        this.blocks = List.copyOf(blocks);
    }

    /**
     * Creates a program from single bytes, for example from {@link net.emustudio.emulib.io.IntelHEX#getCode()}.
     *
     * @param bytes bytes by their addresses. Adjacent ones are joined into a block.
     * @throws IllegalArgumentException if an address is negative
     */
    public ByteCode(Map<Integer, Byte> bytes) {
        this(toBlocks(bytes));
    }

    /**
     * Returns the blocks in the order in which they should be loaded.
     *
     * @return blocks
     */
    public List<Block> getBlocks() {
        return blocks;
    }

    private static List<Block> toBlocks(Map<Integer, Byte> bytes) {
        List<Block> result = new ArrayList<>();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int start = 0;
        for (Map.Entry<Integer, Byte> entry : new TreeMap<>(bytes).entrySet()) {
            int address = entry.getKey();
            if (data.size() > 0 && address - start != data.size()) {
                result.add(new Block(start, data.toByteArray()));
                data.reset();
            }
            if (data.size() == 0) {
                start = address;
            }
            data.write(entry.getValue());
        }
        if (data.size() > 0) {
            result.add(new Block(start, data.toByteArray()));
        }
        return result;
    }

    /**
     * Bytes at adjacent addresses.
     */
    @Immutable
    public static final class Block {
        private final int address;
        private final byte[] data;

        /**
         * Creates a block.
         *
         * @param address address of the first byte
         * @param data    bytes
         * @throws IllegalArgumentException if the address is negative
         */
        public Block(int address, byte[] data) {
            if (address < 0) {
                throw new IllegalArgumentException("Address must not be negative: " + address);
            }
            this.address = address;
            this.data = Objects.requireNonNull(data).clone();
        }

        /**
         * Returns the address of the first byte.
         *
         * @return address
         */
        public int getAddress() {
            return address;
        }

        /**
         * Returns the bytes.
         *
         * @return copy of the bytes
         */
        public byte[] getData() {
            return data.clone();
        }
    }
}
