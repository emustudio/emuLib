/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.InMemoryPluginSettings;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.plugin.compiler.payload.ByteCode;
import net.emustudio.emulib.plugin.compiler.payload.Artifact;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.easymock.EasyMock.createNiceMock;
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
            if (publication != null) {
                byteCode[0] = (byte) readSource(input).charAt(0);
                publishProgram(publication, new CompiledProgram<>(new ByteCode(4, byteCode), OptionalInt.of(4), List.of(),
                        sourceTexts(),
                        List.of(new Artifact(output, getOutputFileTypes().get(0)))));
            }
            if (toThrow != null) throw toThrow;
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

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private final TestCompiler compiler = new TestCompiler(0, createNiceMock(ApplicationApi.class), new InMemoryPluginSettings(PluginDescriptor.forClass(TestCompiler.class)));
    private final AbstractCompilerContext<ByteCode> context = new AbstractCompilerContext<>() {
        @Override
        public Class<ByteCode> getPayloadClass() {
            return ByteCode.class;
        }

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

        compiler.compile(input, Optional.empty());

        assertEquals(Path.of("dir/program.hex"), compiler.selectedOutput);
        assertTrue(context.getCompiledProgram().isEmpty());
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
        SourceCodePosition position = SourceCodePosition.of(1, 2, "f.asm");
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
    public void publicationStoresTheBuildWithoutConsultingNamedTargets() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        List<CompiledProgram<ByteCode>> checked = new ArrayList<>();
        List<CompiledProgram<ByteCode>> loaded = new ArrayList<>();
        var memory = loader(checked::add, loaded::add);
        var disk = loader(checked::add, loaded::add);
        context.addCompiledProgramListener("memory", memory);
        context.addCompiledProgramListener("disk", disk);

        compiler.compile(source, Optional.empty());

        CompiledProgram<ByteCode> program = context.getCompiledProgram().orElseThrow();
        assertArrayEquals(new byte[] {'A'}, program.getPayload().getBlocks().get(0).getData());
        assertEquals("A", program.getSourceTexts().get(source));
        assertEquals(List.of("memory", "disk"), new ArrayList<>(context.getCompiledProgramListeners().values()));
        assertTrue(checked.isEmpty());
        assertTrue(loaded.isEmpty());

        context.removeCompiledProgramListener(memory);
        assertEquals(Map.of(disk, "disk"), context.getCompiledProgramListeners());
    }

    @Test
    public void failedBuildClearsPreviousProgram() throws IOException {
        compiler.publication = context;
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");
        compiler.compile(source, Optional.empty());
        CompiledProgram<ByteCode> previous = context.getCompiledProgram().orElseThrow();
        compiler.reportsFailure = true;

        assertThrows(CompileException.class, () -> compiler.compile(source, Optional.empty()));

        assertTrue(context.getCompiledProgram().isEmpty());
        assertArrayEquals(new byte[] {'A'}, previous.getPayload().getBlocks().get(0).getData());
    }

    @Test
    public void failureAfterPublishingClearsTheNewPublication() throws IOException {
        compiler.publication = context;
        compiler.toThrow = new IOException("Build could not finish");
        Path source = Files.writeString(temp.newFile("program.asm").toPath(), "A");

        assertThrows(CompileException.class, () -> compiler.compile(source, Optional.empty()));

        assertTrue(context.getCompiledProgram().isEmpty());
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
        TestCompiler other = new TestCompiler(0, createNiceMock(ApplicationApi.class), new InMemoryPluginSettings(PluginDescriptor.forClass(TestCompiler.class)));
        CompilerListener listener = m -> events.add("message");
        other.addCompilerListener(listener);
        other.removeCompilerListener(listener);
        other.compile(Path.of("program.asm"), Optional.empty());
        assertEquals(List.of(), events);
    }

}
