/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.AbstractPlugin;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.ContextPool;
import net.emustudio.emulib.application.annotations.MemoryAnnotations;
import net.emustudio.emulib.application.settings.PluginSettings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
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
 */
public abstract class AbstractCompiler extends AbstractPlugin implements Compiler {
    private final Set<CompilerListener> listeners = new CopyOnWriteArraySet<>();
    private AbstractCompilerContext compilerContext;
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

    /** Registers the optional context with the default implementation. */
    protected final void registerCompilerContext() {
        registerCompilerContext(new AbstractCompilerContext() {
            @Override
            public String getName() {
                return "Compiler program";
            }
        });
    }

    /** Registers the optional context supplied by this compiler. */
    protected final void registerCompilerContext(AbstractCompilerContext context) {
        ContextPool pool = applicationApi.getContextPool();
        if (pool != null) {
            pool.register(pluginID, Objects.requireNonNull(context), CompilerContext.class);
            compilerContext = context;
        }
    }

    /** Supplies the program for this build. It becomes visible only after a successful completion. */
    protected final void publishProgram(CompiledProgram.Payload payload, OptionalInt entryPoint,
                                        List<MemoryAnnotations.Entry> mappings, List<CompiledProgram.Artifact> artifacts) {
        if (compilerContext != null) {
            build.program = new CompiledProgram(payload, entryPoint, mappings, build.sourceTexts,
                    getSourcePositionColumnUnit(), artifacts);
        }
    }

    @Override
    public final synchronized BuildOutcome compile(Path inputPath, Optional<Path> outputPath) {
        if (build != null) throw new IllegalStateException("A build is already in progress");
        if (compilerContext != null) compilerContext.clearProgram();
        build = new Build();
        Build current = build;
        try {
            listeners.forEach(CompilerListener::onStart);
            PluginDescriptor descriptor = getPluginDescriptor();
            info(descriptor.title() + ", version " + descriptor.version());
            compile(inputPath, outputPath.orElseGet(() -> outputPath(inputPath, getOutputFileTypes().get(0))));
            if (compilerContext != null && !current.failed && current.program != null) {
                compilerContext.setProgram(current.program);
            }
        } catch (CompileException e) {
            error(e.position, e.getMessage());
        } catch (Exception e) {
            error("Compilation error: " + e);
        } finally {
            build = null;
            listeners.forEach(CompilerListener::onFinish);
        }
        return current.failed ? BuildOutcome.FAILURE : BuildOutcome.SUCCESS;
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
        private final Map<Path, String> sourceTexts = new LinkedHashMap<>();
        private CompiledProgram program;
        private boolean failed;
    }

    /**
     * Compiler plugin constructor.
     */
    @FunctionalInterface
    public interface Factory {
        Compiler create(long pluginID, ApplicationApi applicationApi, PluginSettings settings);
    }

    /**
     * Command-line runner for compilers. Usage: {@code [-o outputFile] inputFile}, {@code --version}, {@code --help}.
     * Messages are printed to standard error output.
     *
     * @param jarName jar file name used in help
     * @param args    command-line arguments
     * @param factory compiler constructor, e.g. {@code MyCompiler::new}
     * @return exit code: 0 if successful, 1 if there were errors
     */
    public static int runCommandLine(String jarName, String[] args, Factory factory) {
        Compiler compiler = factory.create(0L, ApplicationApi.UNAVAILABLE, PluginSettings.UNAVAILABLE);
        String outputFile = null;
        int i = 0;
        for (; i < args.length; i++) {
            String arg = args[i].toLowerCase();
            if ((arg.equals("--output") || arg.equals("-o")) && i + 1 < args.length) {
                outputFile = args[++i];
            } else if (arg.equals("--help") || arg.equals("-h")) {
                System.out.println("Syntax: java -jar " + jarName + ".jar [-o outputFile] inputFile\nOptions:\n" +
                        "\t--output, -o\tfile: name of the output file\n" +
                        "\t--version, -v\t: print version\n" +
                        "\t--help, -h\t: this help");
                return 0;
            } else if (arg.equals("--version") || arg.equals("-v")) {
                System.out.println(compiler.getPluginDescriptor().version());
                return 0;
            } else {
                break;
            }
        }
        if (i >= args.length) {
            System.err.println("Error: expected input file name");
            return 1;
        }
        compiler.addCompilerListener(message -> System.err.println(message.getFormattedMessage()));
        BuildOutcome outcome = compiler.compile(Path.of(args[i]), Optional.ofNullable(outputFile).map(Path::of));
        return outcome == BuildOutcome.SUCCESS ? 0 : 1;
    }
}
