/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.jcip.annotations.Immutable;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * A setting which a plugin declares in its {@link PluginDescriptor}.
 * <p>
 * emuStudio builds the Settings dialog from these declarations. Values are stored in the computer configuration, and the
 * plugin accesses them through {@link net.emustudio.emulib.application.PluginSettings}.
 */
@Immutable
public final class PluginSetting {

    /**
     * Type of a setting. In the descriptor, names are in lower case.
     */
    public enum Type {
        /**
         * Any text.
         */
        STRING(String.class),
        /**
         * Signed 64-bit integer.
         */
        INTEGER(Long.class),
        /**
         * 64-bit floating-point number. Integers are accepted too.
         */
        FLOAT(Double.class),
        /**
         * {@code true} or {@code false}.
         */
        BOOLEAN(Boolean.class),
        /**
         * Path to a file. The file does not have to exist.
         */
        FILE(Path.class),
        /**
         * Path to a directory. The directory does not have to exist.
         */
        DIRECTORY(Path.class),
        /**
         * Date without a time zone, such as {@code 1975-01-31}.
         */
        LOCAL_DATE(LocalDate.class),
        /**
         * Time without a time zone, such as {@code 23:59:59}.
         */
        LOCAL_TIME(LocalTime.class),
        /**
         * Date and time without a time zone, such as {@code 1975-01-31T23:59:59}.
         */
        LOCAL_DATE_TIME(LocalDateTime.class),
        /**
         * Date and time with a time zone, such as {@code 1975-01-31T23:59:59+01:00}.
         */
        OFFSET_DATE_TIME(OffsetDateTime.class),
        /**
         * List of values of one other type, see {@link PluginSetting#getItemType()}.
         */
        LIST(List.class);

        private final Class<?> javaType;

        Type(Class<?> javaType) {
            this.javaType = javaType;
        }

        /**
         * Returns the Java type of values.
         *
         * @return Java class
         */
        public Class<?> getJavaType() {
            return javaType;
        }

        private boolean hasEmptyValue() {
            switch (this) {
                case STRING:
                case INTEGER:
                case FLOAT:
                case BOOLEAN:
                case FILE:
                case DIRECTORY:
                    return true;
                default:
                    return false;
            }
        }

        private Object convert(Object value) {
            if (javaType.isInstance(value)) {
                return value;
            }
            if (this == INTEGER && isInteger(value)) {
                return ((Number) value).longValue();
            }
            if (this == FLOAT && (isInteger(value) || value instanceof Float)) {
                return ((Number) value).doubleValue();
            }
            if (value instanceof String) {
                String text = (String) value;
                switch (this) {
                    case FILE:
                    case DIRECTORY:
                        return Path.of(text);
                    case LOCAL_DATE:
                        return parse(text, LocalDate::parse);
                    case LOCAL_TIME:
                        return parse(text, LocalTime::parse);
                    case LOCAL_DATE_TIME:
                        return parse(text, LocalDateTime::parse);
                    case OFFSET_DATE_TIME:
                        return parse(text, OffsetDateTime::parse);
                    default:
                        break;
                }
            }
            throw mismatch(value);
        }

        private Object parse(String text, Function<String, ?> parser) {
            try {
                return parser.apply(text);
            } catch (DateTimeParseException e) {
                throw mismatch(text);
            }
        }

        private IllegalArgumentException mismatch(Object value) {
            return new IllegalArgumentException("must be of type " + this + ", but is " + value);
        }

        private static boolean isInteger(Object value) {
            return value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte;
        }

        /**
         * Returns the name used in the descriptor.
         *
         * @return name in lower case
         */
        @Override
        public String toString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final String name;
    private final String label;
    private final String description;
    private final Type type;
    private final Type itemType;
    private final List<String> extensions;
    private final List<Object> choices;
    private final List<String> itemLabels;
    private final Object defaultValue;

    PluginSetting(DescriptorMap fields) {
        fields.allowOnly("name", "label", "description", "type", "itemType", "extensions", "choices", "itemLabels",
                "default");
        this.name = fields.getText("name");
        this.label = fields.getText("label");
        this.description = fields.getOptionalText("description").orElse(null);
        this.type = fields.getConstant("type", Type.class);
        this.itemType = readItemType(fields);
        this.extensions = readExtensions(fields);
        this.choices = readChoices(fields);
        this.itemLabels = readItemLabels(fields);
        this.defaultValue = fields.get("default").map(value -> {
            try {
                return convertValue(value);
            } catch (IllegalArgumentException e) {
                throw fields.invalid("default", e.getMessage());
            }
        }).orElse(null);
    }

    private Type readItemType(DescriptorMap fields) {
        if (type != Type.LIST) {
            if (fields.get("itemType").isPresent()) {
                throw fields.invalid("itemType", "is allowed only for type list, not " + type);
            }
            return type;
        }
        Type itemType = fields.getConstant("itemType", Type.class);
        if (itemType == Type.LIST) {
            throw fields.invalid("itemType", "must not be list");
        }
        return itemType;
    }

    private List<String> readExtensions(DescriptorMap fields) {
        List<String> extensions = new ArrayList<>();
        for (Object extension : fields.getList("extensions")) {
            if (itemType != Type.FILE) {
                throw fields.invalid("extensions", "is allowed only for files, not " + itemType);
            }
            if (!(extension instanceof String) || ((String) extension).isBlank() || ((String) extension).startsWith(".")) {
                throw fields.invalid("extensions", "must contain texts without a leading dot, but has " + extension);
            }
            extensions.add((String) extension);
        }
        return List.copyOf(extensions);
    }

    private List<Object> readChoices(DescriptorMap fields) {
        List<Object> choices = new ArrayList<>();
        for (Object choice : fields.getList("choices")) {
            try {
                choices.add(itemType.convert(choice));
            } catch (IllegalArgumentException e) {
                throw fields.invalid("choices[" + choices.size() + "]", e.getMessage());
            }
        }
        return List.copyOf(choices);
    }

    private List<String> readItemLabels(DescriptorMap fields) {
        List<String> labels = new ArrayList<>();
        for (Object label : fields.getList("itemLabels")) {
            if (type != Type.LIST) {
                throw fields.invalid("itemLabels", "is allowed only for type list, not " + type);
            }
            if (!itemType.hasEmptyValue()) {
                throw fields.invalid("itemLabels", "is not allowed for items of type " + itemType);
            }
            if (!choices.isEmpty()) {
                throw fields.invalid("itemLabels", "is not allowed together with choices");
            }
            if (!(label instanceof String) || ((String) label).isBlank()) {
                throw fields.invalid("itemLabels", "must contain texts which are not blank, but has " + label);
            }
            labels.add((String) label);
        }
        return List.copyOf(labels);
    }

    /**
     * Returns the key of the setting.
     *
     * @return name, unique in the plugin
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the name of the setting for users.
     *
     * @return label
     */
    public String getLabel() {
        return label;
    }

    /**
     * Returns an explanation of the setting for users, such as allowed values or when the setting is used. The Settings
     * dialog shows it in a less visible color below the label.
     *
     * @return description, or empty if there is none
     */
    public Optional<String> getDescription() {
        return Optional.ofNullable(description);
    }

    /**
     * Returns the type of the setting.
     *
     * @return type
     */
    public Type getType() {
        return type;
    }

    /**
     * Returns the type of list items.
     *
     * @return type of one item if the setting is a list, otherwise the same as {@link #getType()}
     */
    public Type getItemType() {
        return itemType;
    }

    /**
     * Returns file extensions offered when the user looks for a file.
     *
     * @return extensions without a leading dot; empty if any file is suitable or the setting is not a file
     */
    public List<String> getExtensions() {
        return extensions;
    }

    /**
     * Returns the only values the user can choose from. If the setting is a list, they are the choices for each item.
     *
     * @return allowed values of the Java type of {@link #getItemType()}; empty if any value is allowed
     */
    public List<Object> getChoices() {
        return choices;
    }

    /**
     * Returns names of positions in the list, if each position has its own meaning, such as a disk drive. The item at index
     * 0 belongs to the first label, and so on.
     * <p>
     * The Settings dialog then shows one row for each label, and the user sets or clears the rows; clearing one does not
     * move the others. Cleared items at the end are not stored. A cleared item before a set one is stored as an empty text
     * or path, {@code false} or {@code 0}, so the plugin must handle it as a missing item.
     * <p>
     * The labels do not limit the length of the list; {@link #convert(Object)} accepts a longer one.
     *
     * @return labels; empty if the user adds and removes items freely, or the setting is not a list
     */
    public List<String> getItemLabels() {
        return itemLabels;
    }

    /**
     * Returns the declared default value. emuStudio writes it to the configuration when the plugin is added to a computer.
     *
     * @return value as returned by {@link #convert(Object)}, or empty if there is no default
     */
    public Optional<Object> getDefault() {
        return Optional.ofNullable(defaultValue);
    }

    /**
     * Checks a value and converts it to the Java type of the setting.
     * <p>
     * Besides values of {@link Type#getJavaType()}, it accepts:
     * <ul>
     *     <li>{@code Byte}, {@code Short} and {@code Integer} for an integer; these, {@code Long} and {@code Float} for a
     *     float,</li>
     *     <li>text for files, directories, and for dates and times in the ISO 8601 format.</li>
     * </ul>
     *
     * @param value value to check
     * @return value of the Java type of the setting; a list is immutable
     * @throws IllegalArgumentException if the value has a wrong type, or it is not one of {@link #getChoices()}
     */
    public Object convert(Object value) {
        try {
            return convertValue(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Setting '" + name + "' " + e.getMessage(), e);
        }
    }

    private Object convertValue(Object value) {
        if (type != Type.LIST) {
            return convertItem(value);
        }
        if (!(value instanceof List)) {
            throw type.mismatch(value);
        }
        List<Object> items = new ArrayList<>();
        for (Object item : (List<?>) value) {
            items.add(convertItem(item));
        }
        return List.copyOf(items);
    }

    private Object convertItem(Object value) {
        Object converted = itemType.convert(value);
        if (!choices.isEmpty() && !choices.contains(converted)) {
            throw new IllegalArgumentException("must be one of " + choices + ", but is " + value);
        }
        return converted;
    }

    @Override
    public String toString() {
        return name + " (" + type + ")";
    }
}
