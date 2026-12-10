/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.application.settings.PluginSettings;
import net.emustudio.emulib.plugin.compiler.payload.ByteCode;
import net.emustudio.emulib.plugin.compiler.payload.Artifact;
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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AbstractCompilerTest {

    static class TestCompiler extends AbstractCompiler {
        Exception toThrow;
        boolean reportsFailure;
        Path selectedOutput;
        AbstractCompilerContext<ByteCode> publication;
        byte[] byteCode = {0};

        TestCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
            super(pluginID, applicationApi, settings);
        }

        @Override
        protected void compile(Path input, Path output) throws Exception {
            selectedOutput = output;
            warning("warn");
            if (reportsFailure) {
                error("bad source");
                return;
            }
            if (toThrow != null) throw toThrow;
            if (publication != null) {
                byteCode[0] = (byte) readSource(input).charAt(0);
                publishProgram(publication, new CompiledProgram<>(new ByteCode(4, byteCode), OptionalInt.of(4), List.of(),
                        sourceTexts(), getSourcePositionColumnUnit(),
                        List.of(new Artifact(output, getOutputFileTypes().get(0)))));
            }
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
    private final AbstractCompilerContext<ByteCode> context = new AbstractCompilerContext<>(ByteCode.class) {
        @Override
        public String getName() {
            return "Test compiler output";
        }
    };
    private final List<String> events = new ArrayList<>();

    @Before
    public void setUp() {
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
    public void compilerWithoutPublicationUsesItsDefaultOutputPath() {
        Path input = Path.of("dir/program.asm");
        List<CompiledProgram<ByteCode>> publications = new ArrayList<>();
        context.addPublicationListener((program, loadable) -> publications.add(program));

        compiler.compile(input, Optional.empty());

        assertEquals(Path.of("dir/program.hex"), compiler.selectedOutput);
        assertTrue(publications.isEmpty());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "finish"), events);
    }

    @Test
    public void compilerUsesAnExplicitOutputPath() {
        Path output = Path.of("out.bin");

        compiler.compile(Path.of("program.asm"), Optional.of(output));

        assertEquals(output, compiler.selectedOutput);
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
    public void unsuccessfulBuildDoesNotPublishAndKeepsPreviouslyAcceptedBuildLoadable() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> publications = new ArrayList<>();
        List<CompiledProgram<ByteCode>> loaded = new ArrayList<>();
        context.addPublicationListener((program, loadable) -> publications.add(program));
        context.addCompiledProgramListener(loader(program -> true, loaded::add));
        compiler.compile(source, Optional.empty());
        CompiledProgram<ByteCode> program = publications.get(0);
        events.clear();
        compiler.reportsFailure = true;
        Files.writeString(source, "B");

        assertThrows(CompileException.class, () -> compiler.compile(source, Optional.empty()));

        assertEquals(List.of(program), publications);
        assertTrue(loaded.isEmpty());
        assertEquals(List.of("start", "INFO:title, version 1.0", "WARNING:warn", "ERROR:bad source", "finish"), events);

        compiler.loadProgram(program);

        assertEquals(List.of(program), loaded);
        ByteCode code = program.getPayload();
        assertArrayEquals(new byte[] {'A'}, code.getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
    }

    @Test
    public void publishesTheBuildWithTheSelectedLoadTargetAvailable() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> removedListenerOffers = new ArrayList<>();
        List<CompiledProgram<ByteCode>> publications = new ArrayList<>();
        List<CompiledProgram<ByteCode>> loaded = new ArrayList<>();
        CompilerContext.CompiledProgramListener<ByteCode> removed = loader(removedListenerOffers::add, program -> { });
        context.addCompiledProgramListener(removed);
        context.removeCompiledProgramListener(removed);
        context.addCompiledProgramListener(loader(program -> {
            throw new IOError(new IOException("Subscriber unavailable"));
        }, program -> { }));
        context.addCompiledProgramListener(loader(program -> true, loaded::add));
        context.addPublicationListener((program, loadable) -> {
            publications.add(program);
            if (loadable) compiler.loadProgram(program);
        });

        compiler.compile(source, Optional.empty());

        assertEquals(1, publications.size());
        assertTrue(removedListenerOffers.isEmpty());
        assertEquals(publications, loaded);
        TestCompiler otherCompiler = new TestCompiler(1, ApplicationApi.UNAVAILABLE, PluginSettings.UNAVAILABLE);
        assertThrows(IllegalStateException.class, () -> otherCompiler.loadProgram(publications.get(0)));
    }

    @Test
    public void publishesTheBuildEvenWhenNoListenerAcceptsIt() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> publications = new ArrayList<>();
        List<Boolean> loadAvailability = new ArrayList<>();
        context.addPublicationListener((program, loadable) -> {
            publications.add(program);
            loadAvailability.add(loadable);
        });

        compiler.compile(source, Optional.empty());

        assertEquals(1, publications.size());
        assertEquals(List.of(false), loadAvailability);
        assertThrows(IllegalStateException.class, () -> compiler.loadProgram(publications.get(0)));
    }

    @Test
    public void removingAPublicationListenerStopsItFromReceivingAnotherBuild() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> publications = new ArrayList<>();
        Runnable unsubscribe = context.addPublicationListener((program, loadable) -> publications.add(program));
        compiler.compile(source, Optional.empty());
        CompiledProgram<ByteCode> first = publications.get(0);

        unsubscribe.run();
        compiler.compile(source, Optional.empty());

        assertEquals(List.of(first), publications);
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
