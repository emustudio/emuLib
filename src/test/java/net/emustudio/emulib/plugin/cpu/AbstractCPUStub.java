/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.cpu;

import net.emustudio.emulib.plugin.annotations.PLUGIN_TYPE;
import net.emustudio.emulib.plugin.annotations.PluginRoot;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.settings.PluginSettings;
import javax.swing.JPanel;

@PluginRoot(type = PLUGIN_TYPE.CPU, title = "title")
public class AbstractCPUStub extends AbstractCPU {
    int destroyed;
    int location;
    Thread executionThread;
    private final AbstractCPUContext context = new AbstractCPUContext() {
        @Override
        public String getName() {
            return "Test CPU";
        }

        @Override public int getInstructionLocation() { return location; }
        @Override public boolean isPassedCyclesSupported() { return false; }
    };

    public AbstractCPUStub(ApplicationApi applicationApi, PluginSettings settings) {
        super(44, applicationApi, settings);
    }

    @Override protected void destroyInternal() { destroyed++; }
    @Override protected AbstractCPUContext cpuContext() { return context; }
    @Override protected RunState executeInternal() { executionThread = Thread.currentThread(); return RunState.STATE_STOPPED_NORMAL; }
    @Override protected RunState stepInternal() { executionThread = Thread.currentThread(); return RunState.STATE_STOPPED_BREAK; }
    @Override protected void resetInternal(int location) { this.location = location; }
    @Override public JPanel getStatusPanel() { return null; }
    @Override protected boolean setInstructionLocationInternal(int location) {
        if (location < 0) return false;
        this.location = location;
        return true;
    }
    @Override public int getAddressSpaceSize() { return 256; }
    @Override public Decoder getDecoder() { return null; }
    @Override public void initialize() { }
    @Override public String getDescription() { return "CPU stub"; }
}
