/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.payload;

import javax.annotation.concurrent.Immutable;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Addressed data for byte-wide memory. */
@Immutable
public final class ByteCode {
    private final List<ByteBlock> blocks;
    private final boolean replacesMemory;

    public ByteCode(List<ByteBlock> blocks) {
        this(blocks, false);
    }

    private ByteCode(List<ByteBlock> blocks, boolean replacesMemory) {
        this.blocks = List.copyOf(blocks);
        this.replacesMemory = replacesMemory;
    }

    public ByteCode(int address, byte[] data) {
        this(List.of(new ByteBlock(address, data)));
    }

    public ByteCode(Map<Integer, Byte> bytes) {
        this(toBlocks(bytes));
    }

    /** Creates an image that replaces the writable content of the target memory. */
    public static ByteCode replacing(Map<Integer, Byte> bytes) {
        return new ByteCode(toBlocks(bytes), true);
    }

    private static List<ByteBlock> toBlocks(Map<Integer, Byte> bytes) {
        List<ByteBlock> result = new ArrayList<>();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int start = 0;
        for (Map.Entry<Integer, Byte> entry : new TreeMap<>(bytes).entrySet()) {
            int address = entry.getKey();
            if (data.size() > 0 && address != (long) start + data.size()) {
                result.add(new ByteBlock(start, data.toByteArray()));
                data.reset();
            }
            if (data.size() == 0) start = address;
            data.write(entry.getValue());
        }
        if (data.size() != 0) result.add(new ByteBlock(start, data.toByteArray()));
        return result;
    }

    public boolean replacesMemory() {
        return replacesMemory;
    }

    public List<ByteBlock> getBlocks() {
        return blocks;
    }
}
