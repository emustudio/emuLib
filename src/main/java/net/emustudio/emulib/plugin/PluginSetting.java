/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;

/** Describes the editable values for a setting stored by a plugin instance. */
public final class PluginSetting {
    public enum Type {
        STRING, BOOLEAN, INTEGER, FLOAT, LIST, TABLE, LOCAL_DATE, LOCAL_TIME, LOCAL_DATE_TIME, OFFSET_DATE_TIME;

        private boolean accepts(Object value) {
            switch (this) {
                case STRING: return value instanceof String;
                case BOOLEAN: return value instanceof Boolean;
                case INTEGER: return value instanceof Integer || value instanceof Long;
                case FLOAT: return value instanceof Double || value instanceof Float;
                case LIST: return value instanceof List<?>;
                case TABLE: return value instanceof UnmodifiableConfig;
                case LOCAL_DATE: return value instanceof LocalDate;
                case LOCAL_TIME: return value instanceof LocalTime;
                case LOCAL_DATE_TIME: return value instanceof LocalDateTime;
                case OFFSET_DATE_TIME: return value instanceof OffsetDateTime;
                default: throw new AssertionError(this);
            }
        }
    }

    private final String label;
    private final Type type;
    private final Object defaultValue;
    private final List<?> choices;
    private final Map<String, PluginSetting> keys;
    private final PluginSetting items;

    private PluginSetting(UnmodifiableConfig definition, String label) {
        this.label = label;
        this.type = Type.valueOf(PluginDescriptor.requiredString(definition, "type")
                .toUpperCase(Locale.ROOT).replace('-', '_'));
        this.keys = type == Type.TABLE ? readSettings(definition.get("keys")) : Map.of();
        this.items = type == Type.LIST ? new PluginSetting(asTable(definition.get("items"), "items"), "Item") : null;
        this.choices = readChoices(definition.get("choices"));
        Object value = definition.get("default");
        this.defaultValue = value == null ? null : edit(value, null);
    }

    static Map<String, PluginSetting> readSettings(Object value) {
        if (value == null) {
            return Map.of();
        }
        Map<String, PluginSetting> settings = new LinkedHashMap<>();
        asTable(value, "settings").valueMap().forEach((key, raw) -> {
            UnmodifiableConfig definition = asTable(raw, key);
            settings.put(key, new PluginSetting(definition, PluginDescriptor.requiredString(definition, "label")));
        });
        return Collections.unmodifiableMap(settings);
    }

    public String label() {
        return label;
    }

    public Type type() {
        return type;
    }

    public List<?> choices() {
        return choices;
    }

    /** Returns a copy of the declared default, or null when the user must enter a value. */
    public Object defaultValue() {
        return defaultValue == null ? null : edit(defaultValue, null);
    }

    /**
     * Validates an edit and returns the value to store. Existing table keys survive omission.
     * Undeclared keys can appear in the submitted text with their existing values.
     */
    public Object edit(Object value, Object previous) {
        return edit(value, previous, label);
    }

    private Object edit(Object value, Object previous, String path) {
        if (!type.accepts(value)) {
            throw new IllegalArgumentException(path + " expects " + type.name().toLowerCase(Locale.ROOT));
        }
        if (!choices.isEmpty() && choices.stream().noneMatch(choice -> sameValue(choice, value))) {
            throw new IllegalArgumentException(path + " must be one of " + choices);
        }
        if (type == Type.TABLE) {
            UnmodifiableConfig oldTable = previous instanceof UnmodifiableConfig ? (UnmodifiableConfig) previous : null;
            Config result = oldTable == null ? Config.inMemory() : Config.copy(oldTable);
            ((UnmodifiableConfig) value).valueMap().forEach((key, edited) -> {
                var location = List.of(key);
                Object old = result.get(location);
                PluginSetting declared = keys.get(key);
                if (declared != null) {
                    if (!result.contains(location) || !sameValue(edited, old)) {
                        result.set(location, declared.edit(edited, old, path + "." + key));
                    }
                } else if (!result.contains(location) || !sameValue(edited, old)) {
                    throw new IllegalArgumentException(path + "." + key + " is undeclared and read-only");
                }
            });
            return result;
        }
        if (type == Type.LIST) {
            List<?> list = (List<?>) value;
            List<?> oldList = previous instanceof List<?> ? (List<?>) previous : List.of();
            int[] previousEntries = matchListEntries(list, oldList, path);
            List<Object> result = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                Object old = previousEntries[i] >= 0 ? oldList.get(previousEntries[i]) : null;
                result.add(items.edit(list.get(i), old, path + "[" + i + "]"));
            }
            return result;
        }
        return value;
    }

    private int[] matchListEntries(List<?> edited, List<?> previous, String path) {
        int[] previousEntries = new int[edited.size()];
        Arrays.fill(previousEntries, -1);
        if (previous.stream().noneMatch(items::hasReadOnlyValues)) {
            for (int i = 0; i < Math.min(edited.size(), previous.size()); i++) {
                previousEntries[i] = i;
            }
            return previousEntries;
        }

        boolean[] used = new boolean[previous.size()];
        matchEntries(edited, previous, previousEntries, used, PluginSetting::sameValue, false);
        matchEntries(edited, previous, previousEntries, used, (edit, old) ->
                sameValue(items.declaredValues(edit), items.declaredValues(old))
                        && (!items.hasReadOnlyValues(edit) || items.validEdit(edit, old)), true);
        matchEntries(edited, previous, previousEntries, used, (edit, old) ->
                items.hasReadOnlyValues(edit) && items.validEdit(edit, old), true);

        long unmatched = Arrays.stream(previousEntries).filter(index -> index < 0).count();
        int remaining = -1;
        int remainingCount = 0;
        boolean hasReadOnlyValues = false;
        for (int i = 0; i < used.length; i++) {
            if (!used[i]) {
                remaining = i;
                remainingCount++;
                hasReadOnlyValues |= items.hasReadOnlyValues(previous.get(i));
            }
        }
        if (unmatched > 0 && hasReadOnlyValues) {
            if (unmatched != 1 || remainingCount != 1) {
                throw new IllegalArgumentException(path + " has ambiguous edits. Keep read-only keys with their list entries.");
            }
            for (int i = 0; i < previousEntries.length; i++) {
                if (previousEntries[i] < 0) {
                    previousEntries[i] = remaining;
                }
            }
        }
        return previousEntries;
    }

    private static void matchEntries(List<?> edited, List<?> previous, int[] matches, boolean[] used,
                                     BiPredicate<Object, Object> match, boolean unique) {
        for (int i = 0; i < edited.size(); i++) {
            if (matches[i] >= 0) {
                continue;
            }
            int found = -1;
            for (int j = 0; j < previous.size(); j++) {
                if (!used[j] && match.test(edited.get(i), previous.get(j))) {
                    if (found >= 0) {
                        found = -1;
                        break;
                    }
                    found = j;
                    if (!unique) {
                        break;
                    }
                }
            }
            if (found >= 0) {
                matches[i] = found;
                used[found] = true;
            }
        }
    }

    private boolean hasReadOnlyValues(Object value) {
        if (type == Type.TABLE && value instanceof UnmodifiableConfig) {
            return ((UnmodifiableConfig) value).valueMap().entrySet().stream().anyMatch(entry -> {
                PluginSetting declared = keys.get(entry.getKey());
                return declared == null || declared.hasReadOnlyValues(entry.getValue());
            });
        }
        return type == Type.LIST && value instanceof List<?> && ((List<?>) value).stream().anyMatch(items::hasReadOnlyValues);
    }

    private Object declaredValues(Object value) {
        if (type == Type.TABLE && value instanceof UnmodifiableConfig) {
            Config declared = Config.inMemory();
            ((UnmodifiableConfig) value).valueMap().forEach((key, raw) -> {
                if (keys.containsKey(key)) {
                    declared.set(List.of(key), keys.get(key).declaredValues(raw));
                }
            });
            return declared;
        }
        if (type == Type.LIST && value instanceof List<?>) {
            return ((List<?>) value).stream().map(items::declaredValues).collect(java.util.stream.Collectors.toList());
        }
        return value;
    }

    private boolean validEdit(Object edit, Object old) {
        try {
            edit(edit, old);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private List<?> readChoices(Object value) {
        if (value == null) {
            return List.of();
        }
        if (!(value instanceof List<?>) || type == Type.TABLE || type == Type.LIST
                || !((List<?>) value).stream().allMatch(type::accepts)) {
            throw new IllegalArgumentException("Expected choices of type " + type + " for " + label);
        }
        return List.copyOf((List<?>) value);
    }

    private static boolean sameValue(Object first, Object second) {
        if ((first instanceof Integer || first instanceof Long) && (second instanceof Integer || second instanceof Long)) {
            return ((Number) first).longValue() == ((Number) second).longValue();
        }
        return Objects.equals(first, second);
    }

    private static UnmodifiableConfig asTable(Object value, String key) {
        if (!(value instanceof UnmodifiableConfig)) {
            throw new IllegalArgumentException("Expected a table for " + key);
        }
        return (UnmodifiableConfig) value;
    }
}
