/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.application.settings.PluginSettings;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOError;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AbstractCompilerTest {

    static class TestCompiler extends AbstractCompiler {
        Exception toThrow;
        Path output;
        boolean reportsFailure;
        AbstractCompilerContext outputContext;

        TestCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
            super(pluginID, applicationApi, settings);
        }

        @Override
        protected Optional<AbstractCompilerContext> compilerContext() {
            return Optional.ofNullable(outputContext);
        }

        @Override
        protected CompiledProgram compile(Path input, Path output) throws Exception {
            this.output = output;
            warning("warn");
            byte[] byteCode = {0};
            if (outputContext != null) byteCode[0] = (byte) readSource(input).charAt(0);
            CompiledProgram program = new CompiledProgram(new CompiledProgram.ByteCode(4, byteCode),
                    OptionalInt.of(4), List.of(), sourceTexts(), getSourcePositionColumnUnit(),
                    List.of(new CompiledProgram.Artifact(output, getOutputFileTypes().get(0))));
            byteCode[0] = 0;
            if (reportsFailure) error("bad source");
            if (toThrow != null) throw toThrow;
            return program;
        }

        @Override
        public LexicalAnalyzer createLexer() {
            return null;
        }

        @Override
        public List<FileType> getSourceFileTypes() {
            return List.of(new FileType("Assembler", "asm"));
        }

        @Override
        public List<FileType> getOutputFileTypes() {
            return List.of(new FileType("Intel HEX", "hex", "ihex"));
        }

    }

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private final TestCompiler compiler = new TestCompiler(0, ApplicationApi.UNAVAILABLE, PluginSettings.UNAVAILABLE);
    private final List<String> events = new ArrayList<>();

    {
        compiler.addCompilerListener(new CompilerListener() {
            @Override
            public void onStart() {
                events.add("start");
            }

            @Override
            public void onMessage(CompilerMessage message) {
                events.add(message.getType() + ":" + message.getFormattedMessage());
            }

            @Override
            public void onFinish() {
                events.add("finish");
            }
        });
    }

    @Test
    public void testSuccessfulWorkflowDerivesOutputPath() {
        Compiler.BuildOutcome outcome = compiler.compile(Path.of("dir/program.asm"), Optional.empty());

        assertEquals(Compiler.BuildOutcome.SUCCESS, outcome);
        assertEquals(Path.of("dir/program.hex"), compiler.output);
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "finish"), events);
    }

    @Test
    public void testGivenOutputPathIsUsed() {
        compiler.compile(Path.of("program.asm"), Optional.of(Path.of("out.bin")));
        assertEquals(Path.of("out.bin"), compiler.output);
    }

    @Test
    public void testCompileExceptionIsReportedWithPosition() {
        compiler.toThrow = new CompileException(new SourceCodePosition(1, 2, "f.asm"), "bad");
        compiler.compile(Path.of("program.asm"), Optional.empty());

        assertEquals("ERROR:" + new SourceCodePosition(1, 2, "f.asm") + " bad", events.get(3));
        assertEquals("finish", events.get(4));
    }

    @Test
    public void testOtherExceptionIsReportedAsError() {
        compiler.toThrow = new IOException("io");
        compiler.compile(Path.of("program.asm"), Optional.empty());

        assertEquals("ERROR:Compilation error: java.io.IOException: io", events.get(3));
    }

    @Test
    public void unsuccessfulBuildClearsPreviousProgramBeforeDiagnosticsBegin() throws IOException {
        AbstractCompilerContext context = outputContext();
        TestCompiler compiler = publishingCompiler(context);
        List<CompiledProgram> notifications = new ArrayList<>();
        List<CompiledProgram> loaded = new ArrayList<>();
        context.addBuildListener(program -> {
            notifications.add(program);
            return Optional.of(() -> loaded.add(program));
        });
        Path source = temp.newFile("program.asm").toPath();
        Files.writeString(source, "A");
        List<Boolean> emptyAtStart = new ArrayList<>();
        compiler.addCompilerListener(new CompilerListener() {
            @Override
            public void onStart() {
                emptyAtStart.add(context.getLatestProgram().isEmpty());
            }

            @Override
            public void onMessage(CompilerMessage message) { }
        });

        Compiler.BuildOutcome first = compiler.compile(source, Optional.empty());
        CompiledProgram program = context.getLatestProgram().orElseThrow();
        CompilerContext.LoadAction offer = context.getLoadActions(program).get(0);

        assertEquals(Compiler.BuildOutcome.SUCCESS, first);
        assertEquals(List.of(program), notifications);
        assertTrue(loaded.isEmpty());
        CompiledProgram.ByteCode code = (CompiledProgram.ByteCode) program.getPayload();
        assertArrayEquals(new byte[] {65}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));

        compiler.reportsFailure = true;
        Files.writeString(source, "B");

        Compiler.BuildOutcome second = compiler.compile(source, Optional.empty());

        assertEquals(Compiler.BuildOutcome.FAILURE, second);
        assertEquals(List.of(true, true), emptyAtStart);
        assertTrue(context.getLatestProgram().isEmpty());
        assertTrue(context.getLoadActions(program).isEmpty());
        assertEquals(List.of(program), notifications);

        offer.load();

        assertEquals(List.of(program), loaded);
        assertArrayEquals(new byte[] {65}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
    }

    @Test
    public void successfulBuildIsPublishedBeforeEveryActiveSubscriberIsNotified() throws IOException {
        AbstractCompilerContext context = outputContext();
        TestCompiler compiler = publishingCompiler(context);
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> snapshotsSeen = new ArrayList<>();
        List<CompiledProgram> callbackPrograms = new ArrayList<>();
        CompilerContext.BuildListener removed = program -> {
            callbackPrograms.add(program);
            return Optional.empty();
        };
        context.addBuildListener(removed);
        context.removeBuildListener(removed);
        context.addBuildListener(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            callbackPrograms.add(program);
            throw new IOError(new IOException("Subscriber unavailable"));
        });
        context.addBuildListener(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            callbackPrograms.add(program);
            return Optional.of(() -> { });
        });

        Compiler.BuildOutcome outcome = compiler.compile(source, Optional.empty());

        CompiledProgram published = context.getLatestProgram().orElseThrow();
        assertEquals(Compiler.BuildOutcome.SUCCESS, outcome);
        assertEquals(List.of(published, published), snapshotsSeen);
        assertEquals(List.of(published, published), callbackPrograms);
        assertEquals(1, context.getLoadActions(published).size());
    }

    private static AbstractCompilerContext outputContext() {
        return new AbstractCompilerContext() {
            @Override
            public String getName() {
                return "Test compiler output";
            }
        };
    }

    private static TestCompiler publishingCompiler(AbstractCompilerContext context) {
        TestCompiler compiler = new TestCompiler(15, ApplicationApi.UNAVAILABLE, PluginSettings.UNAVAILABLE);
        compiler.outputContext = context;
        return compiler;
    }

    @Test
    public void testRemovedListenerIsNotNotified() {
        TestCompiler other = new TestCompiler(0, ApplicationApi.UNAVAILABLE, PluginSettings.UNAVAILABLE);
        CompilerListener listener = m -> events.add("message");
        other.addCompilerListener(listener);
        other.removeCompilerListener(listener);
        other.compile(Path.of("program.asm"), Optional.empty());
        assertEquals(List.of(), events);
    }

    @Test
    public void testCommandLineReturnsErrorExitCodeWithoutInput() {
        assertEquals(1, AbstractCompiler.runCommandLine("test", new String[0], TestCompiler::new));
    }

    @Test
    public void testCommandLineReturnsErrorExitCodeOnCompileError() {
        assertEquals(1, AbstractCompiler.runCommandLine("test", new String[]{"nonexistent.asm"},
                (id, api, settings) -> {
                    TestCompiler c = new TestCompiler(id, api, settings);
                    c.toThrow = new IOException("io");
                    return c;
                }));
    }

    @Test
    public void testCommandLineSucceeds() {
        assertEquals(0, AbstractCompiler.runCommandLine("test", new String[]{"-o", "x.bin", "a.asm"}, TestCompiler::new));
    }
}
