/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib;

import net.emustudio.emulib.application.ApplicationApi;
import net.emustudio.emulib.application.Console;
import net.emustudio.emulib.application.InMemoryPluginSettings;
import net.emustudio.emulib.application.PluginSettings;
import net.emustudio.emulib.application.RunMode;
import net.emustudio.emulib.application.annotations.Annotations;
import net.emustudio.emulib.application.annotations.InMemoryAnnotations;
import net.emustudio.emulib.application.debugging.Debugging;
import net.emustudio.emulib.application.plugins.ContextPool;
import net.emustudio.emulib.plugin.Context;
import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.plugin.compiler.ByteCode;
import net.emustudio.emulib.plugin.compiler.CompiledProgram;
import net.emustudio.emulib.plugin.compiler.Compiler;
import net.emustudio.emulib.plugin.compiler.CompilerContext;
import net.emustudio.emulib.plugin.compiler.ProgramLoader;
import net.emustudio.emulib.plugin.cpu.CPU;
import net.emustudio.emulib.plugin.cpu.CPUContext;
import net.emustudio.emulib.plugin.device.DeviceContext;
import org.easymock.EasyMock;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.easymock.EasyMock.expect;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Compiles the plugins in docs/plugins.adoc and runs them together.
 */
public class DocumentationExamplesTest {
    private static final Pattern LISTING = Pattern.compile(
            "^\\[source,\\w+]\\n\\.(\\S+)\\n----\\n(.*?)^----$", Pattern.MULTILINE | Pattern.DOTALL);

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private final Map<Class<?>, Context> contexts = new HashMap<>();
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final Annotations annotations = new InMemoryAnnotations(1);
    private URLClassLoader examples;
    private InputStream input = InputStream.nullInputStream();
    private Compiler compiler;
    private CPU cpu;
    private Plugin terminal;

    @Before
    public void compileExamples() throws IOException {
        String guide = Files.readString(Path.of("docs", "plugins.adoc")).replace("\r\n", "\n");
        List<String> compilerArguments = new ArrayList<>(List.of(
                "-proc:none", "-d", temp.getRoot().toString(), "-cp", System.getProperty("java.class.path")));
        List<URL> classPath = new ArrayList<>(List.of(temp.getRoot().toURI().toURL()));

        Matcher listings = LISTING.matcher(guide);
        while (listings.find()) {
            Path file = temp.getRoot().toPath().resolve(listings.group(1));
            // URL of a directory ends with a slash only if the directory exists
            Files.createDirectories(file.getParent());
            if (listings.group(1).endsWith("/plugin.yaml")) {
                classPath.add(file.getParent().toUri().toURL());
                file = file.resolveSibling(PluginDescriptor.RESOURCE);
            } else {
                compilerArguments.add(file.toString());
            }
            Files.createDirectories(file.getParent());
            Files.writeString(file, listings.group(2));
        }

        int result = ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, compilerArguments.toArray(String[]::new));
        assertEquals("Examples cannot be compiled", 0, result);
        examples = new URLClassLoader(classPath.toArray(URL[]::new), getClass().getClassLoader());
    }

    @After
    public void closeExamples() throws IOException {
        if (examples != null) {
            examples.close();
        }
    }

    @Test
    public void testPluginsWorkTogether() throws Exception {
        createComputer();
        Path source = temp.newFile("hi.exs").toPath();
        load(source, "01 ; load a, 'H'\n48\n03 ; out a, 0x10\n10\n01\n69\n03\n10\n\n00 ; halt\n");
        cpu.reset(0);

        assertEquals("load a, 0x48", context(CPUContext.class).getDecoder().decode(0).getText());
        assertTrue(annotations.contains(8, Annotations.Kind.SOURCE));
        assertEquals(CPU.RunState.STATE_STOPPED_NORMAL, cpu.run());
        assertEquals("Hi", output.toString());

        Files.writeString(source, "01\nxyz\n");
        assertFalse(compiler.compile(source, temp.getRoot().toPath().resolve("hi.hex")));
    }

    @Test(timeout = 20_000)
    public void testTerminalDoesNotWaitForInput() throws Exception {
        try (PipedOutputStream keyboard = new PipedOutputStream(); PipedInputStream openInput = new PipedInputStream(keyboard)) {
            input = openInput;
            createComputer();
            load(temp.newFile("echo.exs").toPath(), "02 ; in a, 0x10\n10\n03 ; out a, 0x10\n10\n00 ; halt\n");
            cpu.reset(0);
            assertEquals(CPU.RunState.STATE_STOPPED_NORMAL, cpu.run());
            assertEquals("\0", output.toString());

            keyboard.write("AB".getBytes(StandardCharsets.US_ASCII));
            keyboard.flush();
            while (!output.toString().endsWith("B")) {
                // Input must survive a reset, because emuStudio resets the computer before it runs a program
                terminal.reset();
                cpu.reset(0);
                cpu.run();
            }
            assertEquals("AB", output.toString().replace("\0", ""));
            terminal.destroy();
        }
    }

    @Test(timeout = 20_000)
    public void testTerminalTellsStateOfInput() throws Exception {
        try (PipedOutputStream keyboard = new PipedOutputStream(); PipedInputStream openInput = new PipedInputStream(keyboard)) {
            input = openInput;
            createComputer();
            DeviceContext<?> port = context(DeviceContext.class);
            assertEquals(DeviceContext.ReadState.WAITING, port.getReadState(16));

            keyboard.write(0);
            keyboard.close();
            while (port.getReadState(16) == DeviceContext.ReadState.WAITING) {
                Thread.sleep(1);
            }
            assertEquals(DeviceContext.ReadState.READY, port.getReadState(16));
            assertEquals((byte) 0, port.read(16));
            while (port.getReadState(16) == DeviceContext.ReadState.WAITING) {
                Thread.sleep(1);
            }
            assertEquals(DeviceContext.ReadState.ENDED, port.getReadState(16));
        }
    }

    private void createComputer() throws Exception {
        compiler = create("example.ExampleCompiler", Compiler.class);
        Plugin memory = create("example.ExampleMemory", Plugin.class);
        cpu = create("example.ExampleCpu", CPU.class);
        terminal = create("example.ExampleTerminal", Plugin.class);
        for (Plugin plugin : List.of(compiler, memory, cpu, terminal)) {
            assertTrue(plugin.isAutomationSupported());
            plugin.initialize();
        }
    }

    private void load(Path source, String code) throws IOException {
        Files.writeString(source, code);
        assertTrue(compiler.compile(source, temp.getRoot().toPath().resolve("program.hex")));
        loadProgram();
    }

    @SuppressWarnings("unchecked")
    private void loadProgram() throws IOException {
        CompilerContext<ByteCode> compiler = context(CompilerContext.class);
        CompiledProgram<ByteCode> program = compiler.getCompiledProgram().orElseThrow();
        ProgramLoader<ByteCode> loader = compiler.getProgramLoaders().keySet().iterator().next();
        assertTrue(loader.canLoad(program));
        loader.load(program);
    }

    private <T extends Plugin> T create(String className, Class<T> type) throws Exception {
        Class<?> pluginClass = examples.loadClass(className);
        PluginDescriptor descriptor = PluginDescriptor.forClass(pluginClass);
        assertEquals(className, descriptor.getPluginClass());
        return type.cast(pluginClass.getConstructor(long.class, ApplicationApi.class, PluginSettings.class)
                .newInstance(1L, applicationApi(), new InMemoryPluginSettings(descriptor)));
    }

    private ApplicationApi applicationApi() {
        Console console = EasyMock.createNiceMock(Console.class);
        expect(console.in()).andStubAnswer(() -> input);
        expect(console.out()).andStubReturn(output);
        ApplicationApi api = EasyMock.createNiceMock(ApplicationApi.class);
        expect(api.getRunMode()).andStubReturn(RunMode.CLI_AUTO);
        expect(api.getAnnotations()).andStubReturn(annotations);
        expect(api.getConsole()).andStubReturn(console);
        expect(api.getDebugging()).andStubReturn(EasyMock.createNiceMock(Debugging.class));
        expect(api.getContextPool()).andStubReturn(new Contexts());
        EasyMock.replay(console, api);
        return api;
    }

    // As in emuStudio, a context is found only by the type it was registered with
    private <T> T context(Class<T> type) {
        return type.cast(Optional.ofNullable(contexts.get(type)).orElseThrow());
    }

    private final class Contexts implements ContextPool {
        @Override
        public <T extends Context> void register(Class<T> type, T context) {
            contexts.put(type, context);
        }

        @Override
        public <T extends Context> void register(Class<T> type, String id, T context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T extends Context> Optional<T> get(Class<T> type) {
            return Optional.ofNullable(type.cast(contexts.get(type)));
        }

        @Override
        public <T extends Context> Optional<T> get(Class<T> type, String id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T extends Context> T getOrThrow(Class<T> type) {
            return get(type).orElseThrow();
        }

        @Override
        public <T extends Context> T getOrThrow(Class<T> type, String id) {
            throw new UnsupportedOperationException();
        }
    }
}
