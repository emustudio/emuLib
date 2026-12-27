/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class DefaultCompilerContextTest {
    private final DefaultCompilerContext<ByteCode> context = new DefaultCompilerContext<>();

    @Test
    public void testLoadersKeepTheirOrder() {
        ProgramLoader<ByteCode> memory = new TestLoader();
        ProgramLoader<ByteCode> disk = new TestLoader();
        context.addProgramLoader("Load to memory", memory);
        context.addProgramLoader("Save to disk", disk);

        assertEquals(List.of("Load to memory", "Save to disk"), new ArrayList<>(context.getProgramLoaders().values()));
        assertEquals(List.of(memory, disk), new ArrayList<>(context.getProgramLoaders().keySet()));

        context.removeProgramLoader(memory);
        assertEquals(Map.of(disk, "Save to disk"), context.getProgramLoaders());
    }

    @Test
    public void testReturnedLoadersDoNotChange() {
        Map<ProgramLoader<ByteCode>, String> before = context.getProgramLoaders();
        context.addProgramLoader("Load to memory", new TestLoader());

        assertEquals(Map.of(), before);
        assertThrows(UnsupportedOperationException.class, () -> context.getProgramLoaders().clear());
    }

    @Test
    public void testLoaderNeedsLabel() {
        assertThrows(IllegalArgumentException.class, () -> context.addProgramLoader(" ", new TestLoader()));
    }

    private static class TestLoader implements ProgramLoader<ByteCode> {
        @Override
        public boolean canLoad(CompiledProgram<ByteCode> program) {
            return true;
        }

        @Override
        public void load(CompiledProgram<ByteCode> program) {
        }
    }
}
