/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class PluginDescriptorTest {
    private static final String MINIMAL = "type: cpu\npluginClass: a.b.Cpu\ntitle: CPU\nversion: 1.0.0\n";
    private static final String DEVICE = "type: device\npluginClass: a.b.Device\ntitle: Device\nversion: 1.0.0\n"
            + "category: storage\n";

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void testMinimalDescriptor() {
        PluginDescriptor descriptor = parse(MINIMAL);

        assertEquals(PluginDescriptor.Type.CPU, descriptor.getType());
        assertEquals("a.b.Cpu", descriptor.getPluginClass());
        assertEquals("CPU", descriptor.getTitle());
        assertEquals("1.0.0", descriptor.getVersion());
        assertEquals(Optional.empty(), descriptor.getDescription());
        assertEquals(Optional.empty(), descriptor.getDocumentationUrl());
        assertEquals(Optional.empty(), descriptor.getCopyright());
        assertEquals(Optional.empty(), descriptor.getCategory());
        assertEquals(List.of(), descriptor.getProvides());
        assertEquals(List.of(), descriptor.getRequires());
        assertEquals(List.of(), descriptor.getSettings());
        assertEquals(Optional.empty(), descriptor.getSetting("any"));
    }

    @Test
    public void testFullDescriptor() {
        PluginDescriptor descriptor = parse(DEVICE
                + "description: Serial board   # comment\n"
                + "documentationUrl: https://www.emustudio.net/docs\n"
                + "copyright: (c) Copyright 2006-2026, Peter Jakubčo\n"
                + "provides:\n"
                + "  - context: a.b.DeviceContext\n"
                + "    id: port-a\n"
                + "    cellType: java.lang.Byte\n"
                + "    label: Serial port\n"
                + "  - {context: a.b.DeviceContext, id: port-b}\n"
                + "requires:\n"
                + "  - context: a.b.CpuContext\n"
                + "  - context: a.b.TapeContext\n"
                + "    optional: true\n"
                + "settings:\n"
                + "  - {name: baud, label: Baud rate, type: integer, choices: [300, 9600], default: 9600}\n"
                + "  - {name: file, label: File, type: file, extensions: [txt], default: '-'}\n");

        assertEquals(Optional.of(PluginDescriptor.Category.STORAGE), descriptor.getCategory());
        assertEquals(Optional.of("Serial board"), descriptor.getDescription());
        assertEquals(Optional.of(URI.create("https://www.emustudio.net/docs")), descriptor.getDocumentationUrl());
        assertEquals(Optional.of("(c) Copyright 2006-2026, Peter Jakubčo"), descriptor.getCopyright());

        ContextDescriptor portA = descriptor.getProvides().get(0);
        assertEquals("a.b.DeviceContext", portA.getContext());
        assertEquals("port-a", portA.getId());
        assertEquals(Optional.of("java.lang.Byte"), portA.getCellType());
        assertEquals(Optional.of("Serial port"), portA.getLabel());
        assertFalse(portA.isOptional());

        ContextDescriptor cpu = descriptor.getRequires().get(0);
        assertEquals(ContextDescriptor.DEFAULT_ID, cpu.getId());
        assertEquals(Optional.empty(), cpu.getCellType());
        assertEquals(Optional.empty(), cpu.getLabel());
        assertFalse(cpu.isOptional());
        assertTrue(descriptor.getRequires().get(1).isOptional());

        assertEquals(2, descriptor.getSettings().size());
        assertEquals(Optional.of(9600L), descriptor.getSetting("baud").orElseThrow().getDefault());
    }

    @Test
    public void testAllCategoriesAreInLowerCase() {
        for (String category : List.of("bus", "cpu", "storage", "communication", "display", "sound", "input", "other")) {
            PluginDescriptor descriptor = parse(DEVICE.replace("storage", category));
            assertEquals(category, descriptor.getCategory().orElseThrow().name().toLowerCase());
        }
        assertEquals(8, PluginDescriptor.Category.values().length);
    }

    @Test
    public void testErrorsNameTheFileTheKeyAndTheReason() {
        assertInvalid("", "the descriptor must be a map");
        assertInvalid("- 1", "the descriptor must be a map");
        assertInvalid("type: [", "");
        assertInvalid(MINIMAL.replace("title: CPU\n", ""), "'title' is missing");
        assertInvalid(MINIMAL.replace("title: CPU", "title: ' '"), "'title' must not be blank");
        assertInvalid(MINIMAL.replace("type: cpu", "type: gpu"), "'type' is unknown: gpu; expected one of compiler, cpu");
        assertInvalid(MINIMAL.replace("type: cpu", "type: CPU"), "'type' is unknown: CPU");
        assertInvalid(MINIMAL.replace("a.b.Cpu", "a..Cpu"), "'pluginClass' must be a full name of a Java class");
        assertInvalid(MINIMAL.replace("1.0.0", "1.0"), "'version' must be a text, but is 1.0; put it in quotes");
        assertInvalid(MINIMAL + "tags: [a]\n", "'tags' is not a known key");
        assertInvalid(MINIMAL + "title: Again\n", "title");
        assertInvalid(MINIMAL + "documentationUrl: emustudio.net\n", "'documentationUrl' must be a http or https address");
        assertInvalid(MINIMAL + "documentationUrl: 'file:///etc'\n", "'documentationUrl' must be a http or https address");
        assertInvalid(MINIMAL + "documentationUrl: 'http://a b'\n", "'documentationUrl' must be a http or https address");
    }

    @Test
    public void testMapOrListCannotContainItself() {
        assertInvalid(MINIMAL + "description: &a [{b: *a}]\n", "aliases");
        assertInvalid(MINIMAL + "settings: &a [{name: a, label: *a}]\n", "aliases");
    }

    @Test
    public void testCategoryBelongsToDevicesOnly() {
        assertInvalid(DEVICE.replace("category: storage\n", ""), "'category' is missing");
        assertInvalid(DEVICE.replace("storage", "tape"), "'category' is unknown: tape");
        assertInvalid(MINIMAL + "category: cpu\n", "'category' is allowed only for a device, not cpu");
    }

    @Test
    public void testErrorsInContexts() {
        assertInvalid(MINIMAL + "provides: a.b.C\n", "'provides' must be a list");
        assertInvalid(MINIMAL + "provides: [a.b.C]\n", "'provides[0]' must be a map");
        assertInvalid(MINIMAL + "provides: [{id: a}]\n", "'provides[0].context' is missing");
        assertInvalid(MINIMAL + "provides: [{context: a.C}, {context: a.C}]\n",
                "'provides' has a duplicate: a.C (default)");
        assertInvalid(MINIMAL + "provides: [{context: a.C, optional: true}]\n",
                "'provides[0].optional' is not a known key");
        assertInvalid(MINIMAL + "requires: [{context: a.C}, {context: a.D, optional: maybe}]\n",
                "'requires[1].optional' must be true or false, but is maybe");
        assertInvalid(MINIMAL + "requires: [{context: a.C, cellType: 'x y'}]\n",
                "'requires[0].cellType' must be a full name of a Java class");
    }

    @Test
    public void testSettingNamesMustBeUnique() {
        assertInvalid(MINIMAL + "settings: [{name: a, label: A, type: string}, {name: a, label: B, type: string}]\n",
                "'settings' has a duplicate: a");
    }

    @Test
    public void testFromJar() throws IOException {
        Path jar = createJar(MINIMAL, null);

        assertEquals("CPU", PluginDescriptor.fromJar(jar).getTitle());
    }

    @Test
    public void testFromJarWithoutDescriptor() throws IOException {
        Path jar = createJar(null, PluginInJar.class);

        String message = assertThrows(IllegalArgumentException.class, () -> PluginDescriptor.fromJar(jar)).getMessage();

        assertEquals("Missing plugin descriptor " + jar + "!/META-INF/emustudio/plugin.yaml", message);
    }

    @Test
    public void testFromJarWhichIsNotJar() throws IOException {
        Path file = temp.newFile("plugin.jar").toPath();

        String message = assertThrows(IllegalArgumentException.class, () -> PluginDescriptor.fromJar(file)).getMessage();

        assertTrue(message, message.contains(file.toString()));
    }

    @Test
    public void testForClassReadsJarOfTheClass() throws Exception {
        Path jar = createJar(descriptorOf(PluginInJar.class), PluginInJar.class);

        try (URLClassLoader loader = createLoader(jar)) {
            Class<?> pluginClass = loader.loadClass(PluginInJar.class.getName());
            PluginDescriptor descriptor = PluginDescriptor.forClass(pluginClass);

            assertEquals(PluginInJar.class.getName(), descriptor.getPluginClass());
            assertSame(descriptor, PluginDescriptor.forClass(pluginClass));
        }
    }

    @Test
    public void testForClassRejectsJarOfAnotherPlugin() throws Exception {
        Path jar = createJar(MINIMAL, PluginInJar.class);

        try (URLClassLoader loader = createLoader(jar)) {
            Class<?> pluginClass = loader.loadClass(PluginInJar.class.getName());

            String message = assertThrows(IllegalArgumentException.class, () -> PluginDescriptor.forClass(pluginClass))
                    .getMessage();
            assertTrue(message, message.contains("describes class a.b.Cpu, not " + PluginInJar.class.getName()));
        }
    }

    @Test
    public void testForClassSearchesAllDirectories() throws Exception {
        Path otherPlugin = createDirectory(MINIMAL);
        Path classes = createDirectory(null, PluginInJar.class);
        Path resources = createDirectory(descriptorOf(PluginInJar.class));

        try (URLClassLoader loader = createLoader(otherPlugin, classes, resources)) {
            PluginDescriptor descriptor = PluginDescriptor.forClass(loader.loadClass(PluginInJar.class.getName()));

            assertEquals(PluginInJar.class.getName(), descriptor.getPluginClass());
        }
    }

    @Test
    public void testForClassReportsInvalidDescriptorInDirectory() throws Exception {
        Path directory = createDirectory("type: gpu\n", PluginInJar.class);

        try (URLClassLoader loader = createLoader(directory)) {
            Class<?> pluginClass = loader.loadClass(PluginInJar.class.getName());

            String message = assertThrows(IllegalArgumentException.class, () -> PluginDescriptor.forClass(pluginClass))
                    .getMessage();
            assertTrue(message, message.contains("No plugin descriptor"));
            assertTrue(message, message.contains("'type' is unknown: gpu"));
        }
    }

    @Test
    public void testForClassAcceptsSubclass() throws Exception {
        Path directory = createDirectory(descriptorOf(PluginInJar.class), PluginInJar.class, SubclassInJar.class);

        try (URLClassLoader loader = createLoader(directory)) {
            PluginDescriptor descriptor = PluginDescriptor.forClass(loader.loadClass(SubclassInJar.class.getName()));

            assertEquals(PluginInJar.class.getName(), descriptor.getPluginClass());
        }
    }

    private static PluginDescriptor parse(String yaml) {
        return PluginDescriptor.parse(yaml, "plugin.yaml");
    }

    private static void assertInvalid(String yaml, String reason) {
        String message = assertThrows(IllegalArgumentException.class, () -> parse(yaml)).getMessage();
        assertTrue(message, message.startsWith("Invalid plugin descriptor plugin.yaml: "));
        assertTrue(message, message.contains(reason));
    }

    private static String descriptorOf(Class<?> pluginClass) {
        return MINIMAL.replace("a.b.Cpu", pluginClass.getName());
    }

    private static URLClassLoader createLoader(Path... classPath) throws IOException {
        URL[] urls = new URL[classPath.length];
        for (int i = 0; i < urls.length; i++) {
            urls[i] = classPath[i].toUri().toURL();
        }
        return new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
    }

    private Path createJar(String descriptor, Class<?> content) throws IOException {
        Path jar = temp.newFile().toPath();
        try (OutputStream file = Files.newOutputStream(jar); JarOutputStream output = new JarOutputStream(file)) {
            if (descriptor != null) {
                output.putNextEntry(new JarEntry(PluginDescriptor.RESOURCE));
                output.write(descriptor.getBytes(StandardCharsets.UTF_8));
            }
            if (content != null) {
                output.putNextEntry(new JarEntry(classFile(content)));
                output.write(classBytes(content));
            }
            output.putNextEntry(new JarEntry("something-else"));
        }
        return jar;
    }

    private Path createDirectory(String descriptor, Class<?>... content) throws IOException {
        Path directory = temp.newFolder().toPath();
        if (descriptor != null) {
            Path file = directory.resolve(PluginDescriptor.RESOURCE);
            Files.createDirectories(file.getParent());
            Files.writeString(file, descriptor);
        }
        for (Class<?> type : content) {
            Path file = directory.resolve(classFile(type));
            Files.createDirectories(file.getParent());
            Files.write(file, classBytes(type));
        }
        return directory;
    }

    private static String classFile(Class<?> type) {
        return type.getName().replace('.', '/') + ".class";
    }

    private static byte[] classBytes(Class<?> type) throws IOException {
        try (InputStream input = type.getClassLoader().getResourceAsStream(classFile(type))) {
            return input.readAllBytes();
        }
    }

    public static class PluginInJar {
    }

    public static class SubclassInJar extends PluginInJar {
    }
}
