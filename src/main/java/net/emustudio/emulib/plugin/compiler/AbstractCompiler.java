/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.plugin.AbstractPlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Base class of a compiler plugin. It implements everything around the compilation: listeners, messages, publishing of the
 * program and annotations. A compiler implements {@link #compileInternal(Path, Path)}:
 * <pre>{@code
 * protected void compileInternal(Path source, Path output) throws IOException {
 *     Program program = parse(source);           // reports syntax errors
 *     if (hasErrors()) {
 *         return;
 *     }
 *     IntelHEX hex = generate(program);          // reports other errors, calls annotate(...)
 *     if (!hasErrors()) {
 *         hex.generate(output);
 *         publish(context, new CompiledProgram<>(new ByteCode(hex.getCode()), output, OptionalInt.of(start)));
 *     }
 * }
 * }</pre>
 */
public abstract class AbstractCompiler extends AbstractPlugin implements Compiler {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractCompiler.class);

    private final List<CompilerListener> listeners = new CopyOnWriteArrayList<>();
    private final Set<DefaultCompilerContext<?>> contextsWithProgram = new HashSet<>();
    private Compilation compilation;

    /**
     * Creates the compiler.
     *
     * @param pluginId       ID of the plugin
     * @param applicationApi services of emuStudio
     * @param settings       settings of the plugin
     */
    protected AbstractCompiler(long pluginId, ApplicationApi applicationApi, PluginSettings settings) {
        super(pluginId, applicationApi, settings);
    }

    /**
     * Compiles a source file. The compilation fails if this method reports at least one error, or if it throws an exception,
     * which is then reported as an error.
     *
     * @param source source file
     * @param output output file, which has one of the extensions of {@link #getOutputFileTypes()}
     * @throws CompileException if the source code has an error after which the compiler cannot go on
     * @throws IOException      if a file cannot be read or written
     */
    protected abstract void compileInternal(Path source, Path output) throws IOException;

    @Override
    public final synchronized boolean compile(Path source, Path output, List<Path> searchFolders) {
        if (compilation != null) {
            throw new IllegalStateException("A listener must not start another compilation");
        }
        Compilation current = new Compilation(new IncludeResolver(searchFolders));
        compilation = current;
        try {
            notifyListeners(CompilerListener::onStart);
            info(getDescriptor().getTitle() + ", version " + getDescriptor().getVersion());
            attempt(() -> compileFile(source, output));
            finish(current);
        } finally {
            compilation = null;
        }
        notifyListeners(listener -> listener.onFinish(!current.failed));
        return !current.failed;
    }

    @Override
    public final void addCompilerListener(CompilerListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeCompilerListener(CompilerListener listener) {
        listeners.remove(listener);
    }

    /**
     * Makes the compiled program available in a context. Other plugins see it only after the compilation succeeds.
     *
     * @param context context of this compiler
     * @param program compiled program
     * @param <P>     type of the payload
     */
    protected final <P> void publish(DefaultCompilerContext<P> context, CompiledProgram<P> program) {
        Objects.requireNonNull(context);
        Objects.requireNonNull(program);
        Compilation current = getCompilation();
        current.publications.add(() -> context.setCompiledProgram(program));
        current.contexts.add(context);
    }

    /**
     * Adds an annotation of the compiled program. It replaces annotations of the previous program only after the compilation
     * succeeds.
     *
     * @param start  first address
     * @param end    address after the last one
     * @param kind   kind, usually {@link Annotations.Kind#LABEL} or {@link Annotations.Kind#SOURCE}
     * @param text   text
     * @param source position in the source file, or null if there is none
     * @throws IllegalArgumentException if {@code start} is negative, or {@code end} is not greater than {@code start}
     */
    protected final void annotate(int start, int end, Annotations.Kind kind, String text, SourceCodePosition source) {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(text);
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("Invalid address range of an annotation: from " + start + " to " + end);
        }
        getCompilation().annotations.add(annotations -> annotations.add(start, end, kind, text, source));
    }

    /**
     * Tells whether the current compilation has already failed.
     *
     * @return true if an error was reported
     */
    protected final boolean hasErrors() {
        return getCompilation().failed;
    }

    /**
     * Returns the finder of included files of the current compilation. It searches the folders given to
     * {@link #compile(Path, Path, List)}.
     *
     * @return finder of included files
     */
    protected final IncludeResolver getIncludeResolver() {
        return getCompilation().includes;
    }

    /**
     * Reports a message to the user.
     *
     * @param message message
     */
    protected final void report(CompilerMessage message) {
        if (message.getType() == CompilerMessage.Type.ERROR) {
            getCompilation().failed = true;
        }
        notifyListeners(listener -> listener.onMessage(message));
    }

    /**
     * Reports an error in the source code. The compilation fails, but it can go on and find other errors.
     *
     * @param message  message
     * @param position position in the source code, or null if there is none
     */
    protected final void error(String message, SourceCodePosition position) {
        report(new CompilerMessage(CompilerMessage.Type.ERROR, message, position));
    }

    /**
     * Reports a warning.
     *
     * @param message  message
     * @param position position in the source code, or null if there is none
     */
    protected final void warning(String message, SourceCodePosition position) {
        report(new CompilerMessage(CompilerMessage.Type.WARNING, message, position));
    }

    /**
     * Reports an information.
     *
     * @param message message
     */
    protected final void info(String message) {
        report(new CompilerMessage(CompilerMessage.Type.INFO, message, null));
    }

    private void compileFile(Path source, Path output) throws IOException {
        if (getOutputFileTypes().stream().noneMatch(type -> type.matches(output))) {
            error("Unknown type of the output file: " + output, null);
            return;
        }
        compileInternal(source, output);
    }

    // Does a part of a compilation. Its failure is an error of the compilation.
    private void attempt(Action action) {
        try {
            action.run();
        } catch (CompileException e) {
            error(e.getMessage(), e.getPosition().orElse(null));
        } catch (IOException e) {
            LOGGER.debug("Compilation failed", e);
            error("Compilation failed: " + e, null);
        } catch (Throwable e) {
            // For example, recursive parsers overflow the stack if expressions are nested too deeply. The compilation must
            // always finish, because listeners wait for it.
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            LOGGER.error("Unexpected error of the compiler", e);
            error("Unexpected error of the compiler: " + e, null);
        }
    }

    // Replaces the result of the previous compilation. If the new result cannot be published, the compilation fails and
    // leaves nothing behind.
    private void finish(Compilation current) {
        attempt(this::removeResult);
        if (current.failed) {
            return;
        }
        attempt(() -> publishResult(current));
        if (current.failed) {
            attempt(this::removeResult);
        }
    }

    private void removeResult() {
        contextsWithProgram.forEach(context -> context.setCompiledProgram(null));
        contextsWithProgram.clear();
        applicationApi.getAnnotations().removeAll();
    }

    private void publishResult(Compilation current) {
        Annotations annotations = applicationApi.getAnnotations();
        contextsWithProgram.addAll(current.contexts);
        current.annotations.forEach(annotation -> annotation.accept(annotations));
        current.publications.forEach(Runnable::run);
    }

    private Compilation getCompilation() {
        if (compilation == null) {
            throw new IllegalStateException("The compiler is not compiling");
        }
        return compilation;
    }

    private void notifyListeners(Consumer<CompilerListener> notification) {
        for (CompilerListener listener : listeners) {
            try {
                notification.accept(listener);
            } catch (Throwable e) { // the compilation must finish, and other listeners must learn about it
                LOGGER.error("Compiler listener failed", e);
            }
        }
    }

    private interface Action {
        void run() throws IOException;
    }

    private static final class Compilation {
        private final List<Consumer<Annotations>> annotations = new ArrayList<>();
        private final List<Runnable> publications = new ArrayList<>();
        private final Set<DefaultCompilerContext<?>> contexts = new HashSet<>();
        private final IncludeResolver includes;
        private boolean failed;

        private Compilation(IncludeResolver includes) {
            this.includes = includes;
        }
    }
}
