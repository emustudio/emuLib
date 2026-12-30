/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.InMemoryPluginSettings;
import net.emustudio.emulib.application.annotations.Annotation;
import net.emustudio.emulib.application.annotations.AnnotationListener;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.application.annotations.InMemoryAnnotations;
import net.emustudio.emulib.emulation.Unchecked;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.plugin.PluginDescriptor;
import org.easymock.EasyMock;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AbstractCompilerTest {
    private static final Path SOURCE = Path.of("program.asm");
    private static final Path OUTPUT = Path.of("program.hex");
    private static final SourceCodePosition POSITION = new SourceCodePosition(SOURCE, 3, 0);

    private final InMemoryAnnotations annotations = new InMemoryAnnotations(1);
    private final DefaultCompilerContext<String> context = new DefaultCompilerContext<>();
    private final List<String> events = new ArrayList<>();
    private TestCompiler compiler;

    @Before
    public void setUp() {
        ApplicationApi applicationApi = EasyMock.createNiceMock(ApplicationApi.class);
        EasyMock.expect(applicationApi.getAnnotations()).andReturn(annotations).anyTimes();
        EasyMock.replay(applicationApi);

        compiler = new TestCompiler(applicationApi);
        compiler.addCompilerListener(new RecordingListener());
    }

    @Test
    public void testSuccessfulCompilation() {
        compiler.compilation = (source, output) -> {
            assertEquals(SOURCE, source);
            compiler.annotate(0, 2, Annotations.Kind.SOURCE, "mov a, b", POSITION);
            compiler.publish(context, program("code", output));
            compiler.warning("Careful", POSITION);
            assertFalse(compiler.hasErrors());

            assertEquals(Optional.empty(), context.getCompiledProgram());
            assertEquals(List.of(), annotations.getAll());
        };

        assertTrue(compiler.compile(SOURCE, OUTPUT));

        assertEquals(List.of("start", "INFO Test compiler, version 1.0.0", "WARNING program.asm:3:1: Careful",
                "finish true"), events);
        CompiledProgram<String> program = context.getCompiledProgram().orElseThrow();
        assertEquals("code", program.getPayload());
        assertEquals(OUTPUT, program.getOutputFile());
        assertEquals(OptionalInt.of(1), program.getEntryPoint());

        Annotation annotation = annotations.getAll().get(0);
        assertEquals("mov a, b", annotation.getText());
        assertEquals(Optional.of(POSITION), annotation.getSource());
    }

    @Test
    public void testCompilationSearchesGivenFolders() {
        Path library = Path.of("stdlib").toAbsolutePath();
        List<List<Path>> folders = new ArrayList<>();
        compiler.compilation = (source, output) -> folders.add(compiler.getIncludeResolver().getSearchFolders());

        compiler.compile(SOURCE, OUTPUT, List.of(library));
        compiler.compile(SOURCE, OUTPUT);

        assertEquals(List.of(List.of(library), List.of()), folders);
    }

    @Test
    public void testProgramAndAnnotationsAreVisibleInOnFinish() {
        compiler.compilation = this::compileSuccessfully;
        compiler.addCompilerListener(new RecordingListener() {
            @Override
            public void onFinish(boolean successful) {
                events.add("program " + context.getCompiledProgram().isPresent() + ", annotations "
                        + annotations.getAll().size());
            }
        });

        compiler.compile(SOURCE, OUTPUT);

        assertTrue(events.toString(), events.contains("program true, annotations 1"));
    }

    @Test
    public void testNextCompilationReplacesTheProgramAndAnnotations() {
        annotations.add(Annotation.ofUser(0, 1, Annotations.Kind.COMMENT, "note of the user"));
        compiler.compilation = this::compileSuccessfully;
        compiler.compile(SOURCE, OUTPUT);
        compiler.compilation = (source, output) -> {
            compiler.annotate(5, 6, Annotations.Kind.LABEL, "second", POSITION);
            compiler.publish(context, program("second", output));
        };

        compiler.compile(SOURCE, OUTPUT);

        assertEquals("second", context.getCompiledProgram().orElseThrow().getPayload());
        assertEquals(List.of("note of the user", "second"), annotationTexts());
    }

    @Test
    public void testFailedCompilationRemovesTheProgramAndAnnotations() {
        annotations.add(Annotation.ofUser(0, 1, Annotations.Kind.COMMENT, "note of the user"));
        compiler.compilation = this::compileSuccessfully;
        compiler.compile(SOURCE, OUTPUT);
        events.clear();
        compiler.compilation = (source, output) -> {
            compiler.error("First", POSITION);
            compiler.error("Second", null);
            assertTrue(compiler.hasErrors());
            compileSuccessfully(source, output);
        };

        assertFalse(compiler.compile(SOURCE, OUTPUT));

        assertEquals(List.of("start", "INFO Test compiler, version 1.0.0", "ERROR program.asm:3:1: First",
                "ERROR Second", "finish false"), events);
        assertEquals(Optional.empty(), context.getCompiledProgram());
        assertEquals(List.of("note of the user"), annotationTexts());
    }

    @Test
    public void testExceptionsAreErrors() {
        assertFails(new CompileException("Unknown symbol", POSITION), "ERROR program.asm:3:1: Unknown symbol");
        assertFails(new CompileException("Unknown symbol"), "ERROR Unknown symbol");
        assertFails(new IOException("disk"), "ERROR Compilation failed: java.io.IOException: disk");
        assertFails(new IllegalStateException("bug"),
                "ERROR Unexpected error of the compiler: java.lang.IllegalStateException: bug");
    }

    @Test
    public void testStackOverflowIsError() {
        compiler.compilation = (source, output) -> {
            throw new StackOverflowError();
        };

        assertFalse(compiler.compile(SOURCE, OUTPUT));
        assertEquals("finish false", events.get(events.size() - 1));
    }

    @Test
    public void testErrorsOfJavaAreErrors() {
        for (Error javaError : List.of(new NoClassDefFoundError("a/B"), new AssertionError("test"))) {
            events.clear();
            compiler.compilation = (source, output) -> {
                throw javaError;
            };

            assertFalse(compiler.compile(SOURCE, OUTPUT));

            assertEquals("finish false", events.get(events.size() - 1));
        }
    }

    @Test
    public void testAnnotationWithoutKindOrTextIsErrorOfTheCompilation() {
        compiler.compilation = (source, output) -> compiler.annotate(0, 1, null, "text", POSITION);
        assertFalse(compiler.compile(SOURCE, OUTPUT));

        compiler.compilation = (source, output) -> compiler.annotate(0, 1, Annotations.Kind.LABEL, null, POSITION);
        assertFalse(compiler.compile(SOURCE, OUTPUT));
    }

    @Test
    public void testResultWhichCannotBePublishedIsError() {
        compiler.compilation = this::compileSuccessfully;
        compiler.compile(SOURCE, OUTPUT);
        events.clear();
        AnnotationListener failing = new AnnotationListener() {
            @Override
            public void added(Annotation annotation) {
                throw new IllegalStateException("test");
            }

            @Override
            public void removed(Annotation annotation) {
            }
        };
        annotations.addListener(failing);

        assertFalse(compiler.compile(SOURCE, OUTPUT));

        assertEquals(List.of("start", "INFO Test compiler, version 1.0.0",
                "ERROR Unexpected error of the compiler: java.lang.IllegalStateException: test", "finish false"), events);
        assertEquals(Optional.empty(), context.getCompiledProgram());
        assertEquals(List.of(), annotationTexts());

        annotations.removeListener(failing);
        assertTrue(compiler.compile(SOURCE, OUTPUT));
        assertEquals(List.of("first"), annotationTexts());
    }

    @Test
    public void testOldAnnotationsAreRemovedEvenIfTheirListenerFails() {
        annotations.add(Annotation.ofUser(0, 1, Annotations.Kind.COMMENT, "note of the user"));
        compiler.compilation = (source, output) -> {
            compiler.annotate(0, 1, Annotations.Kind.LABEL, "first", POSITION);
            compiler.annotate(1, 2, Annotations.Kind.LABEL, "second", POSITION);
            compiler.publish(context, program("code", output));
        };
        compiler.compile(SOURCE, OUTPUT);
        events.clear();
        annotations.addListener(new AnnotationListener() {
            @Override
            public void added(Annotation annotation) {
            }

            @Override
            public void removed(Annotation annotation) {
                throw new IllegalStateException("test");
            }
        });

        assertFalse(compiler.compile(SOURCE, OUTPUT));

        assertEquals("finish false", events.get(events.size() - 1));
        assertEquals(Optional.empty(), context.getCompiledProgram());
        assertEquals(List.of("note of the user"), annotationTexts());
    }

    @Test
    public void testPublishingInNullContextDoesNotBreakNextCompilations() {
        compiler.compilation = (source, output) -> {
            compiler.annotate(0, 1, Annotations.Kind.LABEL, "first", POSITION);
            compiler.publish(null, program("code", output));
        };
        assertFalse(compiler.compile(SOURCE, OUTPUT));
        assertEquals(List.of(), annotationTexts());

        compiler.compilation = this::compileSuccessfully;
        assertTrue(compiler.compile(SOURCE, OUTPUT));
    }

    @Test
    public void testUnknownOutputFileType() {
        compiler.compilation = (source, output) -> events.add("compiled");

        assertFalse(compiler.compile(SOURCE, Path.of("program.asm")));

        assertEquals(List.of("start", "INFO Test compiler, version 1.0.0",
                "ERROR Unknown type of the output file: program.asm", "finish false"), events);
    }

    @Test
    public void testUndeclaredExceptionsAreErrors() {
        compiler.compilation = (source, output) -> Unchecked.sneakyThrow(new InterruptedException("test"));

        assertFalse(compiler.compile(SOURCE, OUTPUT));

        assertTrue("The thread stays interrupted", Thread.interrupted());
        assertEquals("finish false", events.get(events.size() - 1));
        assertTrue(events.get(events.size() - 2).startsWith("ERROR "));
    }

    @Test
    public void testFailingListenerDoesNotStopTheCompilation() {
        for (Throwable failure : List.of(new IllegalStateException("test"), new AssertionError("test"),
                new IOException("test"))) {
            compiler.compilation = this::compileSuccessfully;
            CompilerListener failing = new CompilerListener() {
                @Override
                public void onStart() {
                    Unchecked.sneakyThrow(failure);
                }

                @Override
                public void onMessage(CompilerMessage message) {
                    Unchecked.sneakyThrow(failure);
                }

                @Override
                public void onFinish(boolean successful) {
                    Unchecked.sneakyThrow(failure);
                }
            };
            CompilerListener last = new RecordingListener();
            events.clear();
            compiler.addCompilerListener(failing);
            compiler.addCompilerListener(last);

            assertTrue(compiler.compile(SOURCE, OUTPUT));

            assertEquals(List.of("start", "start"), events.subList(0, 2));
            assertEquals(List.of("finish true", "finish true"), events.subList(events.size() - 2, events.size()));
            compiler.removeCompilerListener(failing);
            compiler.removeCompilerListener(last);
        }
    }

    @Test
    public void testRemovedListenerIsNotCalled() {
        CompilerListener listener = new RecordingListener();
        compiler.addCompilerListener(listener);
        compiler.removeCompilerListener(listener);
        compiler.compilation = this::compileSuccessfully;

        compiler.compile(SOURCE, OUTPUT);

        assertEquals(1, events.stream().filter("start"::equals).count());
    }

    @Test
    public void testListenerCannotCompileDuringCompilationButCanAfterIt() {
        List<Object> results = new ArrayList<>();
        compiler.compilation = this::compileSuccessfully;
        compiler.addCompilerListener(new RecordingListener() {
            @Override
            public void onStart() {
                results.add(assertThrows(IllegalStateException.class, () -> compiler.compile(SOURCE, OUTPUT)));
            }

            @Override
            public void onFinish(boolean successful) {
                compiler.removeCompilerListener(this);
                results.add(compiler.compile(SOURCE, OUTPUT));
            }
        });

        assertTrue(compiler.compile(SOURCE, OUTPUT));

        assertEquals(2, results.size());
        assertEquals(true, results.get(1));
    }

    @Test
    public void testMethodsForCompilationCannotBeCalledOutOfIt() {
        assertThrows(IllegalStateException.class, () -> compiler.hasErrors());
        assertThrows(IllegalStateException.class, () -> compiler.publish(context, program("a", OUTPUT)));
        assertThrows(IllegalStateException.class,
                () -> compiler.annotate(0, 1, Annotations.Kind.LABEL, "a", POSITION));
    }

    @Test
    public void testInvalidAnnotationRange() {
        compiler.compilation = (source, output) -> {
            assertThrows(IllegalArgumentException.class,
                    () -> compiler.annotate(1, 1, Annotations.Kind.LABEL, "a", POSITION));
            assertThrows(IllegalArgumentException.class,
                    () -> compiler.annotate(-1, 1, Annotations.Kind.LABEL, "a", POSITION));
        };

        assertTrue(compiler.compile(SOURCE, OUTPUT));
    }

    private void compileSuccessfully(Path source, Path output) {
        compiler.annotate(0, 1, Annotations.Kind.LABEL, "first", POSITION);
        compiler.publish(context, program("first", output));
    }

    private void assertFails(Exception exception, String message) {
        events.clear();
        compiler.compilation = (source, output) -> {
            if (exception instanceof IOException) {
                throw (IOException) exception;
            }
            throw (RuntimeException) exception;
        };

        assertFalse(compiler.compile(SOURCE, OUTPUT));
        assertEquals(List.of("start", "INFO Test compiler, version 1.0.0", message, "finish false"), events);
    }

    private List<String> annotationTexts() {
        return annotations.getAll().stream().map(Annotation::getText).collect(Collectors.toList());
    }

    private static CompiledProgram<String> program(String code, Path output) {
        return new CompiledProgram<>(code, output, OptionalInt.of(1));
    }

    private class RecordingListener implements CompilerListener {
        @Override
        public void onStart() {
            events.add("start");
        }

        @Override
        public void onMessage(CompilerMessage message) {
            events.add(message.getType() + " " + message);
        }

        @Override
        public void onFinish(boolean successful) {
            events.add("finish " + successful);
        }
    }

    private interface Compilation {
        void compile(Path source, Path output) throws IOException;
    }

    private static class TestCompiler extends AbstractCompiler {
        private static final PluginDescriptor DESCRIPTOR = PluginDescriptor.parse(
                "type: compiler\npluginClass: a.Compiler\ntitle: Test compiler\nversion: 1.0.0\n", "test");

        private Compilation compilation;

        TestCompiler(ApplicationApi applicationApi) {
            super(1, applicationApi, new InMemoryPluginSettings(DESCRIPTOR));
        }

        @Override
        protected void compileInternal(Path source, Path output) throws IOException {
            compilation.compile(source, output);
        }

        @Override
        public PluginDescriptor getDescriptor() {
            return DESCRIPTOR;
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
