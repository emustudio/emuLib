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
        byte[] byteCode = {0};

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
            if (outputContext != null) byteCode[0] = (byte) readSource(input).charAt(0);
            if (reportsFailure) error("bad source");
            if (toThrow != null) throw toThrow;
            return new CompiledProgram(new CompiledProgram.ByteCode(4, byteCode), OptionalInt.of(4), List.of(),
                    sourceTexts(), getSourcePositionColumnUnit(),
                    List.of(new CompiledProgram.Artifact(output, getOutputFileTypes().get(0))));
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
    private final AbstractCompilerContext context = new AbstractCompilerContext() {
        @Override
        public String getName() {
            return "Test compiler output";
        }
    };
    private final List<String> events = new ArrayList<>();

    {
        compiler.addCompilerListener(new CompilerListener() {
            @Override
            public void onStart() {
                assertTrue(context.getLatestProgram().isEmpty());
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
        compiler.outputContext = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> notifications = new ArrayList<>();
        List<CompiledProgram> loaded = new ArrayList<>();
        context.addBuildListener(program -> {
            notifications.add(program);
            return Optional.of(() -> loaded.add(program));
        });
        assertEquals(Compiler.BuildOutcome.SUCCESS, compiler.compile(source, Optional.empty()));
        CompiledProgram program = context.getLatestProgram().orElseThrow();
        CompilerContext.LoadAction offer = context.getLoadActions(program).get(0);

        compiler.reportsFailure = true;
        Files.writeString(source, "B");

        assertEquals(Compiler.BuildOutcome.FAILURE, compiler.compile(source, Optional.empty()));
        assertTrue(context.getLatestProgram().isEmpty());
        assertTrue(context.getLoadActions(program).isEmpty());
        assertEquals(List.of(program), notifications);
        assertTrue(loaded.isEmpty());

        offer.load();

        assertEquals(List.of(program), loaded);
        CompiledProgram.ByteCode code = (CompiledProgram.ByteCode) program.getPayload();
        assertArrayEquals(new byte[] {'A'}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
    }

    @Test
    public void successfulBuildIsPublishedBeforeEveryActiveSubscriberIsNotified() throws IOException {
        compiler.outputContext = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> snapshotsSeen = new ArrayList<>();
        CompilerContext.BuildListener removed = program -> Optional.of(() -> { });
        context.addBuildListener(removed);
        context.removeBuildListener(removed);
        context.addBuildListener(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            throw new IOError(new IOException("Subscriber unavailable"));
        });
        List<CompiledProgram> received = new ArrayList<>();
        CompilerContext.LoadAction offer = () -> { };
        context.addBuildListener(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            received.add(program);
            return Optional.of(offer);
        });

        assertEquals(Compiler.BuildOutcome.SUCCESS, compiler.compile(source, Optional.empty()));
        CompiledProgram published = context.getLatestProgram().orElseThrow();
        assertEquals(List.of(published, published), snapshotsSeen);
        assertEquals(List.of(published), received);
        assertEquals(List.of(offer), context.getLoadActions(published));
    }

    @Test
    public void aListenerCanClearTheProgramWhileOffersAreBeingCollected() throws IOException {
        compiler.outputContext = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> received = new ArrayList<>();
        context.addBuildListener(program -> {
            received.add(program);
            context.clearProgram();
            return Optional.of(() -> { });
        });

        assertEquals(Compiler.BuildOutcome.SUCCESS, compiler.compile(source, Optional.empty()));

        assertEquals(1, received.size());
        assertTrue(context.getLatestProgram().isEmpty());
        assertTrue(context.getLoadActions(received.get(0)).isEmpty());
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
