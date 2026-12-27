/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class ByteCodeTest {

    @Test
    public void testAdjacentBytesAreJoined() {
        ByteCode code = new ByteCode(Map.of(0x101, (byte) 2, 0x100, (byte) 1, 0x103, (byte) 4, 0, (byte) 9));

        List<ByteCode.Block> blocks = code.getBlocks();
        assertEquals(3, blocks.size());
        assertBlock(0, new byte[]{9}, blocks.get(0));
        assertBlock(0x100, new byte[]{1, 2}, blocks.get(1));
        assertBlock(0x103, new byte[]{4}, blocks.get(2));
    }

    @Test
    public void testEmptyProgram() {
        assertEquals(List.of(), new ByteCode(Map.of()).getBlocks());
    }

    @Test
    public void testOverlappingBlocksKeepTheirOrder() {
        ByteCode.Block first = new ByteCode.Block(5, new byte[]{1, 2});
        ByteCode.Block second = new ByteCode.Block(4, new byte[]{3, 4});

        assertEquals(List.of(first, second), new ByteCode(List.of(first, second)).getBlocks());
    }

    @Test
    public void testBlockIsImmutable() {
        byte[] data = {1};
        ByteCode.Block block = new ByteCode.Block(0, data);

        data[0] = 2;
        block.getData()[0] = 3;

        assertBlock(0, new byte[]{1}, block);
    }

    @Test
    public void testNegativeAddress() {
        assertThrows(IllegalArgumentException.class, () -> new ByteCode.Block(-1, new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> new ByteCode(Map.of(-1, (byte) 1)));
    }

    private static void assertBlock(int address, byte[] data, ByteCode.Block block) {
        assertEquals(address, block.getAddress());
        assertArrayEquals(data, block.getData());
    }
}
