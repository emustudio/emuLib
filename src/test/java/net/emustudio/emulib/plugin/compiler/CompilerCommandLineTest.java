/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.plugin.PluginDescriptor;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CompilerCommandLineTest {
    private final PrintStream standardOutput = System.out;
    private final PrintStream standardError = System.err;
    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();
    private final ByteArrayOutputStream errors = new ByteArrayOutputStream();
    private final List<String> compilations = new ArrayList<>();
    private final List<String> levels = new ArrayList<>();
    private final CompilerCommandLine commandLine = new CompilerCommandLine("test", new TestCompiler(), "hex",
            "\t--level\tn: level\n", (option, following) -> {
        if (!option.equals("--level")) {
            return false;
        }
        if (!following.hasNext()) {
            throw new IllegalArgumentException("expected level");
        }
        return levels.add(following.next());
    });

    @Before
    public void setUp() {
        System.setOut(new PrintStream(printed, true));
        System.setErr(new PrintStream(errors, true));
    }

    @After
    public void tearDown() {
        System.setOut(standardOutput);
        System.setErr(standardError);
    }

    @Test
    public void testDefaultOutputIsNextToTheSource() {
        assertEquals(0, commandLine.run("dir/program.asm"));
        assertEquals(List.of(Path.of("dir/program.asm") + " -> " + Path.of("dir/program.hex")), compilations);
    }

    @Test
    public void testOptions() {
        assertEquals(0, commandLine.run("-O", "out.hex", "--level", "2", "program.asm"));
        assertEquals(List.of("program.asm -> out.hex"), compilations);
        assertEquals(List.of("2"), levels);
    }

    @Test
    public void testFailedCompilation() {
        assertEquals(1, commandLine.run("wrong.asm"));
        assertTrue(errors.toString(), errors.toString().contains("It is wrong"));
    }

    @Test
    public void testInvalidArguments() {
        assertEquals(1, commandLine.run());
        assertEquals(1, commandLine.run("--level"));
        assertEquals(1, commandLine.run("a\0.asm"));

        List<String> lines = List.of(errors.toString().split("\\R"));
        assertEquals("Error: expected input file name", lines.get(0));
        assertEquals("Error: expected level", lines.get(1));
        assertTrue(lines.get(2), lines.get(2).startsWith("Error: invalid path: a"));
        assertEquals(List.of(), compilations);
    }

    @Test
    public void testHelpAndVersionDoNotCompile() {
        assertEquals(0, commandLine.run("--version", "program.asm"));
        assertEquals("1.0.0", printed.toString().trim());

        assertEquals(0, commandLine.run("--help"));
        assertTrue(printed.toString(), printed.toString().contains("--level"));
        assertEquals(List.of(), compilations);
    }

    private class TestCompiler extends AbstractCompiler {
        private final PluginDescriptor descriptor = PluginDescriptor.parse(
                "type: compiler\npluginClass: a.Compiler\ntitle: Test compiler\nversion: 1.0.0\n", "test");

        TestCompiler() {
            super(0L, new CommandLineApplication(), CommandLineApplication.NO_SETTINGS);
        }

        @Override
        protected void compileInternal(Path source, Path output) {
            compilations.add(source + " -> " + output);
            if (source.toString().equals("wrong.asm")) {
                throw new CompileException("It is wrong", new SourceCodePosition(source, 1, 0));
            }
        }

        @Override
        public PluginDescriptor getDescriptor() {
            return descriptor;
        }

        @Override
        public List<FileType> getSourceFileTypes() {
            return List.of(new FileType("Assembler source", "asm"));
        }

        @Override
        public List<FileType> getOutputFileTypes() {
            return List.of(new FileType("Intel HEX", "hex"));
        }

        @Override
        public LexicalAnalyzer createLexer() {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isAutomationSupported() {
            return true;
        }

        @Override
        public void initialize() {
        }

        @Override
        public void reset() {
        }

        @Override
        public void destroy() {
        }
    }
}
