/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.ContextNotFoundException;
import net.emustudio.emulib.application.ContextPool;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.application.settings.PluginSettings;
import net.emustudio.emulib.plugin.compiler.CompiledProgram.ByteCode;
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
import java.util.function.Predicate;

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

    static class TestCompiler extends AbstractCompiler<ByteCode> {
        Exception toThrow;
        boolean reportsFailure;
        boolean readInput;
        byte[] byteCode = {0};

        TestCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
            super(pluginID, applicationApi, settings, ByteCode.class);
        }

        @Override
        protected CompiledProgram<ByteCode> compile(Path input, Path output) throws Exception {
            warning("warn");
            if (readInput) byteCode[0] = (byte) readSource(input).charAt(0);
            if (reportsFailure) error("bad source");
            if (toThrow != null) throw toThrow;
            return new CompiledProgram<>(new CompiledProgram.ByteCode(4, byteCode), OptionalInt.of(4), List.of(),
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
    private CompilerContext<ByteCode> registeredContext;
    private final AbstractCompilerContext<ByteCode> context = new AbstractCompilerContext<>(ByteCode.class) {
        @Override
        public String getName() {
            return "Test compiler output";
        }
    };
    private final List<String> events = new ArrayList<>();

    @Before
    public void setUp() throws ContextNotFoundException {
        expect(api.getContextPool()).andReturn(pool).anyTimes();
        expect(pool.getCompiler(0L, ByteCode.class)).andAnswer(() -> Optional.ofNullable(registeredContext)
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

        CompiledProgram<ByteCode> program = compiler.compile(input, Optional.empty());

        assertEquals(Path.of("dir/program.hex"), program.getArtifacts().get(0).getPath());
        assertEquals(OptionalInt.of(4), program.getEntryPoint());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "finish"), events);
    }

    @Test
    public void explicitOutputPathIsReturnedWithTheProgram() {
        Path output = Path.of("out.bin");

        CompiledProgram<ByteCode> program = compiler.compile(Path.of("program.asm"), Optional.of(output));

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
        List<CompiledProgram<ByteCode>> loadOffers = new ArrayList<>();
        List<CompiledProgram<ByteCode>> loaded = new ArrayList<>();
        context.addCompiledProgramListener(loader(loadOffers::add, loaded::add));
        CompiledProgram<ByteCode> program = compiler.compile(source, Optional.empty());
        assertSame(program, context.getLatestProgram().orElseThrow());
        assertTrue(context.canLoadProgram(program));
        events.clear();
        compiler.reportsFailure = true;
        Files.writeString(source, "B");

        assertThrows(CompileException.class, () -> compiler.compile(source, Optional.empty()));

        assertTrue(context.getLatestProgram().isEmpty());
        assertFalse(context.canLoadProgram(program));
        assertEquals(List.of(program), loadOffers);
        assertTrue(loaded.isEmpty());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "ERROR:bad source", "finish"), events);

        context.loadProgram(program);

        assertEquals(List.of(program), loaded);
        ByteCode code = program.getPayload();
        assertArrayEquals(new byte[] {'A'}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
    }

    @Test
    public void publishesTheBuildBeforeSelectingALoadListener() throws IOException {
        registeredContext = context;
        compiler.readInput = true;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> snapshotsSeen = new ArrayList<>();
        List<CompiledProgram<ByteCode>> removedListenerOffers = new ArrayList<>();
        CompilerContext.CompiledProgramListener<ByteCode> removed = loader(removedListenerOffers::add, program -> { });
        context.addCompiledProgramListener(removed);
        context.removeCompiledProgramListener(removed);
        context.addCompiledProgramListener(loader(program -> {
            snapshotsSeen.add(context.getLatestProgram().orElseThrow());
            throw new IOError(new IOException("Subscriber unavailable"));
        }, program -> { }));
        context.addCompiledProgramListener(loader(program ->
                snapshotsSeen.add(context.getLatestProgram().orElseThrow()), program -> { }));

        CompiledProgram<ByteCode> compiled = compiler.compile(source, Optional.empty());

        assertSame(compiled, context.getLatestProgram().orElseThrow());
        assertEquals(List.of(compiled, compiled), snapshotsSeen);
        assertTrue(removedListenerOffers.isEmpty());
        assertTrue(context.canLoadProgram(compiled));
    }

    @Test
    public void aListenerCanClearTheProgramWhileTheLoadTargetIsBeingResolved() throws IOException {
        registeredContext = context;
        compiler.readInput = true;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> received = new ArrayList<>();
        context.addCompiledProgramListener(loader(program -> {
            received.add(program);
            context.clearProgram();
            return true;
        }, program -> { }));

        CompiledProgram<ByteCode> compiled = compiler.compile(source, Optional.empty());

        assertEquals(List.of(compiled), received);
        assertTrue(context.getLatestProgram().isEmpty());
        assertFalse(context.canLoadProgram(compiled));
        assertThrows(IllegalStateException.class, () -> context.loadProgram(compiled));
    }

    private static CompilerContext.CompiledProgramListener<ByteCode> loader(
            Predicate<CompiledProgram<ByteCode>> canLoad, Consumer<CompiledProgram<ByteCode>> onLoad) {
        return new CompilerContext.CompiledProgramListener<>() {
            @Override
            public boolean canLoadProgram(CompiledProgram<ByteCode> program) {
                return canLoad.test(program);
            }

            @Override
            public void loadProgram(CompiledProgram<ByteCode> program) {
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

}
