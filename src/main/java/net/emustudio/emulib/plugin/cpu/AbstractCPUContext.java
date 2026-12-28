/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.emulation.PassedCyclesListener;

import java.util.Objects;

/**
 * Base class of a context of a CPU which extends {@link AbstractCPU}. Only {@link #getDecoder()} is missing.
 */
public abstract class AbstractCPUContext implements CPUContext {
    private final AbstractCPU cpu;

    /**
     * Creates the context.
     *
     * @param cpu CPU to which the context belongs
     */
    protected AbstractCPUContext(AbstractCPU cpu) {
        this.cpu = Objects.requireNonNull(cpu);
    }

    @Override
    public CPU.RunState getRunState() {
        return cpu.getRunState();
    }

    @Override
    public int getInstructionLocation() {
        return cpu.getInstructionLocation();
    }

    @Override
    public double getTargetFrequencyKHz() {
        return cpu.getTargetFrequencyKHz();
    }

    @Override
    public void setTargetFrequencyKHz(double kHz) {
        cpu.setUnsavedFrequencyKHz(kHz);
    }

    @Override
    public double getMeasuredFrequencyKHz() {
        return cpu.getMeasuredFrequencyKHz();
    }

    /**
     * Tells whether the CPU counts cycles. A CPU which calls {@link AbstractCPU#addCycles(long)}, but its frequency cannot be
     * set, should override this method.
     *
     * @return true if the frequency of the CPU can be set
     */
    @Override
    public boolean isPassedCyclesSupported() {
        return cpu.isFrequencySupported();
    }

    @Override
    public void addCPUListener(CPUListener listener) {
        cpu.addCPUListener(listener);
    }

    @Override
    public void removeCPUListener(CPUListener listener) {
        cpu.removeCPUListener(listener);
    }

    @Override
    public void addPassedCyclesListener(PassedCyclesListener listener) {
        cpu.addPassedCyclesListener(listener);
    }

    @Override
    public void removePassedCyclesListener(PassedCyclesListener listener) {
        cpu.removePassedCyclesListener(listener);
    }
}
