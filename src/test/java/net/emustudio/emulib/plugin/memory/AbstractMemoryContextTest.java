/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class AbstractMemoryContextTest {
    private final TestMemory memory = new TestMemory();
    private final List<String> events = new ArrayList<>();

    @Test
    public void testListenersLearnTheChangedRange() {
        memory.addMemoryListener((from, to) -> {
            throw new IllegalStateException("test: a failing listener");
        });
        memory.addMemoryListener((from, to) -> events.add(from + "-" + to));

        memory.write(3, (byte) 1);
        memory.write(4, new Byte[]{2, 3});

        assertEquals(List.of("3-3", "4-5"), events);
        assertArrayEquals(new Byte[]{1, 2, 3}, memory.read(3, 3));
    }

    @Test
    public void testRemovedListenerIsNotCalled() {
        MemoryListener listener = (from, to) -> events.add(from + "-" + to);
        memory.addMemoryListener(listener);
        memory.removeMemoryListener(listener);

        memory.write(3, (byte) 1);

        assertEquals(List.of(), events);
    }

    private static class TestMemory extends AbstractMemoryContext<Byte> {
        private final Byte[] cells = new Byte[16];

        @Override
        public Byte read(int address) {
            return cells[address];
        }

        @Override
        public Byte[] read(int address, int count) {
            return Arrays.copyOfRange(cells, address, address + count);
        }

        @Override
        public Byte peek(int address) {
            return cells[address];
        }

        @Override
        public void write(int address, Byte value) {
            cells[address] = value;
            notifyMemoryChanged(address, address);
        }

        @Override
        public void write(int address, Byte[] values) {
            System.arraycopy(values, 0, cells, address, values.length);
            notifyMemoryChanged(address, address + values.length - 1);
        }

        @Override
        public Class<Byte> getCellType() {
            return Byte.class;
        }
    }
}
