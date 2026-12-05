/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.util.List;
import java.util.regex.Pattern;

/** One context registration or lookup declared in a plugin descriptor. */
public final class PluginContext {
    private static final Pattern JAVA_NAME = Pattern.compile(
            "\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*(\\.\\p{javaJavaIdentifierStart}\\p{javaJavaIdentifierPart}*)+");

    private final String interfaceName;
    private final int index;
    private final String cellType;
    private final String readType;
    private final String writeType;
    private final String label;
    private final boolean optional;

    PluginContext(UnmodifiableConfig config, boolean registration) {
        interfaceName = javaName(PluginDescriptor.requiredString(config, "interface"));
        Object value = config.get("index");
        if (!(value instanceof Integer || value instanceof Long)
                || ((Number) value).longValue() < (registration ? 0 : -1)
                || ((Number) value).longValue() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Expected "
                    + (registration ? "a nonnegative registration index" : "a lookup index of -1 or greater")
                    + " for " + interfaceName);
        }
        index = ((Number) value).intValue();
        cellType = optionalJavaName(config, "cellType");
        readType = optionalJavaName(config, "readType");
        writeType = optionalJavaName(config, "writeType");
        label = PluginDescriptor.optionalString(config, "label");
        Object optionalValue = config.get("optional");
        if (optionalValue != null && (registration || !(optionalValue instanceof Boolean))) {
            throw new IllegalArgumentException("Optional is a boolean on context lookups");
        }
        optional = Boolean.TRUE.equals(optionalValue);
    }

    public String interfaceName() {
        return interfaceName;
    }

    public int index() {
        return index;
    }

    public String cellType() {
        return cellType;
    }

    public String readType() {
        return readType;
    }

    public String writeType() {
        return writeType;
    }

    public String label() {
        return label.isEmpty() ? interfaceName.substring(interfaceName.lastIndexOf('.') + 1) : label;
    }

    public boolean optional() {
        return optional;
    }

    public String lookupDescription() {
        String selection = index == -1 ? "first accessible" : "index " + index;
        var types = List.of(cellType, readType, writeType);
        var details = new java.util.ArrayList<String>();
        String[] kind = {"cell", "read", "write"};
        for (int i = 0; i < kind.length; i++) {
            String type = types.get(i);
            if (!type.isEmpty()) {
                details.add(kind[i] + " " + type.substring(type.lastIndexOf('.') + 1));
            }
        }
        details.add(selection);
        return label() + " (" + String.join(", ", details) + ")";
    }

    static String javaName(String name) {
        if (!JAVA_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Expected a fully qualified Java name: " + name);
        }
        return name;
    }

    private static String optionalJavaName(UnmodifiableConfig config, String key) {
        String name = PluginDescriptor.optionalString(config, key);
        return name.isEmpty() ? name : javaName(name);
    }
}
