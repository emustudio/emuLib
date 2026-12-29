/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.jcip.annotations.Immutable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/**
 * Description of a plugin: what it is, how it can be connected, and which settings it has.
 * <p>
 * emuStudio reads it from the plugin JAR without loading any class of the plugin. The descriptor is a YAML 1.2 file
 * {@value #RESOURCE}:
 * <pre>{@code
 * type: device                      # compiler, cpu, memory or device
 * pluginClass: net.emustudio.plugins.device.mits88sio.DeviceImpl
 * title: MITS 88-SIO
 * version: 2.0.0                    # a version which looks like a number must be in quotes: "2.0"
 * description: Serial interface board               # optional
 * documentationUrl: https://www.emustudio.net/docs  # optional
 * copyright: (c) Copyright 2006-2026, Peter Jakubčo # optional
 * category: communication           # required for devices, not allowed for other types
 *
 * provides:                         # optional; contexts which the plugin registers in the context pool
 *   - context: net.emustudio.emulib.plugin.device.DeviceContext
 *     id: port-a                    # optional, "default" if missing
 *     cellType: java.lang.Byte      # optional
 *     label: Serial port            # optional
 * requires:                         # optional; contexts which the plugin gets from the context pool
 *   - context: net.emustudio.plugins.cpu.intel8080.api.Context8080
 *     id: cpu                       # and the other keys as in "provides"
 *     optional: true                # optional, false if missing
 *
 * settings:                         # optional
 *   - name: input_file              # key in PluginSettings
 *     label: Input file             # shown in the Settings dialog
 *     type: file
 *     extensions: [txt]             # optional; only for files, without a leading dot
 *     default: "-"                  # optional; a plugin can treat "-" as the console
 *   - name: baud_rate
 *     label: Baud rate
 *     type: integer
 *     choices: [300, 1200, 9600]    # optional; the only allowed values
 *     default: 9600
 *     presets:                      # optional; values of other settings filled in with a choice
 *       "300": {port: 0x12}
 *   - name: port
 *     label: Port
 *     type: integer
 *     min: 0                        # optional; also max
 *     max: 0xFF
 *     format: hex                   # optional; shown as 0x10 instead of 16
 *     section: Connection with CPU  # optional; title of a group of settings
 *     default: 0x10
 *   - name: rom_images
 *     label: ROM images
 *     type: list
 *     itemType: file                # required for lists; any type but list
 * }</pre>
 * <ul>
 *     <li>{@link Type}, {@link Category} and {@link PluginSetting.Type} list the values of {@code type},
 *     {@code category} and the type of a setting. They are written in lower case.</li>
 *     <li>For a list, {@code choices} and {@code extensions} apply to each item, and {@code default} is a list.</li>
 *     <li>{@code min}, {@code max} and {@code format} are for integers and lists of integers.</li>
 *     <li>Dates and times have the ISO 8601 format, such as {@code 1975-01-31T23:59:59}.</li>
 *     <li>The pair of {@code context} and {@code id} must be unique in {@code provides} and in {@code requires}, and
 *     the names of settings must be unique.</li>
 *     <li>Unknown keys are errors.</li>
 * </ul>
 */
@Immutable
public final class PluginDescriptor {
    /**
     * Location of the descriptor in the plugin JAR.
     */
    public static final String RESOURCE = "META-INF/emustudio/plugin.yaml";

    private static final ClassValue<PluginDescriptor> BY_CLASS = new ClassValue<>() {
        @Override
        protected PluginDescriptor computeValue(Class<?> pluginClass) {
            return find(pluginClass);
        }
    };

    /**
     * Type of a plugin.
     */
    public enum Type {
        /**
         * Implements {@link net.emustudio.emulib.plugin.compiler.Compiler}.
         */
        COMPILER,
        /**
         * Implements {@link net.emustudio.emulib.plugin.cpu.CPU}.
         */
        CPU,
        /**
         * Implements {@link net.emustudio.emulib.plugin.memory.Memory}.
         */
        MEMORY,
        /**
         * Implements {@link net.emustudio.emulib.plugin.device.Device}.
         */
        DEVICE
    }

    /**
     * Category of a device. The schema editor groups devices by it.
     */
    public enum Category {
        /**
         * Buses and chipsets, which connect other devices.
         */
        BUS,
        /**
         * Devices which belong to the CPU, such as an interrupt controller or a timer.
         */
        CPU,
        /**
         * Disks, tapes and other storage.
         */
        STORAGE,
        /**
         * Serial and parallel ports, networks.
         */
        COMMUNICATION,
        /**
         * Terminals, screens and lamps.
         */
        DISPLAY,
        /**
         * Sound generators.
         */
        SOUND,
        /**
         * Keyboards, joysticks and switches.
         */
        INPUT,
        /**
         * Everything else.
         */
        OTHER
    }

    private final Type type;
    private final String pluginClass;
    private final String title;
    private final String version;
    private final String description;
    private final URI documentationUrl;
    private final String copyright;
    private final Category category;
    private final List<ContextDescriptor> provides;
    private final List<ContextDescriptor> requires;
    private final List<PluginSetting> settings;

    private PluginDescriptor(DescriptorMap fields) {
        fields.allowOnly("type", "pluginClass", "title", "version", "description", "documentationUrl", "copyright",
                "category", "provides", "requires", "settings");
        this.type = fields.getConstant("type", Type.class);
        this.pluginClass = fields.getJavaName("pluginClass");
        this.title = fields.getText("title");
        this.version = fields.getText("version");
        this.description = fields.getOptionalText("description").orElse(null);
        this.documentationUrl = readUrl(fields);
        this.copyright = fields.getOptionalText("copyright").orElse(null);
        this.category = readCategory(fields);
        this.provides = readUnique(fields, "provides", ContextDescriptor::provided, ContextDescriptor::toString);
        this.requires = readUnique(fields, "requires", ContextDescriptor::required, ContextDescriptor::toString);
        this.settings = readUnique(fields, "settings", PluginSetting::new, PluginSetting::getName);
        this.settings.forEach(setting -> setting.checkPresets(this.settings));
    }

    private static URI readUrl(DescriptorMap fields) {
        String url = fields.getOptionalText("documentationUrl").orElse(null);
        if (url == null) {
            return null;
        }
        try {
            URI uri = new URI(url);
            if (uri.getHost() != null && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))) {
                return uri;
            }
        } catch (URISyntaxException ignored) {
            // reported below
        }
        throw fields.invalid("documentationUrl", "must be a http or https address, but is " + url);
    }

    private Category readCategory(DescriptorMap fields) {
        if (type == Type.DEVICE) {
            return fields.getConstant("category", Category.class);
        }
        if (fields.get("category").isPresent()) {
            throw fields.invalid("category", "is allowed only for a device, not " + type.name().toLowerCase(Locale.ROOT));
        }
        return null;
    }

    private static <T> List<T> readUnique(DescriptorMap fields, String key, Function<DescriptorMap, T> reader,
                                          Function<T, String> toName) {
        List<T> elements = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (DescriptorMap element : fields.getMaps(key)) {
            T read = reader.apply(element);
            if (!names.add(toName.apply(read))) {
                throw fields.invalid(key, "has a duplicate: " + toName.apply(read));
            }
            elements.add(read);
        }
        return List.copyOf(elements);
    }

    /**
     * Reads the descriptor of a plugin class, from the JAR file which contains the class.
     * <p>
     * If the class was not loaded from a JAR, as in tests, the method looks for a descriptor which names the class in
     * all directories on the class path. A class whose superclass is the {@code pluginClass} has the same descriptor.
     *
     * @param pluginClass plugin class
     * @return descriptor; it is read only once
     * @throws IllegalArgumentException if the descriptor is missing or invalid, or if it describes another class. The
     *                                  message contains the file, the key and the reason.
     */
    public static PluginDescriptor forClass(Class<?> pluginClass) {
        return BY_CLASS.get(pluginClass);
    }

    /**
     * Reads the descriptor from a plugin JAR, without loading the plugin.
     *
     * @param jar path to the JAR file
     * @return descriptor
     * @throws IllegalArgumentException if the file cannot be read, or the descriptor is missing or invalid. The message
     *                                  contains the file, the key and the reason.
     */
    public static PluginDescriptor fromJar(Path jar) {
        String source = jar + "!/" + RESOURCE;
        try (JarFile file = new JarFile(jar.toFile())) {
            ZipEntry entry = file.getEntry(RESOURCE);
            if (entry == null) {
                throw new IllegalArgumentException("Missing plugin descriptor " + source);
            }
            try (InputStream input = file.getInputStream(entry)) {
                return parse(input, source);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read plugin descriptor " + source + ": " + e.getMessage(), e);
        }
    }

    /**
     * Parses the text of a descriptor.
     *
     * @param yaml   content of the descriptor
     * @param source name of the file, used in error messages
     * @return descriptor
     * @throws IllegalArgumentException if the descriptor is invalid. The message contains the source, the key and the
     *                                  reason.
     */
    public static PluginDescriptor parse(String yaml, String source) {
        try {
            return new PluginDescriptor(DescriptorMap.parse(yaml));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid plugin descriptor " + source + ": " + e.getMessage(), e);
        }
    }

    private static PluginDescriptor parse(InputStream input, String source) throws IOException {
        return parse(new String(input.readAllBytes(), StandardCharsets.UTF_8), source);
    }

    private static PluginDescriptor find(Class<?> pluginClass) {
        CodeSource source = pluginClass.getProtectionDomain().getCodeSource();
        if (source != null && source.getLocation() != null && "file".equals(source.getLocation().getProtocol())) {
            Path location;
            try {
                location = Path.of(source.getLocation().toURI());
            } catch (URISyntaxException e) {
                throw new IllegalArgumentException("Could not locate plugin class " + pluginClass.getName(), e);
            }
            if (Files.isRegularFile(location)) {
                PluginDescriptor descriptor = fromJar(location);
                if (!descriptor.describes(pluginClass)) {
                    throw new IllegalArgumentException("Plugin descriptor " + location + "!/" + RESOURCE
                            + " describes class " + descriptor.pluginClass + ", not " + pluginClass.getName());
                }
                return descriptor;
            }
        }
        return findInDirectories(pluginClass);
    }

    private static PluginDescriptor findInDirectories(Class<?> pluginClass) {
        // Directories with classes and with resources can be different, and there can be more plugins on the class path
        List<String> errors = new ArrayList<>();
        try {
            for (URL resource : Collections.list(classLoader(pluginClass).getResources(RESOURCE))) {
                if (!"file".equals(resource.getProtocol())) {
                    continue;
                }
                try (InputStream input = resource.openStream()) {
                    PluginDescriptor descriptor = parse(input, resource.getPath());
                    if (descriptor.describes(pluginClass)) {
                        return descriptor;
                    }
                } catch (IOException | IllegalArgumentException e) {
                    errors.add(e.getMessage());
                }
            }
        } catch (IOException e) {
            errors.add(e.getMessage());
        }
        throw new IllegalArgumentException("No plugin descriptor " + RESOURCE + " describes class "
                + pluginClass.getName() + (errors.isEmpty() ? "" : ". " + String.join("; ", errors)));
    }

    private static ClassLoader classLoader(Class<?> pluginClass) {
        ClassLoader loader = pluginClass.getClassLoader();
        return loader == null ? ClassLoader.getSystemClassLoader() : loader;
    }

    private boolean describes(Class<?> pluginClass) {
        for (Class<?> type = pluginClass; type != null; type = type.getSuperclass()) {
            if (type.getName().equals(this.pluginClass)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the type of the plugin.
     *
     * @return plugin type
     */
    public Type getType() {
        return type;
    }

    /**
     * Returns the full name of the class which emuStudio instantiates.
     *
     * @return name of the main class
     */
    public String getPluginClass() {
        return pluginClass;
    }

    /**
     * Returns the name of the plugin for users.
     *
     * @return title
     */
    public String getTitle() {
        return title;
    }

    /**
     * Returns the version of the plugin.
     *
     * @return version
     */
    public String getVersion() {
        return version;
    }

    /**
     * Returns a short description of the plugin.
     *
     * @return description, or empty if there is none
     */
    public Optional<String> getDescription() {
        return Optional.ofNullable(description);
    }

    /**
     * Returns the address of the documentation.
     *
     * @return http or https address, or empty if there is none
     */
    public Optional<URI> getDocumentationUrl() {
        return Optional.ofNullable(documentationUrl);
    }

    /**
     * Returns the copyright notice.
     *
     * @return copyright, or empty if there is none
     */
    public Optional<String> getCopyright() {
        return Optional.ofNullable(copyright);
    }

    /**
     * Returns the category of a device.
     *
     * @return category, or empty if the plugin is not a device
     */
    public Optional<Category> getCategory() {
        return Optional.ofNullable(category);
    }

    /**
     * Returns contexts which the plugin registers in the context pool.
     *
     * @return provided contexts, in the order of the descriptor
     */
    public List<ContextDescriptor> getProvides() {
        return provides;
    }

    /**
     * Returns contexts which the plugin gets from the context pool.
     *
     * @return required contexts, in the order of the descriptor
     */
    public List<ContextDescriptor> getRequires() {
        return requires;
    }

    /**
     * Returns all settings of the plugin.
     *
     * @return settings, in the order of the descriptor
     */
    public List<PluginSetting> getSettings() {
        return settings;
    }

    /**
     * Returns one setting.
     *
     * @param name name of the setting
     * @return setting, or empty if the plugin does not declare it
     */
    public Optional<PluginSetting> getSetting(String name) {
        return settings.stream().filter(setting -> setting.getName().equals(name)).findFirst();
    }

    @Override
    public String toString() {
        return title + " " + version;
    }
}
