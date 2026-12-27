/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.toml.TomlParser;
import net.emustudio.emulib.application.plugins.ContextPool;
import net.emustudio.emulib.plugin.annotations.PLUGIN_TYPE;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Metadata embedded in a plugin JAR. Reading it does not initialize the plugin. */
public final class PluginDescriptor {
    public static final String RESOURCE = "META-INF/emustudio/plugin.toml";

    public enum Category {
        PERIPHERAL("Peripherals"),
        CONTROLLER("Controllers"),
        INTERCONNECT("Buses"),
        COMPOSITE("Combined devices"),
        OTHER("Other");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private static final ClassValue<Optional<PluginDescriptor>> BY_CLASS = new ClassValue<>() {
        @Override
        protected Optional<PluginDescriptor> computeValue(Class<?> pluginClass) {
            try {
                CodeSource source = pluginClass.getProtectionDomain().getCodeSource();
                if (source != null && "file".equals(source.getLocation().getProtocol())) {
                    Path path = Path.of(source.getLocation().toURI());
                    if (Files.isRegularFile(path)) {
                        try (JarFile jar = new JarFile(path.toFile())) {
                            return Optional.of(read(jar)).filter(d -> d.pluginClass().equals(pluginClass.getName()));
                        }
                    }
                    // Development builds can put resources and classes in separate output directories.
                    Enumeration<URL> resources = pluginClass.getClassLoader().getResources(RESOURCE);
                    while (resources.hasMoreElements()) {
                        URL resource = resources.nextElement();
                        if ("file".equals(resource.getProtocol())) {
                            try (Reader reader = new InputStreamReader(resource.openStream(), StandardCharsets.UTF_8)) {
                                PluginDescriptor descriptor = parse(reader);
                                if (descriptor.pluginClass().equals(pluginClass.getName())) {
                                    return Optional.of(descriptor);
                                }
                            } catch (IOException ignored) {
                                // This can be another plugin's descriptor on the development classpath.
                            }
                        }
                    }
                }
            } catch (IOException | URISyntaxException ignored) {
                // The application loader reports errors for packaged plugins.
            }
            return Optional.empty();
        }
    };

    private final String pluginClass;
    private final PLUGIN_TYPE type;
    private final String title;
    private final String description;
    private final String documentationUrl;
    private final String version;
    private final String copyright;
    private final Category category;
    private final List<String> tags;
    private final Optional<List<PluginContext>> provides;
    private final Optional<List<PluginContext>> requires;
    private final Map<String, PluginSetting> settings;

    private PluginDescriptor(UnmodifiableConfig fields) {
        this.pluginClass = PluginContext.javaName(requiredString(fields, "pluginClass"));
        this.type = PLUGIN_TYPE.valueOf(requiredString(fields, "type").toUpperCase(Locale.ROOT));
        this.title = requiredString(fields, "title");
        this.description = optionalString(fields, "description");
        this.documentationUrl = optionalString(fields, "documentationUrl");
        this.version = metadataString(fields, "version");
        this.copyright = metadataString(fields, "copyright");
        String categoryName = optionalString(fields, "category");
        this.category = categoryName.isEmpty() ? Category.OTHER : Category.valueOf(categoryName.toUpperCase(Locale.ROOT));
        this.tags = fields.contains("tags") ? readTags(fields.get("tags")) : List.of();
        this.provides = readContexts(fields, "provides", true);
        this.requires = readContexts(fields, "requires", false);
        this.settings = PluginSetting.readSettings(fields.get("settings"));
    }

    public static PluginDescriptor read(JarFile jar) throws IOException {
        JarEntry entry = jar.getJarEntry(RESOURCE);
        if (entry == null || entry.isDirectory()) {
            throw new IOException("Missing " + RESOURCE);
        }
        try (Reader reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    public static PluginDescriptor parse(Reader reader) throws IOException {
        try {
            return new PluginDescriptor(new TomlParser().parse(reader).unmodifiable());
        } catch (ParsingException | IllegalArgumentException invalid) {
            throw new IOException("Invalid " + RESOURCE + ": " + invalid.getMessage(), invalid);
        }
    }

    /** Reads cached metadata from the archive that defined the plugin root class. */
    public static Optional<PluginDescriptor> forClass(Class<?> pluginClass) {
        return BY_CLASS.get(pluginClass);
    }

    public String pluginClass() {
        return pluginClass;
    }

    public PLUGIN_TYPE type() {
        return type;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public String documentationUrl() {
        return documentationUrl;
    }

    public String version() {
        return version;
    }

    public String copyright() {
        return copyright;
    }

    public Category category() {
        return category;
    }

    public List<String> tags() {
        return tags;
    }

    /** An absent list means registration can depend on configuration or run-time behavior. */
    public Optional<List<PluginContext>> provides() {
        return provides;
    }

    /** An absent list means lookups can depend on configuration or run-time behavior. */
    public Optional<List<PluginContext>> requires() {
        return requires;
    }

    public Map<String, PluginSetting> settings() {
        return settings;
    }

    static String requiredString(UnmodifiableConfig config, String key) {
        String text = optionalString(config, key);
        if (text.isBlank()) {
            throw new IllegalArgumentException("Expected a non-empty " + key);
        }
        return text;
    }

    static String optionalString(UnmodifiableConfig config, String key) {
        Object value = config.get(List.of(key));
        if (value == null) {
            return "";
        }
        if (!(value instanceof String)) {
            throw new IllegalArgumentException("Expected text for " + key);
        }
        return (String) value;
    }

    private static String metadataString(UnmodifiableConfig config, String key) {
        String metadata = optionalString(config, key);
        return metadata.isBlank() ? "(unknown)" : metadata;
    }

    private static List<String> readTags(Object value) {
        if (!(value instanceof List<?>)) {
            throw new IllegalArgumentException("Expected an array of tags");
        }
        List<String> tags = new ArrayList<>();
        for (Object tag : (List<?>) value) {
            if (!(tag instanceof String) || ((String) tag).isBlank()) {
                throw new IllegalArgumentException("Expected a non-empty text tag");
            }
            tags.add((String) tag);
        }
        return List.copyOf(tags);
    }

    private static Optional<List<PluginContext>> readContexts(UnmodifiableConfig fields, String key,
                                                               boolean registration) {
        Object value = fields.get(key);
        if (value == null) {
            return Optional.empty();
        }
        if (!(value instanceof List<?>)) {
            throw new IllegalArgumentException("Expected an array of context entries for " + key);
        }
        List<PluginContext> contexts = new ArrayList<>();
        Map<String, Set<Optional<String>>> portsByInterface = new HashMap<>();
        for (Object entry : (List<?>) value) {
            if (!(entry instanceof UnmodifiableConfig)) {
                throw new IllegalArgumentException("Expected a context entry for " + key);
            }
            PluginContext context = new PluginContext((UnmodifiableConfig) entry, registration);
            Optional<String> port = context.port().or(() -> registration ? Optional.of(ContextPool.DEFAULT_PORT) : Optional.empty());
            if (!portsByInterface.computeIfAbsent(context.interfaceName(), ignored -> new HashSet<>()).add(port)) {
                throw new IllegalArgumentException("Duplicate " + key + " entry for " + context.interfaceName()
                        + " on " + port.orElse("the first accessible port"));
            }
            contexts.add(context);
        }
        return Optional.of(List.copyOf(contexts));
    }
}
