/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.ContextNotFoundException;
import net.emustudio.emulib.application.ContextPool;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.application.settings.PluginSettings;
import org.junit.Before;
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
import java.util.function.Consumer;

import static org.easymock.EasyMock.createMock;
import static org.easymock.EasyMock.expect;
import static org.easymock.EasyMock.replay;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AbstractCompilerTest {

    static class TestCompiler extends AbstractCompiler {
        Exception toThrow;
        boolean reportsFailure;
        boolean readInput;
        byte[] byteCode = {0};

        TestCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
            super(pluginID, applicationApi, settings);
        }

        @Override
        protected CompiledProgram compile(Path input, Path output) throws Exception {
            warning("warn");
            if (readInput) byteCode[0] = (byte) readSource(input).charAt(0);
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

    private final ContextPool pool = createMock(ContextPool.class);
    private final ApplicationApi api = createMock(ApplicationApi.class);
    private final TestCompiler compiler = new TestCompiler(0, api, PluginSettings.UNAVAILABLE);
    private CompilerContext registeredContext;
    private final AbstractCompilerContext context = new AbstractCompilerContext() {
        @Override
        public String getName() {
            return "Test compiler output";
        }
    };
    private final List<String> events = new ArrayList<>();

    @Before
    public void setUp() throws ContextNotFoundException {
        expect(api.getContextPool()).andReturn(pool).anyTimes();
        expect(pool.get(0L, CompilerContext.class)).andAnswer(() -> Optional.ofNullable(registeredContext)
                .orElseThrow(() -> new ContextNotFoundException("No compiler context"))).anyTimes();
        replay(api, pool);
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
    public void compilerWithoutAContextReturnsTheProgramWithItsDefaultOutputPath() {
        Path input = Path.of("dir/program.asm");

        CompiledProgram program = compiler.compile(input, Optional.empty());

        assertEquals(Path.of("dir/program.hex"), program.getArtifacts().get(0).getPath());
        assertEquals(OptionalInt.of(4), program.getEntryPoint());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "finish"), events);
    }

    @Test
    public void explicitOutputPathIsReturnedWithTheProgram() {
        Path output = Path.of("out.bin");

        CompiledProgram program = compiler.compile(Path.of("program.asm"), Optional.of(output));

        assertEquals(output, program.getArtifacts().get(0).getPath());
    }

    @Test
    public void sourceErrorIsThrownAndReportedOnceWithItsPosition() {
        SourceCodePosition position = new SourceCodePosition(1, 2, "f.asm");
        CompileException sourceError = new CompileException(position, "bad");
        compiler.toThrow = sourceError;

        CompileException thrown = assertThrows(CompileException.class,
                () -> compiler.compile(Path.of("program.asm"), Optional.empty()));

        assertSame(sourceError, thrown);
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "ERROR:" + position + " bad", "finish"),
                events);
    }

    @Test
    public void otherExceptionsBecomePositionlessCompileErrors() {
        IOException cause = new IOException("io");
        compiler.toThrow = cause;

        CompileException thrown = assertThrows(CompileException.class,
                () -> compiler.compile(Path.of("program.asm"), Optional.empty()));

        assertSame(cause, thrown.getCause());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn",
                "ERROR:Compilation error: java.io.IOException: io", "finish"), events);
    }

    @Test
    public void unsuccessfulBuildClearsPreviousProgramBeforeDiagnosticsBegin() throws IOException {
        registeredContext = context;
        compiler.readInput = true;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> notifications = new ArrayList<>();
        List<CompiledProgram> loaded = new ArrayList<>();
        context.addBuildListener(loader(notifications::add, loaded::add));
        CompiledProgram program = compiler.compile(source, Optional.empty());
        assertSame(program, context.getLatestProgram().orElseThrow());
        assertTrue(context.canLoadProgram(program));
        events.clear();
        compiler.reportsFailure = true;
        Files.writeString(source, "B");

        assertThrows(CompileException.class, () -> compiler.compile(source, Optional.empty()));

        assertTrue(context.getLatestProgram().isEmpty());
        assertFalse(context.canLoadProgram(program));
        assertEquals(List.of(program), notifications);
        assertTrue(loaded.isEmpty());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "ERROR:bad source", "finish"), events);

        context.loadProgram(program);

        assertEquals(List.of(program), loaded);
        CompiledProgram.ByteCode code = (CompiledProgram.ByteCode) program.getPayload();
        assertArrayEquals(new byte[] {'A'}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
    }

    @Test
    public void successfulBuildIsPublishedBeforeEveryActiveSubscriberIsNotified() throws IOException {
        registeredContext = context;
        compiler.readInput = true;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> snapshotsSeen = new ArrayList<>();
        List<CompiledProgram> received = new ArrayList<>();
        CompilerContext.BuildListener removed = received::add;
        context.addBuildListener(removed);
        context.removeBuildListener(removed);
        context.addBuildListener(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            throw new IOError(new IOException("Subscriber unavailable"));
        });
        context.addBuildListener(loader(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            received.add(program);
        }, program -> { }));

        CompiledProgram compiled = compiler.compile(source, Optional.empty());

        assertSame(compiled, context.getLatestProgram().orElseThrow());
        assertEquals(List.of(compiled, compiled), snapshotsSeen);
        assertEquals(List.of(compiled), received);
        assertTrue(context.canLoadProgram(compiled));
    }

    @Test
    public void aListenerCanClearTheProgramWhileTheLoadTargetIsBeingResolved() throws IOException {
        registeredContext = context;
        compiler.readInput = true;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram> received = new ArrayList<>();
        context.addBuildListener(loader(program -> {
            received.add(program);
            context.clearProgram();
        }, program -> { }));

        CompiledProgram compiled = compiler.compile(source, Optional.empty());

        assertEquals(List.of(compiled), received);
        assertTrue(context.getLatestProgram().isEmpty());
        assertFalse(context.canLoadProgram(compiled));
        assertThrows(IllegalStateException.class, () -> context.loadProgram(compiled));
    }

    private static CompilerContext.BuildListener loader(Consumer<CompiledProgram> onBuild, Consumer<CompiledProgram> onLoad) {
        return new CompilerContext.BuildListener() {
            @Override
            public void onBuild(CompiledProgram program) {
                onBuild.accept(program);
            }

            @Override
            public boolean canLoadProgram(CompiledProgram program) {
                return true;
            }

            @Override
            public void loadProgram(CompiledProgram program) {
                onLoad.accept(program);
            }
        };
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
