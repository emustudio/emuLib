/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.plugin.PluginDescriptor;

import java.util.function.IntFunction;

/**
 * Every instruction takes one address. The program decides what an instruction does.
 */
class TestCPU extends AbstractCPU {
    static final PluginDescriptor DESCRIPTOR = PluginDescriptor.parse(
            "type: cpu\npluginClass: a.Cpu\ntitle: CPU\nversion: 1.0.0\n", "test");

    interface Instruction {
        RunState execute() throws Exception;
    }

    volatile IntFunction<Instruction> program = address -> () -> RunState.STATE_RUNNING;
    volatile int pc;
    volatile int executed;

    TestCPU(ApplicationApi applicationApi, PluginSettings settings) {
        super(0, applicationApi, settings);
    }

    static class WithFrequency extends TestCPU {
        static final PluginDescriptor DESCRIPTOR = PluginDescriptor.parse(
                "type: cpu\npluginClass: a.Cpu\ntitle: CPU\nversion: 1.0.0\n"
                        + "settings: [{name: frequency_khz, label: Frequency, type: float, default: 1000}]\n", "test");

        WithFrequency(ApplicationApi applicationApi, PluginSettings settings) {
            super(applicationApi, settings);
        }

        @Override
        public PluginDescriptor getDescriptor() {
            return DESCRIPTOR;
        }
    }

    static class WithFrequencyChoices extends TestCPU {
        static final PluginDescriptor DESCRIPTOR = PluginDescriptor.parse(
                "type: cpu\npluginClass: a.Cpu\ntitle: CPU\nversion: 1.0.0\n"
                        + "settings: [{name: frequency_khz, label: Frequency, type: float, choices: [1000, 2000], "
                        + "default: 1000}]\n", "test");

        WithFrequencyChoices(ApplicationApi applicationApi, PluginSettings settings) {
            super(applicationApi, settings);
        }

        @Override
        public PluginDescriptor getDescriptor() {
            return DESCRIPTOR;
        }
    }

    @Override
    public PluginDescriptor getDescriptor() {
        return DESCRIPTOR;
    }

    @Override
    protected RunState stepInternal() throws Exception {
        int address = pc;
        pc = (address + 1) & 0xFFFF;
        executed++;
        return program.apply(address).execute();
    }

    @Override
    protected void resetInternal(int address) {
        pc = address;
        executed = 0;
    }

    @Override
    protected int getInstructionLocation() {
        return pc;
    }

    @Override
    protected void setInstructionLocationInternal(int address) {
        pc = address;
    }

    @Override
    public int getAddressSpaceSize() {
        return 0x10000;
    }

    @Override
    public boolean isAutomationSupported() {
        return true;
    }

    @Override
    public void initialize() {
    }

    @Override
    public void destroy() {
    }
}
