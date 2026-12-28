/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.io.FileType;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Runs a compiler from the command line, without emuStudio. The JAR of a compiler can have such a main class:
 * <pre>{@code
 * public static void main(String... args) {
 *     Compiler compiler = new ExampleCompiler(0L, new CommandLineApplication(), CommandLineApplication.NO_SETTINGS);
 *     System.exit(new CompilerCommandLine("example", compiler, "hex").run(args));
 * }
 * }</pre>
 * Options are not case-sensitive and they must be before the source file.
 */
public final class CompilerCommandLine {
    private final String name;
    private final Compiler compiler;
    private final String outputExtension;
    private final String optionsHelp;
    private final Options options;

    /**
     * Creates a command line.
     *
     * @param name            name of the program, shown in the help
     * @param compiler        compiler
     * @param outputExtension extension of the output file if the user does not name it; without dot
     */
    public CompilerCommandLine(String name, Compiler compiler, String outputExtension) {
        this(name, compiler, outputExtension, "", (option, following) -> false);
    }

    /**
     * Creates a command line of a compiler which has more options.
     *
     * @param name            name of the program, shown in the help
     * @param compiler        compiler
     * @param outputExtension extension of the output file if the user does not name it; without dot
     * @param optionsHelp     lines of the help about the options, shown after the option {@code --output}
     * @param options         receiver of options which are not known here
     */
    public CompilerCommandLine(String name, Compiler compiler, String outputExtension, String optionsHelp, Options options) {
        this.name = Objects.requireNonNull(name);
        this.compiler = Objects.requireNonNull(compiler);
        this.outputExtension = Objects.requireNonNull(outputExtension);
        this.optionsHelp = Objects.requireNonNull(optionsHelp);
        this.options = Objects.requireNonNull(options);
    }

    /**
     * Options of a compiler.
     */
    @FunctionalInterface
    public interface Options {

        /**
         * Processes an argument.
         *
         * @param argument  argument
         * @param following arguments after it; the option takes its values from here
         * @return true if the argument is an option; false if it is the source file
         * @throws IllegalArgumentException if the option is not valid; its message is shown to the user
         */
        boolean accept(String argument, Iterator<String> following);
    }

    /**
     * Runs the compiler. Its messages are written to the standard error output.
     *
     * @param args command-line arguments
     * @return exit code; 0 if the compilation succeeded, or if only the help or the version was printed
     */
    public int run(String... args) {
        Path source = null;
        Path output = null;
        try {
            Iterator<String> arguments = Arrays.asList(args).iterator();
            while (source == null && arguments.hasNext()) {
                String argument = arguments.next();
                String option = argument.toLowerCase(Locale.ENGLISH);
                if (List.of("--output", "-o").contains(option) && arguments.hasNext()) {
                    output = Path.of(arguments.next());
                } else if (List.of("--help", "-h").contains(option)) {
                    printHelp();
                    return 0;
                } else if (List.of("--version", "-v").contains(option)) {
                    System.out.println(compiler.getDescriptor().getVersion());
                    return 0;
                } else if (!options.accept(argument, arguments)) {
                    source = Path.of(argument);
                }
            }
        } catch (InvalidPathException e) {
            return fail("invalid path: " + e.getInput());
        } catch (IllegalArgumentException e) {
            return fail(e.getMessage());
        }
        if (source == null) {
            return fail("expected input file name");
        }
        if (output == null) {
            output = FileType.replaceExtension(source, compiler.getSourceFileTypes(), outputExtension);
        }

        compiler.addCompilerListener(new CompilerListener() {
            @Override
            public void onMessage(CompilerMessage message) {
                System.err.println(message);
            }
        });
        return compiler.compile(source, output) ? 0 : 1;
    }

    private static int fail(String message) {
        System.err.println("Error: " + message);
        return 1;
    }

    private void printHelp() {
        System.out.println("Syntax: " + name + " [options] inputFile\nOptions:");
        System.out.println("\t--output, -o\tfile: name of the output file (default: inputFile with ." + outputExtension + " extension)");
        System.out.print(optionsHelp);
        System.out.println("\t--version, -v\t: print version");
        System.out.println("\t--help, -h\t: this help");
    }
}
