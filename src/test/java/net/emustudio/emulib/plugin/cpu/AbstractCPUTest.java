/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.InMemoryPluginSettings;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.application.RunMode;
import net.emustudio.emulib.application.annotations.Annotation;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.application.annotations.InMemoryAnnotations;
import net.emustudio.emulib.emulation.Unchecked;
import net.emustudio.emulib.plugin.cpu.CPU.RunState;
import org.easymock.EasyMock;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_RUNNING;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_ADDR_FALLOUT;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_BAD_INSTR;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_BREAK;
import static net.emustudio.emulib.plugin.cpu.CPU.RunState.STATE_STOPPED_NORMAL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AbstractCPUTest {
    private final InMemoryAnnotations annotations = new InMemoryAnnotations(1);
    private final ExecutorService emulationThread = Executors.newSingleThreadExecutor();
    private TestCPU cpu;
    private AbstractCPUContext context;

    @Before
    public void setUp() {
        cpu = new TestCPU(applicationApi(RunMode.GUI), new InMemoryPluginSettings(TestCPU.DESCRIPTOR));
        context = contextOf(cpu);
        cpu.reset(0);
    }

    @After
    public void tearDown() throws InterruptedException {
        cpu.stop();
        emulationThread.shutdownNow();
        assertTrue(emulationThread.awaitTermination(10, TimeUnit.SECONDS));
    }

    @Test
    public void testCpuMustBeResetBeforeItRuns() {
        TestCPU newCpu = new TestCPU(applicationApi(RunMode.GUI), new InMemoryPluginSettings(TestCPU.DESCRIPTOR));

        assertEquals(STATE_STOPPED_NORMAL, newCpu.run());
        assertEquals(STATE_STOPPED_NORMAL, newCpu.step());
        assertEquals(0, newCpu.executed);

        newCpu.reset();
        assertEquals(STATE_STOPPED_BREAK, contextOf(newCpu).getRunState());
        assertEquals(STATE_STOPPED_BREAK, newCpu.step());
        assertEquals(1, newCpu.executed);
    }

    @Test
    public void testRunUntilHalt() {
        haltAt(10);

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
        assertEquals(STATE_STOPPED_NORMAL, context.getRunState());
        assertEquals(11, cpu.executed);

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
        assertEquals(11, cpu.executed);
    }

    @Test
    public void testRunStopsBeforeBreakpointAndCanGoOn() {
        haltAt(10);
        annotations.add(5, 6, Annotations.Kind.BREAKPOINT, "");

        assertEquals(STATE_STOPPED_BREAK, cpu.run());
        assertEquals(5, context.getInstructionLocation());
        assertEquals(5, cpu.executed);

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
        assertEquals(11, cpu.executed);
    }

    @Test
    public void testBreakpointOfUserAndOfRange() {
        annotations.add(Annotation.ofUser(5, 8, Annotations.Kind.BREAKPOINT, ""));

        for (int address = 5; address < 8; address++) {
            assertEquals(STATE_STOPPED_BREAK, cpu.run());
            assertEquals(address, context.getInstructionLocation());
        }
    }

    @Test
    public void testOtherAnnotationsDoNotStopTheCpu() {
        haltAt(10);
        annotations.add(5, 6, Annotations.Kind.COMMENT, "");
        annotations.add(6, 7, Annotations.Kind.LABEL, "start");

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
    }

    @Test(timeout = 10_000)
    public void testBreakpointAddedWhileRunning() throws Exception {
        Future<RunState> run = startRun();

        annotations.add(0x1234, 0x1235, Annotations.Kind.BREAKPOINT, "");

        assertEquals(STATE_STOPPED_BREAK, run.get());
        assertEquals(0x1234, context.getInstructionLocation());
    }

    @Test(timeout = 10_000)
    public void testPauseAndRunAgain() throws Exception {
        Future<RunState> run = startRun();
        assertEquals(STATE_RUNNING, context.getRunState());

        cpu.pause();
        assertEquals(STATE_STOPPED_BREAK, run.get());
        assertEquals(STATE_STOPPED_BREAK, context.getRunState());

        run = startRun();
        cpu.stop();
        assertEquals(STATE_STOPPED_NORMAL, run.get());
    }

    @Test(timeout = 10_000)
    public void testPauseDoesNotCancelStop() throws Exception {
        CountDownLatch inInstruction = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        cpu.program = address -> () -> {
            inInstruction.countDown();
            goOn.await();
            return STATE_RUNNING;
        };
        Future<RunState> run = emulationThread.submit(cpu::run);
        inInstruction.await();

        cpu.stop();
        cpu.pause();
        goOn.countDown();

        assertEquals(STATE_STOPPED_NORMAL, run.get());
        assertEquals(1, cpu.executed);
    }

    @Test
    public void testPauseBeforeRunIsNotRemembered() {
        haltAt(3);
        cpu.pause();

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
        assertEquals(4, cpu.executed);
    }

    @Test
    public void testStopOfPausedCpu() {
        List<RunState> states = recordStates();

        cpu.stop();
        cpu.stop();

        assertEquals(STATE_STOPPED_NORMAL, context.getRunState());
        assertEquals(List.of(STATE_STOPPED_NORMAL), states);
    }

    @Test(timeout = 10_000)
    public void testInterruptOfThreadPausesTheCpu() throws Exception {
        AtomicBoolean interrupted = new AtomicBoolean();
        CountDownLatch started = new CountDownLatch(1);
        cpu.program = address -> () -> {
            started.countDown();
            return STATE_RUNNING;
        };
        Thread thread = new Thread(() -> {
            cpu.run();
            interrupted.set(Thread.currentThread().isInterrupted());
        });
        thread.start();
        started.await();

        thread.interrupt();
        thread.join();

        assertTrue(interrupted.get());
        assertEquals(STATE_STOPPED_BREAK, context.getRunState());
    }

    @Test
    public void testRunCancelledByListenerExecutesNothing() {
        for (Runnable cancel : List.<Runnable>of(cpu::pause, cpu::stop, () -> Thread.currentThread().interrupt())) {
            CPUListener listener = new CPUListener() {
                @Override
                public void runStateChanged(RunState runState) {
                    if (runState == STATE_RUNNING) {
                        cancel.run();
                    }
                }
            };
            cpu.reset(0);
            context.addCPUListener(listener);
            cpu.run();
            context.removeCPUListener(listener);
            Thread.interrupted();

            assertEquals(0, cpu.executed);
        }
        assertEquals(STATE_STOPPED_BREAK, context.getRunState());
    }

    @Test
    public void testStopByListenerIsTheFinalState() {
        context.addCPUListener(new CPUListener() {
            @Override
            public void runStateChanged(RunState runState) {
                if (runState == STATE_RUNNING) {
                    cpu.stop();
                }
            }
        });

        assertEquals(STATE_STOPPED_NORMAL, cpu.run());
        assertEquals(0, cpu.executed);
    }

    @Test
    public void testRunOnInterruptedThreadExecutesNothing() {
        Thread.currentThread().interrupt();
        RunState state = cpu.run();

        assertTrue(Thread.interrupted());
        assertEquals(STATE_STOPPED_BREAK, state);
        assertEquals(0, cpu.executed);
    }

    @Test(timeout = 10_000)
    public void testExecutionWaitsForListenersOfPreviousChange() throws Exception {
        haltAt(4);
        for (Callable<RunState> execution : List.<Callable<RunState>>of(cpu::step, cpu::run)) {
            cpu.reset(0);
            cpu.executed = 0;
            CountDownLatch called = new CountDownLatch(1);
            CountDownLatch released = new CountDownLatch(1);
            CPUListener listener = new CPUListener() {
                @Override
                public void internalStateChanged() {
                    called.countDown();
                    Unchecked.run(released::await);
                }
            };
            context.addCPUListener(listener);
            Thread user = new Thread(() -> cpu.setInstructionLocation(3));
            user.start();
            called.await();

            Future<RunState> result = emulationThread.submit(execution);
            try {
                assertThrows(TimeoutException.class, () -> result.get(100, TimeUnit.MILLISECONDS));
                assertEquals(0, cpu.executed);
            } finally {
                released.countDown();
            }
            result.get();
            user.join();
            assertTrue(cpu.executed > 0);
            context.removeCPUListener(listener);
        }
    }

    @Test(timeout = 10_000)
    public void testChangeWaitsForListenersOfPreviousChange() throws Exception {
        CountDownLatch called = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        List<Integer> seen = new CopyOnWriteArrayList<>();
        context.addCPUListener(new CPUListener() {
            @Override
            public void internalStateChanged() {
                called.countDown();
                Unchecked.run(released::await);
                seen.add(context.getInstructionLocation());
            }
        });
        Thread user = new Thread(() -> cpu.setInstructionLocation(3));
        user.start();
        called.await();

        FutureTask<Void> change = new FutureTask<>(() -> cpu.setInstructionLocation(5), null);
        new Thread(change).start();
        try {
            assertThrows(TimeoutException.class, () -> change.get(100, TimeUnit.MILLISECONDS));
            assertEquals(3, context.getInstructionLocation());
        } finally {
            released.countDown();
        }
        change.get();
        user.join();
        assertEquals(List.of(3, 5), seen);
    }

    @Test
    public void testExceptionsStopTheCpu() {
        assertEquals(STATE_STOPPED_BAD_INSTR, runFailing(new IllegalStateException("test")));
        assertEquals(STATE_STOPPED_BAD_INSTR, runFailing(new Exception("test")));
        assertEquals(STATE_STOPPED_ADDR_FALLOUT, runFailing(new IndexOutOfBoundsException("test")));
        assertEquals(STATE_STOPPED_ADDR_FALLOUT, runFailing(new Exception(new ArrayIndexOutOfBoundsException("test"))));
    }

    @Test
    public void testErrorStopsTheCpuAndIsThrown() {
        cpu.program = address -> () -> {
            throw new AssertionError("test");
        };

        assertThrows(AssertionError.class, cpu::run);
        assertEquals(STATE_STOPPED_BAD_INSTR, context.getRunState());
        cpu.reset(0);
        assertThrows(AssertionError.class, cpu::step);
        assertEquals(STATE_STOPPED_BAD_INSTR, context.getRunState());
    }

    @Test
    public void testStepIgnoresBreakpoints() {
        annotations.add(0, 2, Annotations.Kind.BREAKPOINT, "");

        assertEquals(STATE_STOPPED_BREAK, cpu.step());
        assertEquals(STATE_STOPPED_BREAK, cpu.step());
        assertEquals(2, context.getInstructionLocation());
    }

    @Test
    public void testListeners() {
        haltAt(1);
        List<Object> events = new ArrayList<>();
        CPUListener listener = new CPUListener() {
            @Override
            public void runStateChanged(RunState runState) {
                events.add(runState);
                throw new IllegalStateException("test: a failing listener");
            }

            @Override
            public void internalStateChanged() {
                events.add("internal");
            }
        };
        context.addCPUListener(listener);

        cpu.step();
        assertEquals(List.of("internal"), events);

        events.clear();
        cpu.run();
        assertEquals(List.of(STATE_RUNNING, STATE_STOPPED_NORMAL, "internal"), events);

        events.clear();
        cpu.reset(5);
        assertEquals(List.of(STATE_STOPPED_BREAK, "internal"), events);

        events.clear();
        cpu.setInstructionLocation(7);
        assertEquals(List.of("internal"), events);
        assertEquals(7, context.getInstructionLocation());

        context.removeCPUListener(listener);
        cpu.reset(5);
        assertEquals(1, events.size());
    }

    @Test
    public void testErrorInLaterStepIsBadInstruction() {
        cpu.program = address -> () -> {
            if (address == 2) {
                throw new AssertionError("test");
            }
            return STATE_RUNNING;
        };
        cpu.setStepObserver(EasyMock.createNiceMock(StepObserver.class));

        assertThrows(AssertionError.class, cpu::run);

        assertEquals(STATE_STOPPED_BAD_INSTR, context.getRunState());
    }

    @Test
    public void testAnythingThrownByListenerDoesNotAffectOthers() {
        for (Throwable failure : List.of(new AssertionError("test"), new IOException("test"))) {
            List<String> events = new ArrayList<>();
            cpu.reset(0);
            haltAt(1);
            CPUListener failing = new CPUListener() {
                @Override
                public void runStateChanged(RunState runState) {
                    Unchecked.sneakyThrow(failure);
                }

                @Override
                public void internalStateChanged() {
                    Unchecked.sneakyThrow(failure);
                }
            };
            CPUListener other = new CPUListener() {
                @Override
                public void runStateChanged(RunState runState) {
                    events.add(runState.toString());
                }

                @Override
                public void internalStateChanged() {
                    events.add("internal");
                }
            };
            context.addCPUListener(failing);
            context.addCPUListener(other);

            assertEquals(STATE_STOPPED_NORMAL, cpu.run());
            cpu.reset(0);

            assertEquals(List.of("running", "stopped", "internal", "breakpoint", "internal"), events);
            context.removeCPUListener(failing);
            context.removeCPUListener(other);
        }
    }

    @Test
    public void testListenersAreCalledOnceAfterNestedChange() {
        List<String> events = new ArrayList<>();
        context.addCPUListener(new CPUListener() {
            @Override
            public void internalStateChanged() {
                events.add("internal");
            }
        });

        cpu.whileStopped(() -> {
            cpu.setInstructionLocation(3);
            cpu.stop();
            events.add("change");
            return null;
        });

        assertEquals(List.of("change", "internal"), events);
        assertEquals(STATE_STOPPED_NORMAL, context.getRunState());
    }

    @Test
    public void testListenerCanChangeTheState() {
        haltAt(1);
        cpu.run();
        context.addCPUListener(new CPUListener() {
            @Override
            public void runStateChanged(RunState runState) {
                if (runState == STATE_STOPPED_BREAK) {
                    cpu.stop();
                }
            }
        });
        List<RunState> states = recordStates();

        cpu.reset(0);

        assertEquals(List.of(STATE_STOPPED_BREAK, STATE_STOPPED_NORMAL), states);
    }

    @Test(timeout = 10_000)
    public void testInternalStateIsNotAnnouncedDuringRun() throws Exception {
        CountDownLatch announced = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        List<RunState> executed = new CopyOnWriteArrayList<>();
        CPUListener slowListener = new CPUListener() {
            @Override
            public void internalStateChanged() {
                announced.countDown();
                Unchecked.run(finish::await);
                executed.add(context.getRunState());
            }
        };
        context.addCPUListener(slowListener);
        Thread user = new Thread(() -> cpu.setInstructionLocation(1));
        user.start();
        announced.await();
        haltAt(5);

        Future<RunState> run = emulationThread.submit(cpu::run);
        assertThrows(TimeoutException.class, () -> run.get(50, TimeUnit.MILLISECONDS));
        assertEquals(0, cpu.executed);
        finish.countDown();

        assertEquals(STATE_STOPPED_NORMAL, run.get());
        user.join();
        assertEquals(List.of(STATE_STOPPED_BREAK, STATE_STOPPED_NORMAL), executed);
    }

    @Test(timeout = 10_000)
    public void testStateCannotChangeWhileRunning() throws Exception {
        Future<RunState> run = startRun();

        assertThrows(IllegalStateException.class, () -> cpu.reset(0));
        assertThrows(IllegalStateException.class, () -> cpu.setInstructionLocation(0));
        assertThrows(IllegalStateException.class, () -> cpu.whileStopped(() -> 1));

        cpu.pause();
        run.get();
        assertEquals((Integer) 1, cpu.whileStopped(() -> 1));
    }

    @Test
    public void testInstructionLocationOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> cpu.setInstructionLocation(-1));
        assertThrows(IllegalArgumentException.class, () -> cpu.setInstructionLocation(0x10000));
    }

    @Test(timeout = 10_000)
    public void testSecondRunInParallelDoesNothing() throws Exception {
        Future<RunState> run = startRun();

        assertEquals(STATE_RUNNING, cpu.run());
        assertEquals(STATE_RUNNING, cpu.step());

        cpu.pause();
        assertEquals(STATE_STOPPED_BREAK, run.get());
    }

    @Test
    public void testCpuWithoutFrequency() {
        assertThrows(UnsupportedOperationException.class, () -> cpu.setTargetFrequencyKHz(1000));
        assertThrows(UnsupportedOperationException.class, () -> context.setTargetFrequencyKHz(1000));
        assertTrue(Double.isNaN(context.getTargetFrequencyKHz()));
        assertTrue(Double.isNaN(context.getMeasuredFrequencyKHz()));
        assertFalse(context.isPassedCyclesSupported());
    }

    @Test
    public void testFrequencyIsSaved() {
        PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequency.DESCRIPTOR);
        TestCPU cpu = new TestCPU.WithFrequency(applicationApi(RunMode.CLI), settings);
        assertEquals(1000, contextOf(cpu).getTargetFrequencyKHz(), 0);

        cpu.setTargetFrequencyKHz(4000);

        assertEquals(4000, contextOf(cpu).getTargetFrequencyKHz(), 0);
        assertEquals(Optional.of(4000.0), settings.getDouble(AbstractCPU.FREQUENCY_SETTING));
        TestCPU nextCpu = new TestCPU.WithFrequency(applicationApi(RunMode.CLI), settings);
        assertEquals(4000, contextOf(nextCpu).getTargetFrequencyKHz(), 0);
        assertTrue(contextOf(nextCpu).isPassedCyclesSupported());
    }

    @Test
    public void testFrequencySetByPluginIsNotSaved() {
        PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequencyChoices.DESCRIPTOR);
        TestCPU cpu = new TestCPU.WithFrequencyChoices(applicationApi(RunMode.GUI), settings);
        CPUContext context = contextOf(cpu);

        context.setTargetFrequencyKHz(2000);
        assertThrows(IllegalArgumentException.class, () -> context.setTargetFrequencyKHz(0));
        assertThrows(IllegalArgumentException.class, () -> context.setTargetFrequencyKHz(3000));

        assertEquals(2000, context.getTargetFrequencyKHz(), 0);
        assertEquals(Optional.empty(), settings.getDouble(AbstractCPU.FREQUENCY_SETTING));
    }

    @Test
    public void testFrequencyIsNotSavedInAutomation() {
        PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequency.DESCRIPTOR);
        TestCPU cpu = new TestCPU.WithFrequency(applicationApi(RunMode.CLI_AUTO), settings);

        cpu.setTargetFrequencyKHz(4000);

        assertEquals(4000, contextOf(cpu).getTargetFrequencyKHz(), 0);
        assertEquals(Optional.empty(), settings.getDouble(AbstractCPU.FREQUENCY_SETTING));
    }

    @Test
    public void testInvalidSavedFrequencyIsIgnored() {
        for (double invalid : new double[]{0, -1, Double.NaN}) {
            PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequency.DESCRIPTOR);
            settings.set(AbstractCPU.FREQUENCY_SETTING, invalid);

            TestCPU cpu = new TestCPU.WithFrequency(applicationApi(RunMode.GUI), settings);

            assertEquals(1000, contextOf(cpu).getTargetFrequencyKHz(), 0);
        }
    }

    @Test
    public void testFrequencyWhichIsNotOneOfChoicesIsRejected() {
        for (RunMode runMode : List.of(RunMode.GUI, RunMode.CLI_AUTO)) {
            PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequencyChoices.DESCRIPTOR);
            TestCPU cpu = new TestCPU.WithFrequencyChoices(applicationApi(runMode), settings);

            assertThrows(IllegalArgumentException.class, () -> cpu.setTargetFrequencyKHz(3000));
            assertEquals(1000, contextOf(cpu).getTargetFrequencyKHz(), 0);

            cpu.setTargetFrequencyKHz(2000);
            assertEquals(2000, contextOf(cpu).getTargetFrequencyKHz(), 0);
        }
    }

    @Test
    public void testInvalidFrequencyIsNotSaved() {
        PluginSettings settings = new InMemoryPluginSettings(TestCPU.WithFrequency.DESCRIPTOR);
        TestCPU cpu = new TestCPU.WithFrequency(applicationApi(RunMode.GUI), settings);

        assertThrows(IllegalArgumentException.class, () -> cpu.setTargetFrequencyKHz(0));
        assertThrows(IllegalArgumentException.class, () -> cpu.setTargetFrequencyKHz(Double.NaN));

        assertEquals(1000, contextOf(cpu).getTargetFrequencyKHz(), 0);
        assertEquals(Optional.empty(), settings.getDouble(AbstractCPU.FREQUENCY_SETTING));
    }

    @Test(timeout = 10_000)
    public void testPauseWakesUpSlowCpu() throws Exception {
        TestCPU cpu = new TestCPU.WithFrequency(applicationApi(RunMode.GUI),
                new InMemoryPluginSettings(TestCPU.WithFrequency.DESCRIPTOR));
        CountDownLatch started = new CountDownLatch(1);
        cpu.program = address -> () -> {
            started.countDown();
            cpu.addCycles(60_000_000);      // one minute
            return STATE_RUNNING;
        };
        cpu.reset(0);
        Future<RunState> run = emulationThread.submit(cpu::run);
        started.await();

        cpu.pause();

        assertEquals(STATE_STOPPED_BREAK, run.get());
        assertEquals(1, cpu.executed);
    }

    @Test
    public void testPassedCyclesListener() {
        AtomicInteger cycles = new AtomicInteger();
        cpu.program = address -> () -> {
            cpu.addCycles(4);
            return address == 2 ? STATE_STOPPED_NORMAL : STATE_RUNNING;
        };
        context.addPassedCyclesListener(passed -> cycles.addAndGet((int) passed));

        cpu.run();

        assertEquals(12, cycles.get());
    }

    private void haltAt(int haltAddress) {
        cpu.program = address -> () -> address == haltAddress ? STATE_STOPPED_NORMAL : STATE_RUNNING;
    }

    private Future<RunState> startRun() throws InterruptedException, ExecutionException, TimeoutException {
        CountDownLatch started = new CountDownLatch(1);
        cpu.program = address -> () -> {
            started.countDown();
            return STATE_RUNNING;
        };
        Future<RunState> run = emulationThread.submit(cpu::run);
        started.await();
        return run;
    }

    private RunState runFailing(Exception exception) {
        cpu.reset(0);
        cpu.program = address -> () -> {
            throw exception;
        };
        RunState state = cpu.run();
        assertEquals(state, context.getRunState());

        cpu.reset(0);
        assertEquals(state, cpu.step());
        return state;
    }

    private List<RunState> recordStates() {
        List<RunState> states = new CopyOnWriteArrayList<>();
        context.addCPUListener(new CPUListener() {
            @Override
            public void runStateChanged(RunState runState) {
                states.add(runState);
            }

            @Override
            public void internalStateChanged() {
            }
        });
        return states;
    }

    private ApplicationApi applicationApi(RunMode runMode) {
        ApplicationApi applicationApi = EasyMock.createNiceMock(ApplicationApi.class);
        EasyMock.expect(applicationApi.getAnnotations()).andReturn(annotations).anyTimes();
        EasyMock.expect(applicationApi.getRunMode()).andReturn(runMode).anyTimes();
        EasyMock.replay(applicationApi);
        return applicationApi;
    }

    private static AbstractCPUContext contextOf(AbstractCPU cpu) {
        return new AbstractCPUContext(cpu) {
            @Override
            public Decoder getDecoder() {
                throw new UnsupportedOperationException();
            }
        };
    }
}
