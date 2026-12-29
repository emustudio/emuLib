/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.InMemoryPluginSettings;
import net.emustudio.emulib.application.RunMode;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.application.annotations.InMemoryAnnotations;
import net.emustudio.emulib.plugin.cpu.CPU.RunState;
import net.emustudio.emulib.plugin.memory.AbstractMemoryContext;
import net.emustudio.emulib.plugin.memory.MemoryContext;
import org.easymock.EasyMock;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_RUNNING;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_BAD_INSTR;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_BREAK;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_NORMAL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class StepObserverTest {
    private final InMemoryAnnotations annotations = new InMemoryAnnotations(1);
    private final RecordingObserver observer = new RecordingObserver();
    private TestCPU cpu;

    @Before
    public void setUp() {
        cpu = new TestCPU(applicationApi(), new InMemoryPluginSettings(TestCPU.DESCRIPTOR));
        cpu.reset(0);
    }

    @Test
    public void testEveryInstructionIsReported() {
        cpu.program = address -> () -> {
            cpu.addCycles(4);
            if (address == 1) {
                cpu.reportInput("port", 0x10, (byte) 5);
                cpu.reportOutput("port", 0x11, (byte) 6);
                cpu.addCycles(7);
            }
            return address == 2 ? STATE_STOPPED_NORMAL : STATE_RUNNING;
        };
        cpu.setStepObserver(observer);

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());

        assertEquals(List.of(
                "before 0", "after 1 cycles 4 running",
                "before 1", "in port 16 5", "out port 17 6", "after 2 cycles 11 running",
                "before 2", "after 3 cycles 4 stopped"), observer.events);
    }

    @Test
    public void testOnlyReadsOfObservedMemoryAreReported() {
        MemoryContext<Integer> memory = new IntegerMemory(5, 6, 7);
        MemoryContext<Integer> observed = cpu.observeReads(memory);
        cpu.program = address -> () -> {
            memory.read(0);
            observed.write(1, observed.read(0) + observed.read(1, 2).length);
            observed.peek(2);
            return STATE_STOPPED_NORMAL;
        };

        cpu.run();
        cpu.reset(0);
        cpu.setStepObserver(observer);
        cpu.run();

        assertEquals(List.of("before 0", "read 0 5", "read 1 7", "read 2 7", "after 1 cycles 0 stopped"), observer.events);
        assertEquals(7, (int) memory.peek(1));
    }

    @Test
    public void testStepIsReported() {
        cpu.setStepObserver(observer);

        assertEquals(STATE_STOPPED_BREAK, cpu.step());

        assertEquals(List.of("before 0", "after 1 cycles 0 running"), observer.events);
    }

    @Test
    public void testInterruptIsReportedAsSeparateStep() {
        cpu.program = address -> () -> {
            if (address == 1) {
                cpu.pc = 0x38;
                cpu.reportInterrupt("RST 7");
            }
            return STATE_RUNNING;
        };
        annotations.add(0x38, 0x39, Annotations.Kind.BREAKPOINT, "first instruction of the handler");
        cpu.setStepObserver(observer);

        assertEquals(STATE_STOPPED_BREAK, cpu.run());

        assertEquals(List.of("before 0", "after 1 cycles 0 running",
                "before 1", "interrupt RST 7", "after 56 cycles 0 running"), observer.events);
    }

    @Test
    public void testFailingInstructionIsFinished() {
        cpu.program = address -> () -> {
            throw new IllegalStateException("test");
        };
        cpu.setStepObserver(observer);

        assertEquals(STATE_STOPPED_BAD_INSTR, cpu.run());

        assertEquals(List.of("before 0", "after 1 cycles 0 stopped (instruction fallout)"), observer.events);
    }

    @Test
    public void testFailingObserverIsRemoved() {
        for (String failingEvent : List.of("before", "in", "after")) {
            AtomicInteger failures = new AtomicInteger();
            cpu.reset(0);
            cpu.program = address -> () -> {
                cpu.reportInput("port", 1, 1);
                return address == 5 ? STATE_STOPPED_NORMAL : STATE_RUNNING;
            };
            cpu.setStepObserver(new RecordingObserver() {
                @Override
                void add(String event) {
                    if (event.startsWith(failingEvent)) {
                        failures.incrementAndGet();
                        throw new IllegalStateException("test");
                    }
                }
            });

            assertEquals(STATE_STOPPED_NORMAL, cpu.run());

            assertEquals(6, cpu.executed);
            assertEquals(1, failures.get());
        }
    }

    @Test
    public void testObserverWhichThrowsErrorIsRemoved() {
        for (String failingEvent : List.of("before", "in", "after")) {
            AtomicInteger calls = new AtomicInteger();
            cpu.reset(0);
            cpu.program = address -> () -> {
                cpu.reportInput("port", 1, 1);
                return address == 2 ? STATE_STOPPED_NORMAL : STATE_RUNNING;
            };
            cpu.setStepObserver(new RecordingObserver() {
                @Override
                void add(String event) {
                    calls.incrementAndGet();
                    if (event.startsWith(failingEvent)) {
                        throw new AssertionError("test");
                    }
                }
            });

            assertEquals(STATE_STOPPED_NORMAL, cpu.run());

            assertEquals(List.of("before", "in", "after").indexOf(failingEvent) + 1, calls.get());
        }
    }

    @Test
    public void testObserverRemovedDuringStepSeesItsEnd() {
        cpu.program = address -> () -> {
            if (address == 1) {
                cpu.setStepObserver(null);
            }
            return address == 3 ? STATE_STOPPED_NORMAL : STATE_RUNNING;
        };
        cpu.setStepObserver(observer);

        cpu.run();

        assertEquals(List.of("before 0", "after 1 cycles 0 running", "before 1", "after 2 cycles 0 running"),
                observer.events);
        assertEquals(4, cpu.executed);
    }

    @Test
    public void testReportsWithoutObserverDoNothing() {
        cpu.program = address -> () -> {
            cpu.reportInput("port", 1, 1);
            cpu.reportOutput("port", 1, 1);
            cpu.reportInterrupt("RST 7");
            return STATE_STOPPED_NORMAL;
        };

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
    }

    @Test(timeout = 10_000)
    public void testObserverEndsBatchButNotRun() throws Exception {
        CountDownLatch inBatch = new CountDownLatch(1);
        AtomicInteger batches = new AtomicInteger();
        TestCPU batchCpu = new TestCPU(applicationApi(), new InMemoryPluginSettings(TestCPU.DESCRIPTOR)) {
            @Override
            protected RunState runInternal() {
                batches.incrementAndGet();
                do {
                    pc = (pc + 1) & 0xFFFF;
                    inBatch.countDown();
                } while (canContinue(pc));
                return STATE_RUNNING;
            }
        };
        CountDownLatch observed = new CountDownLatch(100);
        batchCpu.reset(0);
        Thread thread = new Thread(batchCpu::run);
        thread.start();
        inBatch.await();
        assertEquals(0, batchCpu.executed);

        batchCpu.setStepObserver(new RecordingObserver() {
            @Override
            void add(String event) {
                observed.countDown();
            }
        });
        observed.await();
        assertEquals(1, batches.get());
        assertTrue(batchCpu.executed >= 49);

        batchCpu.setStepObserver(null);
        while (batches.get() == 1) {
            Thread.onSpinWait();
        }
        assertEquals(2, batches.get());
        batchCpu.pause();
        thread.join();
        assertEquals(STATE_STOPPED_BREAK, batchCpu.getRunState());
    }

    private ApplicationApi applicationApi() {
        ApplicationApi applicationApi = EasyMock.createNiceMock(ApplicationApi.class);
        EasyMock.expect(applicationApi.getAnnotations()).andReturn(annotations).anyTimes();
        EasyMock.expect(applicationApi.getRunMode()).andReturn(RunMode.GUI).anyTimes();
        EasyMock.replay(applicationApi);
        return applicationApi;
    }

    private static class RecordingObserver implements StepObserver {
        final List<String> events = new CopyOnWriteArrayList<>();

        void add(String event) {
            events.add(event);
        }

        @Override
        public void beforeStep(int address) {
            add("before " + address);
        }

        @Override
        public void read(int address, Object value) {
            add("read " + address + " " + value);
        }

        @Override
        public void input(String source, int address, Object value) {
            add("in " + source + " " + address + " " + value);
        }

        @Override
        public void output(String source, int address, Object value) {
            add("out " + source + " " + address + " " + value);
        }

        @Override
        public void interrupt(String description) {
            add("interrupt " + description);
        }

        @Override
        public void afterStep(int nextAddress, long cycles, RunState state) {
            add("after " + nextAddress + " cycles " + cycles + " " + state);
        }
    }

    private static class IntegerMemory extends AbstractMemoryContext<Integer> {
        private final Integer[] cells;

        IntegerMemory(Integer... cells) {
            this.cells = cells;
        }

        @Override
        public Integer read(int address) {
            return cells[address];
        }

        @Override
        public Integer[] read(int address, int count) {
            return Arrays.copyOfRange(cells, address, address + count);
        }

        @Override
        public void write(int address, Integer value) {
            cells[address] = value;
        }

        @Override
        public void write(int address, Integer[] values) {
            System.arraycopy(values, 0, cells, address, values.length);
        }

        @Override
        public Integer peek(int address) {
            return cells[address];
        }

        @Override
        public Class<Integer> getCellType() {
            return Integer.class;
        }
    }
}
