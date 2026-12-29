/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.PluginSetting;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Settings of one plugin. They are stored in the configuration of the computer.
 * <p>
 * Only settings declared in the {@link net.emustudio.emulib.plugin.PluginDescriptor plugin descriptor} can be used, with
 * their declared types. There are no nested settings; a setting can be a list.
 * <ul>
 *     <li>The user changes settings in the Settings dialog, which emuStudio builds from the descriptor. The changes are
 *     visible to the plugin at once, but plugins usually read their settings only when the computer is opened.</li>
 *     <li>A plugin can change its settings, too. The change is visible to the plugin at once, and it is saved. In
 *     {@link RunMode#isAutomation() automation} it is not saved.</li>
 *     <li>emuStudio stores the declared default values when the user adds the plugin to a computer, and when he saves
 *     the Settings dialog. Therefore, {@code get...} methods return only the stored value, and never the declared default.
 *     A setting can have no value, for example if it has no default or was removed. If the plugin needs the declared
 *     default then, it is in {@link PluginSetting#getDefault()}.</li>
 * </ul>
 * <p>
 * All methods can be called from any thread, and throw {@link IllegalArgumentException} if the setting is not declared.
 */
public interface PluginSettings {

    /**
     * Returns a stored value.
     *
     * @param name name of the setting
     * @param type Java type of the setting, see {@link PluginSetting.Type#getJavaType()}
     * @param <T>  Java type
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    <T> Optional<T> get(String name, Class<T> type);

    /**
     * Returns a stored list.
     *
     * @param name     name of the setting
     * @param itemType Java type of list items, see {@link PluginSetting#getItemType()}
     * @param <T>      Java type of list items
     * @return immutable list, or empty if there is no value
     * @throws IllegalArgumentException if the setting is not declared, or it is not a list of the given type
     */
    <T> Optional<List<T>> getList(String name, Class<T> itemType);

    /**
     * Stores a value.
     *
     * @param name  name of the setting
     * @param value any value accepted by {@link PluginSetting#convert(Object)}
     * @throws IllegalArgumentException if the setting is not declared, the value has a wrong type, or it is not one of the
     *                                  declared choices
     */
    void set(String name, Object value);

    /**
     * Removes the value of a setting. The declared default does not replace it.
     *
     * @param name name of the setting; nothing happens if it has no value
     * @throws IllegalArgumentException if the setting is not declared
     */
    void remove(String name);

    /**
     * Returns the value of a {@code string} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<String> getString(String name) {
        return get(name, String.class);
    }

    /**
     * Returns the value of an {@code integer} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, it is declared with another type, or the value does
     *                                  not fit in 32 bits
     */
    default Optional<Integer> getInt(String name) {
        return getLong(name).map(value -> {
            if (value != value.intValue()) {
                throw new IllegalArgumentException("Setting '" + name + "' does not fit in 32 bits: " + value);
            }
            return value.intValue();
        });
    }

    /**
     * Returns the value of an {@code integer} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<Long> getLong(String name) {
        return get(name, Long.class);
    }

    /**
     * Returns the value of a {@code float} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<Double> getDouble(String name) {
        return get(name, Double.class);
    }

    /**
     * Returns the value of a {@code boolean} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<Boolean> getBoolean(String name) {
        return get(name, Boolean.class);
    }

    /**
     * Returns the value of a {@code file} or {@code directory} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<Path> getPath(String name) {
        return get(name, Path.class);
    }

    /**
     * Returns the value of a {@code local_date} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<LocalDate> getLocalDate(String name) {
        return get(name, LocalDate.class);
    }

    /**
     * Returns the value of a {@code local_time} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<LocalTime> getLocalTime(String name) {
        return get(name, LocalTime.class);
    }

    /**
     * Returns the value of a {@code local_date_time} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<LocalDateTime> getLocalDateTime(String name) {
        return get(name, LocalDateTime.class);
    }

    /**
     * Returns the value of an {@code offset_date_time} setting.
     *
     * @param name name of the setting
     * @return value, or empty if there is none
     * @throws IllegalArgumentException if the setting is not declared, or it is declared with another type
     */
    default Optional<OffsetDateTime> getOffsetDateTime(String name) {
        return get(name, OffsetDateTime.class);
    }
}
