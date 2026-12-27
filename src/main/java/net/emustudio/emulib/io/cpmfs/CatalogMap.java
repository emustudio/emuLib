/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.schema.CoreSchema;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Typed access to one map of a YAML disk format catalog. Errors name the place of the invalid key in the file.
 */
final class CatalogMap {
    private final Map<?, ?> values;
    private final String path;

    private CatalogMap(Object value, String path) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException((path.isEmpty() ? "The catalog" : "'" + path + "'") + " must be a map");
        }
        this.values = (Map<?, ?>) value;
        this.path = path;
    }

    static CatalogMap parse(String yaml) {
        // the core schema reads hexadecimal numbers; the default one reads them as strings
        LoadSettings settings = LoadSettings.builder()
                .setSchema(new CoreSchema())
                .setMaxAliasesForCollections(0)     // an alias can make a map or a list contain itself
                .build();
        Object root = new Load(settings).loadFromString(yaml);
        return new CatalogMap(root == null ? Map.of() : root, "");
    }

    String getString(String key) {
        return optional(key, String.class).orElseThrow(() -> missing(key));
    }

    int getInt(String key) {
        return getOptionalInt(key).orElseThrow(() -> missing(key));
    }

    CatalogMap getMap(String key) {
        return new CatalogMap(optional(key, Object.class).orElseThrow(() -> missing(key)), pathOf(key));
    }

    Optional<String> getOptionalString(String key) {
        return optional(key, String.class);
    }

    Optional<Boolean> getOptionalBoolean(String key) {
        return optional(key, Boolean.class);
    }

    OptionalInt getOptionalInt(String key) {
        return optional(key, Integer.class).map(OptionalInt::of).orElseGet(OptionalInt::empty);
    }

    List<Integer> getIntegers(String key) {
        List<Integer> integers = new ArrayList<>();
        for (Object element : optional(key, List.class).orElse(List.of())) {
            if (!(element instanceof Integer)) {
                throw new IllegalArgumentException("'" + pathOf(key) + "' must be a list of integers, but has " + element);
            }
            integers.add((Integer) element);
        }
        return integers;
    }

    List<CatalogMap> getMaps(String key) {
        List<CatalogMap> maps = new ArrayList<>();
        for (Object element : optional(key, List.class).orElse(List.of())) {
            maps.add(new CatalogMap(element, pathOf(key) + "[" + maps.size() + "]"));
        }
        return maps;
    }

    private <T> Optional<T> optional(String key, Class<T> type) {
        Object value = values.get(key);
        if (value != null && !type.isInstance(value)) {
            throw new IllegalArgumentException("'" + pathOf(key) + "' must be of type "
                    + type.getSimpleName().toLowerCase() + ", but is " + value);
        }
        return Optional.ofNullable(type.cast(value));
    }

    private IllegalArgumentException missing(String key) {
        return new IllegalArgumentException("'" + pathOf(key) + "' is missing");
    }

    private String pathOf(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }
}
