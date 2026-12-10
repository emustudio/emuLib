/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.AbstractPlugin;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.settings.PluginSettings;
import net.emustudio.emulib.plugin.compiler.CompilerContext.CompiledProgramListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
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
 */
public abstract class AbstractCompiler extends AbstractPlugin implements Compiler {
    private final Set<CompilerListener> listeners = new CopyOnWriteArraySet<>();
    // Queued loads keep their snapshots alive. CompiledProgram uses identity equality.
    private final Map<CompiledProgram<?>, CompiledProgramListener<?>> loadTargets =
            Collections.synchronizedMap(new WeakHashMap<>());
    private Build build;

    /**
     * Creates new instance.
     *
     * @param pluginID       plugin ID
     * @param applicationApi emuStudio API
     * @param settings       plugin custom settings
     */
    public AbstractCompiler(long pluginID, ApplicationApi applicationApi, PluginSettings settings) {
        super(pluginID, applicationApi, settings);
    }

    /**
     * Compiles the input file into the output file.
     * <p>
     * Errors can be reported either by {@link #error(SourceCodePosition, String)} or by throwing an exception.
     *
     * @param input  input file path (source code)
     * @param output output file path
     * @throws Exception on compilation error
     */
    protected abstract void compile(Path input, Path output) throws Exception;

    /** Publishes a successful build through a context owned by this compiler. */
    protected final <C> void publishProgram(AbstractCompilerContext<C> context, CompiledProgram<C> program) {
        context.publish(program, target -> loadTargets.put(program, target));
    }

    @Override
    public final void loadProgram(CompiledProgram<?> program) {
        CompiledProgramListener<?> target = loadTargets.get(program);
        if (target == null) throw new IllegalStateException("The compiler has no load target for this program");
        loadAcceptedProgram(target, program);
    }

    private static <C> void loadAcceptedProgram(CompiledProgramListener<C> target, CompiledProgram<?> program) {
        // The target was selected with this exact typed program during publication.
        @SuppressWarnings("unchecked")
        CompiledProgram<C> published = (CompiledProgram<C>) program;
        target.loadProgram(published);
    }

    @Override
    public final synchronized void compile(Path inputPath, Optional<Path> outputPath) {
        if (build != null) throw new IllegalStateException("A build is already in progress");
        Build current = new Build();
        build = current;
        try {
            listeners.forEach(CompilerListener::onStart);
            PluginDescriptor descriptor = getPluginDescriptor();
            info(descriptor.title() + ", version " + descriptor.version());
            Path output = outputPath.orElseGet(() -> outputPath(inputPath, getOutputFileTypes().get(0)));
            compile(inputPath, output);
            if (current.failed) throw new CompileException("Compilation failed");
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
