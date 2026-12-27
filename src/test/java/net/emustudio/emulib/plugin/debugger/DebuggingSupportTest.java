/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.debugger;

import net.emustudio.emulib.plugin.cpu.DecodedInstruction;
import net.emustudio.emulib.plugin.cpu.InvalidInstructionException;
import net.emustudio.emulib.plugin.memory.AbstractMemoryContext;
import net.emustudio.emulib.plugin.memory.MemoryContext;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static net.emustudio.emulib.plugin.debugger.Debugging.Capture.ACCESSES;
import static net.emustudio.emulib.plugin.debugger.Debugging.Capture.FULL;
import static net.emustudio.emulib.plugin.debugger.Debugging.Capture.INSTRUCTION;
import static org.junit.Assert.*;

public class DebuggingSupportTest {
    private final Cells cells = new Cells(16);
    private final long[] a = {0};
    private final Steps observer = new Steps();

    @Test
    public void stepsReportTheDecodedInstructionFieldsAndAccesses() throws Exception {
        DebuggingSupport support = support();
        MemoryContext<Byte> memory = support.instrument(cells);
        try (AutoCloseable ignored = support.observe(observer, FULL)) {
            assertTrue(support.begin(5));
            a[0] = 3;
            memory.write(2, (byte) 7);
            assertEquals(Byte.valueOf((byte) 7), memory.read(2));
            assertTrue(support.accessed(2, true));
            assertTrue(support.accessed(2, false));
            assertFalse(support.end(true, 6));
        }

        Debugging.Step step = observer.steps.get(0);
        assertEquals(5, step.instruction().orElseThrow().address());
        assertEquals(OptionalInt.of(6), step.nextAddress());
        StepView view = step.capture().orElseThrow();
        assertEquals("NOP", view.summary);
        assertEquals(OptionalInt.of(5), view.programLocation);
        assertEquals("3", view.rows.get(1).after);
        assertEquals("Write @0002", view.rows.get(2).label);
        assertEquals("Read @0002", view.rows.get(3).label);
    }

    @Test
    public void nestedBeginsReportOneStepAtTheOutermostEnd() throws Exception {
        DebuggingSupport support = support();
        assertFalse(support.end(true, 1));
        try (AutoCloseable ignored = support.observe(observer, INSTRUCTION)) {
            assertTrue(support.begin(1));
            assertTrue(support.begin(2));
            assertFalse(support.end(true, 3));
            assertTrue(observer.steps.isEmpty());
            observer.stop = true;
            assertTrue(support.end(true, 4));
        }
        assertEquals(1, observer.steps.get(0).instruction().orElseThrow().address());
        assertEquals(OptionalInt.of(4), observer.steps.get(0).nextAddress());
    }

    @Test
    public void accessesAreRecordedOnlyWhenTheObserverNeedsThem() throws Exception {
        DebuggingSupport support = support();
        List<Boolean> activity = new ArrayList<>();
        support.onActivityChanged(activity::add);
        MemoryContext<Byte> memory = support.instrument(cells);
        try (AutoCloseable ignored = support.observe(observer, INSTRUCTION)) {
            assertTrue(support.isActive());
            assertFalse(support.requiresAccesses());
            support.begin(0);
            memory.write(1, (byte) 1);
            assertFalse(support.accessed(1, true));
            support.end(true, 1);
        }
        try (AutoCloseable ignored = support.observe(observer, ACCESSES)) {
            assertTrue(support.requiresAccesses());
            assertFalse(support.isCapturing());
            support.begin(0);
            memory.peek(1);
            memory.write(1, (byte) 1);
            assertFalse(support.accessed(1, false));
            assertTrue(support.accessed(1, true));
            support.end(true, 1);
        }
        assertFalse(support.isActive());
        assertEquals(List.of(false, false, true, false), activity);
    }

    @Test
    public void interruptsAndAcknowledgedInstructionsDescribeTheirSteps() throws Exception {
        DebuggingSupport support = new DebuggingSupport("test", StepView.AccessFormat.BYTE, at -> {
            if (at == 0x40) throw new InvalidInstructionException();
            return DecodedInstruction.of(at, 1, "NOP", "00");
        });
        support.decodeAt(0x38, "ignored; ");
        try (AutoCloseable ignored = support.observe(observer, FULL)) {
            support.begin(5);
            support.describeInterrupt("NMI", "");
            support.end(true, 0x66);
            support.begin(5);
            support.decodeAt(0x38, "INT; ");
            support.end(true, 0x39);
            support.begin(5);
            support.decodeAt(0x40, "INT; ");
            support.end(false, 0x40);
        }

        assertTrue(observer.steps.get(0).instruction().isEmpty());
        assertEquals("NMI", observer.steps.get(0).capture().orElseThrow().summary);
        assertEquals(OptionalInt.empty(), observer.steps.get(0).capture().orElseThrow().programLocation);
        assertEquals(0x38, observer.steps.get(1).instruction().orElseThrow().address());
        assertEquals("INT; NOP", observer.steps.get(1).capture().orElseThrow().summary);
        assertTrue(observer.steps.get(2).instruction().isEmpty());
        assertEquals("INT; <invalid instruction>", observer.steps.get(2).capture().orElseThrow().summary);
        assertEquals("<unavailable>", observer.steps.get(2).capture().orElseThrow().rows.get(0).after);
    }

    @Test
    public void describedInstructionsMoveToTheStepAddress() throws Exception {
        DebuggingSupport support = new DebuggingSupport("test", StepView.AccessFormat.WIDE_BYTE, null);
        try (AutoCloseable ignored = support.observe(observer, FULL)) {
            support.begin(9);
            support.describe(DecodedInstruction.of(0, 2, "MOV AX,AX", "89 C0"));
            support.end(true, 11);
            support.begin(11);
            support.describe(null);
            support.end(false, 11);
        }

        DecodedInstruction instruction = observer.steps.get(0).instruction().orElseThrow();
        assertEquals(9, instruction.address());
        assertEquals(2, instruction.length());
        assertEquals("MOV AX,AX", observer.steps.get(0).capture().orElseThrow().summary);
        assertTrue(observer.steps.get(1).instruction().isEmpty());
        assertEquals("<invalid instruction>", observer.steps.get(1).capture().orElseThrow().summary);
    }

    @Test
    public void batchedBlocksEndTheStep() throws Exception {
        DebuggingSupport support = support();
        observer.batch = true;
        Debugging.Block block = new Debugging.Block(List.of(DecodedInstruction.of(1, 1, "NOP", "00")),
                List.of(new Debugging.Block.Transition(1, 2)), 1, 2);
        try (AutoCloseable ignored = support.observe(observer, INSTRUCTION)) {
            support.begin(1);
            support.begin(1);
            assertTrue(support.canBatchInstructions());
            support.endBlock(block);
            assertFalse(support.end(true, 2));
        }
        assertEquals(List.of(block), observer.blocks);
        assertTrue(observer.steps.isEmpty());
    }

    @Test
    public void expressionsResolveFieldsFunctionsAndMemory() throws Exception {
        DebuggingSupport support = support();
        cells.cells[1] = 0x12;
        cells.cells[2] = 0x34;
        support.addMemoryFunctions(cells);
        support.addFunction("Twice", "twice[x]               Doubles x.", args -> 2 * ((Number) args.get(0)).longValue());
        a[0] = 3;

        assertTrue(support.compile("a == 3 && reg('A') == 3 && TWICE[a] == 6").test());
        assertTrue(support.compile("mem[1] == 0x12 && mem16be[1] == 0x1234").test());
        assertEquals(0, cells.reads);
        assertEquals("Unknown test value: B",
                assertThrows(IllegalArgumentException.class, () -> support.compile("B")).getMessage());
        assertEquals("Unknown test function: nope",
                assertThrows(IllegalArgumentException.class, () -> support.compile("nope[1]")).getMessage());

        Debugging.Expression written = support.compile("write[2]");
        try (AutoCloseable ignored = support.observe(observer, ACCESSES)) {
            support.begin(0);
            support.access(2, 0, true);
            assertTrue(written.test());
            support.end(true, 1);
        }

        support.setDescription("Test CPU\nRegisters: A");
        String help = support.getExpressionsHelp();
        assertTrue(help.startsWith("Test CPU\nRegisters: A\n"));
        assertTrue(help.contains("twice[x]"));
        assertTrue(help.contains("mem16be[address]"));
        assertTrue(help.contains("write[address]"));
        assertTrue(help.endsWith(ExpressionParser.syntaxHelp()));
    }

    @Test
    public void valueFormatterChangesDisplayedValues() {
        DebuggingSupport support = support();
        support.setValueFormatter(value -> new Debugging.Value(value.text + "!", value.formats, value.changed));
        assertEquals("0!", support.compile("A").display().text);
        assertTrue(support.compile("A == 0").test());
    }

    @Test
    public void tapeMachinesRecordSymbolsAndHaveNoMemoryFunctions() throws Exception {
        DebuggingSupport support = new DebuggingSupport("ram", List.of("input", "output"), null);
        assertFalse(support.getExpressionsHelp().contains("read[address]"));
        assertThrows(IllegalArgumentException.class, () -> support.compile("read[1]"));
        try (AutoCloseable ignored = support.observe(observer, FULL)) {
            support.begin(0);
            support.tapeAccess("output", 3, "", "hello", true);
            support.tapeAccess("input", 0, 5, 5, false);
            assertTrue(support.accessed("output", 3, true));
            assertFalse(support.accessed("missing", 3, true));
            support.end(true, 1);
        }
        StepView view = observer.steps.get(0).capture().orElseThrow();
        assertTrue(view.rows.get(1).changed);
        assertFalse(view.rows.get(2).changed);
        assertThrows(IllegalArgumentException.class, () -> new DebuggingSupport("x", StepView.AccessFormat.TAPE, null));
        assertThrows(IllegalArgumentException.class, () -> new DebuggingSupport("x", List.of(), null));
    }

    @Test
    public void readOnlyMemoryPeeksMappedLocationsAndRejectsWrites() {
        MemoryContext<Byte> memory = DebuggingSupport.readOnly(cells, at -> at & 7);
        cells.cells[0] = 1;
        cells.cells[7] = 7;
        cells.cells[15] = 15;

        assertEquals(Byte.valueOf((byte) 1), memory.read(16));
        assertEquals(Byte.valueOf((byte) 7), memory.read(-1));
        assertArrayEquals(new Byte[]{7, 1}, memory.read(7, 2));
        assertEquals(Byte.valueOf((byte) 15), DebuggingSupport.readOnly(cells, at -> at).read(15));
        assertEquals(0, cells.reads);
        assertThrows(UnsupportedOperationException.class, () -> memory.write(0, (byte) 0));
        assertThrows(UnsupportedOperationException.class, memory::clear);
    }

    @Test
    public void readOnlyMemoryForwardsListenersToTheWrappedMemory() {
        MemoryContext<Byte> memory = DebuggingSupport.readOnly(cells, at -> at);
        List<Integer> changes = new ArrayList<>();
        MemoryContext.MemoryListener listener = new MemoryContext.MemoryListener() {
            @Override public void memoryContentChanged(int from, int to) { changes.add(from); }
            @Override public void memorySizeChanged() { changes.add(-1); }
        };

        memory.addMemoryListener(listener);
        cells.notifyMemoryContentChanged(3);
        memory.setMemoryNotificationsEnabled(false);
        assertFalse(cells.areMemoryNotificationsEnabled());
        cells.notifyMemoryContentChanged(4);
        memory.setMemoryNotificationsEnabled(true);
        memory.removeMemoryListener(listener);
        cells.notifyMemoryContentChanged(5);

        assertEquals(List.of(3), changes);
        assertTrue(memory.areMemoryNotificationsEnabled());
    }

    @Test
    public void fieldNamesAreCaseInsensitive() {
        DebuggingSupport support = new DebuggingSupport("test", StepView.AccessFormat.BYTE, null);
        support.register("h", 1, () -> 0x12);
        support.register("l", 1, () -> 0x34);
        support.registerPair("hl", "H", "L");
        support.inspect("mode", () -> "fast");

        assertTrue(support.compile("HL == 0x1234 && reg('Hl') == 0x1234").test());
        assertEquals("fast", support.compile("Mode").display().text);
        assertEquals("fast", support.compile("reg('MODE')").display().text);
    }

    @Test
    public void locationsAreSingleNonNegativeNumbers() {
        assertEquals(5, DebuggingSupport.location(List.of(5L)));
        assertThrows(IllegalArgumentException.class, () -> DebuggingSupport.location(List.of()));
        assertThrows(IllegalArgumentException.class, () -> DebuggingSupport.location(List.of("5")));
        assertThrows(IllegalArgumentException.class, () -> DebuggingSupport.location(List.of(-1L)));
        assertThrows(IllegalArgumentException.class, () -> DebuggingSupport.location(List.of(1L << 31)));
    }

    private DebuggingSupport support() {
        DebuggingSupport support = new DebuggingSupport("test", StepView.AccessFormat.BYTE,
                at -> DecodedInstruction.of(at, 1, "NOP", "00"));
        support.register("A", 1, () -> a[0]);
        return support;
    }

    private static final class Steps implements Debugging.Observer {
        final List<Debugging.Step> steps = new ArrayList<>();
        final List<Debugging.Block> blocks = new ArrayList<>();
        boolean stop, batch;

        @Override public boolean beforeStep() { return false; }
        @Override public boolean afterStep(Debugging.Step step) { steps.add(step); return stop; }
        @Override public boolean canBatchInstructions() { return batch; }
        @Override public void afterBlock(Debugging.Block block) { blocks.add(block); }
        @Override public void failed(String message) { throw new AssertionError(message); }
    }

    private static final class Cells extends AbstractMemoryContext<Byte> {
        final byte[] cells;
        int reads;

        Cells(int size) {
            cells = new byte[size];
        }

        @Override public String getName() { return "cells"; }
        @Override public Byte peek(int at) { return cells[at]; }
        @Override public Class<Byte> getCellTypeClass() { return Byte.class; }
        @Override public int getSize() { return cells.length; }
        @Override public void clear() { cells[0] = 0; }

        @Override
        public Byte read(int at) {
            reads++;
            return cells[at];
        }

        @Override
        public Byte[] read(int at, int count) {
            Byte[] values = new Byte[count];
            for (int i = 0; i < count; i++) values[i] = read(at + i);
            return values;
        }

        @Override public void write(int at, Byte value) { cells[at] = value; }

        @Override
        public void write(int at, Byte[] values, int count) {
            for (int i = 0; i < count; i++) cells[at + i] = values[i];
        }
    }
}
