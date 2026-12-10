/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.AbstractPlugin;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.ContextNotFoundException;
import net.emustudio.emulib.application.ContextPool;
import net.emustudio.emulib.application.settings.PluginSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Compiler base. Implements listeners and the compilation workflow:
 * <ol>
 *     <li>listeners are notified about the start; the descriptor's title and version are reported</li>
 *     <li>the output path is resolved using the preferred output file type</li>
 *     <li>{@link #compile(Path, Path)} is called; {@link CompileException} or any other exception is reported
 *     as an error</li>
 *     <li>listeners are notified about the finish</li>
 * </ol>
 *
 * @param <C> payload produced by this compiler
 */
public abstract class AbstractCompiler<C> extends AbstractPlugin implements Compiler {
    private final Class<C> payloadClass;
    private final Set<CompilerListener> listeners = new CopyOnWriteArraySet<>();
    private Build build;

    /**
     * Creates new instance.
     *
     * @param pluginID       plugin ID
     * @param applicationApi emuStudio API
     * @param settings       plugin custom settings
     * @param payloadClass   declared build payload class
     */
    public AbstractCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings,
                            Class<C> payloadClass) {
        super(pluginID, applicationApi, settings);
        this.payloadClass = Objects.requireNonNull(payloadClass);
    }

    /**
     * Compiles the input file into the output file.
     * <p>
     * Errors can be reported either by {@link #error(SourceCodePosition, String)} or by throwing an exception.
     *
     * @param input  input file path (source code)
     * @param output output file path
     * @return the compiled program to publish after a successful build
     * @throws Exception on compilation error
     */
    protected abstract CompiledProgram<C> compile(Path input, Path output) throws Exception;

    @Override
    public final synchronized CompiledProgram<C> compile(Path inputPath, Optional<Path> outputPath) {
        if (build != null) throw new IllegalStateException("A build is already in progress");
        AbstractCompilerContext<C> context = null;
        ContextPool pool = applicationApi.getContextPool();
        if (pool != null) {
            try {
                CompilerContext<C> registered = pool.getCompiler(pluginID, payloadClass);
                if (registered instanceof AbstractCompilerContext<?>) {
                    context = (AbstractCompilerContext<C>) registered;
                }
            } catch (ContextNotFoundException absent) {
                // Standalone builds and compilers without a context still return the program.
            }
        }
        if (context != null) context.clearProgram();
        Build current = new Build();
        build = current;
        try {
            listeners.forEach(CompilerListener::onStart);
            PluginDescriptor descriptor = getPluginDescriptor();
            info(descriptor.title() + ", version " + descriptor.version());
            Path output = outputPath.orElseGet(() -> outputPath(inputPath, getOutputFileTypes().get(0)));
            CompiledProgram<C> program = Objects.requireNonNull(compile(inputPath, output), "Compiler returned no program");
            if (current.failed) throw new CompileException("Compilation failed");
            if (context != null) context.setProgram(program);
            return program;
        } catch (CompileException failure) {
            if (!current.failed) error(failure.position, failure.getMessage());
            throw failure;
        } catch (Exception cause) {
            CompileException failure = new CompileException(null, "Compilation error: " + cause, cause);
            if (!current.failed) error(failure.getMessage());
            throw failure;
        } finally {
            build = null;
            listeners.forEach(CompilerListener::onFinish);
        }
    }

    @Override
    public void addCompilerListener(CompilerListener listener) {
        listeners.add(listener);
    }

    @Override
    public void removeCompilerListener(CompilerListener listener) {
        listeners.remove(listener);
    }

    /** Reads UTF-8 source and captures the exact content supplied to the compiler. */
    protected final String readSource(Path path) throws IOException {
        Path normalized = path.toAbsolutePath().normalize();
        String text = build.sourceTexts.get(normalized);
        if (text == null) {
            text = Files.readString(path);
            build.sourceTexts.put(normalized, text);
        }
        return text;
    }

    /** Returns the exact source text read during this build. */
    protected final Map<Path, String> sourceTexts() {
        return Map.copyOf(build.sourceTexts);
    }

    protected void error(String message) {
        error(null, message);
    }

    /**
     * @param position source position, or null
     * @param message  message
     */
    protected void error(SourceCodePosition position, String message) {
        report(new CompilerMessage(CompilerMessage.Type.ERROR, message, position));
    }

    protected void warning(String message) {
        report(new CompilerMessage(CompilerMessage.Type.WARNING, message, null));
    }

    protected void info(String message) {
        report(new CompilerMessage(CompilerMessage.Type.INFO, message, null));
    }

    private void report(CompilerMessage message) {
        if (build != null && message.getType() == CompilerMessage.Type.ERROR) build.failed = true;
        listeners.forEach(listener -> listener.onMessage(message));
    }

    private static final class Build {
        private final Map<Path, String> sourceTexts = new HashMap<>();
        private boolean failed;
    }

}
