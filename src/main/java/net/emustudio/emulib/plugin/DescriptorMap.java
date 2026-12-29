/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import org.snakeyaml.engine.v2.schema.CoreSchema;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Typed access to one map in a plugin descriptor. Errors name the place of the invalid key.
 */
final class DescriptorMap {
    private static final Pattern JAVA_NAME = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$]*(\\.[\\p{L}_$][\\p{L}\\p{N}_$]*)*");

    private final Map<?, ?> values;
    private final String path;

    private DescriptorMap(Object value, String path) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException((path.isEmpty() ? "the descriptor" : "'" + path + "'")
                    + " must be a map of keys and values");
        }
        this.values = (Map<?, ?>) value;
        this.path = path;
    }

    static DescriptorMap parse(String yaml) {
        LoadSettings settings = LoadSettings.builder()
                .setSchema(new CoreSchema())
                .setMaxAliasesForCollections(0)     // an alias can make a map or a list contain itself
                .build();
        try {
            return new DescriptorMap(new Load(settings).loadFromString(yaml), "");
        } catch (YamlEngineException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    void allowOnly(String... keys) {
        List<String> allowed = Arrays.asList(keys);
        for (Object key : values.keySet()) {
            if (!(key instanceof String) || !allowed.contains(key)) {
                throw invalid(String.valueOf(key), "is not a known key; expected one of " + String.join(", ", allowed));
            }
        }
    }

    Optional<Object> get(String key) {
        return Optional.ofNullable(values.get(key));
    }

    String getText(String key) {
        return getOptionalText(key).orElseThrow(() -> missing(key));
    }

    Optional<String> getOptionalText(String key) {
        return get(key).map(value -> {
            if (!(value instanceof String)) {
                throw invalid(key, "must be a text, but is " + value + "; put it in quotes");
            }
            if (((String) value).isBlank()) {
                throw invalid(key, "must not be blank");
            }
            return (String) value;
        });
    }

    String getJavaName(String key) {
        return getOptionalJavaName(key).orElseThrow(() -> missing(key));
    }

    Optional<String> getOptionalJavaName(String key) {
        Optional<String> name = getOptionalText(key);
        if (name.isPresent() && !JAVA_NAME.matcher(name.get()).matches()) {
            throw invalid(key, "must be a full name of a Java class, but is " + name.get());
        }
        return name;
    }

    boolean getBoolean(String key, boolean defaultValue) {
        Object value = values.get(key);
        if (value != null && !(value instanceof Boolean)) {
            throw invalid(key, "must be true or false, but is " + value);
        }
        return value == null ? defaultValue : (Boolean) value;
    }

    <E extends Enum<E>> E getConstant(String key, Class<E> type) {
        String name = getText(key);
        for (E constant : type.getEnumConstants()) {
            if (constant.name().toLowerCase(Locale.ROOT).equals(name)) {
                return constant;
            }
        }
        throw invalid(key, "is unknown: " + name + "; expected one of " + Arrays.stream(type.getEnumConstants())
                .map(constant -> constant.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
    }

    List<?> getList(String key) {
        Object value = values.get(key);
        if (value != null && !(value instanceof List)) {
            throw invalid(key, "must be a list, but is " + value);
        }
        return value == null ? List.of() : (List<?>) value;
    }

    List<DescriptorMap> getMaps(String key) {
        List<DescriptorMap> maps = new ArrayList<>();
        for (Object element : getList(key)) {
            maps.add(new DescriptorMap(element, pathOf(key) + "[" + maps.size() + "]"));
        }
        return maps;
    }

    Optional<DescriptorMap> getMap(String key) {
        return get(key).map(value -> new DescriptorMap(value, pathOf(key)));
    }

    /**
     * @return keys in the order of the descriptor
     * @throws IllegalArgumentException if a key is not a text
     */
    List<String> getKeys() {
        List<String> keys = new ArrayList<>();
        for (Object key : values.keySet()) {
            if (!(key instanceof String)) {
                throw invalid(String.valueOf(key), "must be a text; put it in quotes");
            }
            keys.add((String) key);
        }
        return keys;
    }

    IllegalArgumentException missing(String key) {
        return invalid(key, "is missing");
    }

    IllegalArgumentException invalid(String key, String reason) {
        return new IllegalArgumentException("'" + pathOf(key) + "' " + reason);
    }

    private String pathOf(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }
}
