/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class PluginDescriptorTest {
    private static final String DOCUMENTATION_URL = "https://example.org/plugin-guide";

    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void readsEachPluginsMetadataFromItsOwnJarInASharedLoader() throws Exception {
        Path ownJar = temporary.newFile("plugin.jar").toPath();
        Path otherJar = temporary.newFile("another.jar").toPath();
        writePluginJar(ownJar, MetadataPlugin.class, "title = \"Documented plugin\"\ndescription = \"Purpose\"\n"
                + "documentationUrl = \"" + DOCUMENTATION_URL + "\"\nversion = \"1.2.3\"\ncopyright = \"© One\"\n");
        writePluginJar(otherJar, OtherMetadataPlugin.class, "title = \"Other JAR\"\nversion = \"9.8.7\"\ncopyright = \"© Two\"\n");
        URL[] jars = {otherJar.toUri().toURL(), ownJar.toUri().toURL()};
        try (var loader = new URLClassLoader(jars, Plugin.class.getClassLoader()) {
            Class<?> loadFixture(Class<? extends Plugin> type) throws ClassNotFoundException {
                return findClass(type.getName());
            }
        }) {
            Class<?> pluginClass = loader.loadFixture(MetadataPlugin.class);
            PluginDescriptor plugin = PluginDescriptor.forClass(pluginClass).orElseThrow();
            PluginDescriptor other = PluginDescriptor.forClass(loader.loadFixture(OtherMetadataPlugin.class)).orElseThrow();
            Plugin instance = (Plugin) pluginClass.getConstructor().newInstance();
            assertSame(plugin, instance.getPluginDescriptor());
            assertEquals("Documented plugin", plugin.title());
            assertEquals("Purpose", plugin.description());
            assertEquals(DOCUMENTATION_URL, plugin.documentationUrl());
            assertEquals("1.2.3", plugin.version());
            assertEquals("© One", plugin.copyright());
            assertEquals("Other JAR", other.title());
            assertEquals("9.8.7", other.version());
            assertEquals("© Two", other.copyright());
        }
    }

    @Test
    public void distinguishesOrdinaryLookupFromExplicitDefaultPort() throws Exception {
        String contexts = "[[requires]]\ninterface = \"example.Tape\"\n"
                + "[[requires]]\ninterface = \"example.Tape\"\nport = \"default\"\n";

        var requirements = parseContexts(contexts).requires().orElseThrow();

        assertTrue(requirements.get(0).port().isEmpty());
        assertEquals("default", requirements.get(1).port().orElseThrow());
    }

    @Test
    public void rejectsObsoleteIndexOnProvidedContextEvenWhenPortIsPresent() {
        String context = "[[provides]]\ninterface = \"example.Tape\"\nindex = 0\nport = \"read-head\"\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(context));

        assertTrue(failure.getMessage().contains("index"));
        assertTrue(failure.getMessage().contains("port"));
    }

    @Test
    public void rejectsObsoleteIndexOnRequiredContext() {
        String context = "[[requires]]\ninterface = \"example.Tape\"\nindex = 0\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(context));

        assertTrue(failure.getMessage().contains("index"));
        assertTrue(failure.getMessage().contains("port"));
    }

    @Test
    public void rejectsDuplicateRegistrationOnDefaultPort() {
        String contexts = "[[provides]]\ninterface = \"example.Tape\"\n"
                + "[[provides]]\ninterface = \"example.Tape\"\nport = \"default\"\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(contexts));

        assertTrue(failure.getMessage().contains("Duplicate provides entry for example.Tape on default"));
    }

    @Test
    public void preservesDistinctNamedPortsForTheSameInterface() throws Exception {
        String contexts = "[[provides]]\ninterface = \"example.Tape\"\nport = \"read-head\"\n"
                + "[[provides]]\ninterface = \"example.Tape\"\nport = \"write-head\"\n"
                + "[[requires]]\ninterface = \"example.Tape\"\nport = \"input\"\n"
                + "[[requires]]\ninterface = \"example.Tape\"\nport = \"output\"\n";

        PluginDescriptor descriptor = parseContexts(contexts);

        var provides = descriptor.provides().orElseThrow();
        var requires = descriptor.requires().orElseThrow();
        assertEquals("read-head", provides.get(0).port().orElseThrow());
        assertEquals("write-head", provides.get(1).port().orElseThrow());
        assertEquals("input", requires.get(0).port().orElseThrow());
        assertEquals("output", requires.get(1).port().orElseThrow());
    }

    @Test
    public void rejectsRepeatedNamedProvidedPort() {
        String entry = "[[provides]]\ninterface = \"example.Tape\"\nport = \"read-head\"\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(entry + entry));

        assertTrue(failure.getMessage().contains("Duplicate provides entry for example.Tape on read-head"));
    }

    @Test
    public void rejectsRepeatedNamedRequiredPort() {
        String entry = "[[requires]]\ninterface = \"example.Tape\"\nport = \"input\"\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(entry + entry));

        assertTrue(failure.getMessage().contains("Duplicate requires entry for example.Tape on input"));
    }

    @Test
    public void rejectsInvalidPortIdInDescriptor() {
        String contexts = "[[requires]]\ninterface = \"example.Tape\"\nport = \"Input tape\"\n";

        IOException failure = assertThrows(IOException.class, () -> parseContexts(contexts));

        assertTrue(failure.getMessage().contains("Invalid context port ID: Input tape"));
    }

    private static PluginDescriptor parseContexts(String contexts) throws IOException {
        return PluginDescriptor.parse(new StringReader(
                "pluginClass = \"example.TapePlugin\"\ntype = \"device\"\ntitle = \"Tape\"\n" + contexts));
    }

    private static void writePluginJar(Path path, Class<? extends Plugin> type, String metadata) throws Exception {
        String classEntry = type.getName().replace('.', '/') + ".class";
        String descriptor = "pluginClass = \"" + type.getName() + "\"\ntype = \"device\"\n" + metadata;
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(path));
             InputStream bytes = type.getResourceAsStream("/" + classEntry)) {
            out.putNextEntry(new JarEntry(PluginDescriptor.RESOURCE));
            out.write(descriptor.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new JarEntry(classEntry));
            bytes.transferTo(out);
            out.closeEntry();
        }
    }

    @Test
    public void classWithoutADescriptorHasNoMetadata() {
        assertTrue(PluginDescriptor.forClass(MetadataPlugin.class).isEmpty());
        assertThrows(IllegalStateException.class, new MetadataPlugin()::getPluginDescriptor);
    }

    public static final class MetadataPlugin implements Plugin {
    }

    public static final class OtherMetadataPlugin implements Plugin {
    }
}
