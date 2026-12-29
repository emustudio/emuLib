/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import net.emustudio.emulib.ui.Key;
import org.junit.Test;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class PluginSettingTest {

    @Test
    public void testDefaultsHaveJavaTypes() {
        assertDefault("abc", "type: string, default: abc");
        assertDefault(9600L, "type: integer, default: 9600");
        assertDefault(255L, "type: integer, default: 0xFF");
        assertDefault(1.5, "type: float, default: 1.5");
        assertDefault(2000.0, "type: float, default: 2000");
        assertDefault(true, "type: boolean, default: true");
        assertDefault(Path.of("a/b.txt"), "type: file, default: a/b.txt");
        assertDefault(Path.of("a"), "type: directory, default: a");
        assertDefault(LocalDate.of(1975, 1, 31), "type: local_date, default: 1975-01-31");
        assertDefault(LocalTime.of(23, 59, 59), "type: local_time, default: '23:59:59'");
        assertDefault(LocalDateTime.of(1975, 1, 31, 23, 59, 59), "type: local_date_time, default: '1975-01-31T23:59:59'");
        assertDefault(OffsetDateTime.parse("1975-01-31T23:59:59+01:00"),
                "type: offset_date_time, default: '1975-01-31T23:59:59+01:00'");
        assertDefault(Key.Code.PAGE_UP, "type: key, default: page up");
        assertDefault(List.of(Path.of("a"), Path.of("b")), "type: list, itemType: file, default: [a, b]");
    }

    @Test
    public void testMissingOptionalKeys() {
        PluginSetting setting = parse("type: string");

        assertEquals("x", setting.getName());
        assertEquals("X", setting.getLabel());
        assertEquals(Optional.empty(), setting.getDescription());
        assertEquals(PluginSetting.Type.STRING, setting.getType());
        assertEquals(PluginSetting.Type.STRING, setting.getItemType());
        assertEquals(List.of(), setting.getExtensions());
        assertEquals(List.of(), setting.getChoices());
        assertEquals(Optional.empty(), setting.getDefault());
    }

    @Test
    public void testDescription() {
        assertEquals(Optional.of("Even number"), parse("type: integer, description: Even number").getDescription());
        assertInvalid("type: integer, description: ' '", "'settings[0].description'");
    }

    @Test
    public void testChoices() {
        PluginSetting setting = parse("type: float, choices: [1, 2.5], default: 1");

        assertEquals(List.of(1.0, 2.5), setting.getChoices());
        assertEquals(1.0, setting.convert(1));
        assertEquals("Setting 'x' must be one of [1.0, 2.5], but is 3",
                assertThrows(IllegalArgumentException.class, () -> setting.convert(3)).getMessage());
    }

    @Test
    public void testChoicesAndExtensionsApplyToListItems() {
        PluginSetting numbers = parse("type: list, itemType: integer, choices: [1, 2]");
        assertEquals(PluginSetting.Type.INTEGER, numbers.getItemType());
        assertEquals(List.of(2L, 1L, 1L), numbers.convert(List.of(2, 1L, (short) 1)));
        assertThrows(IllegalArgumentException.class, () -> numbers.convert(List.of(1, 3)));

        assertEquals(List.of("rom", "bin"), parse("type: list, itemType: file, extensions: [rom, bin]").getExtensions());
    }

    @Test
    public void testItemLabelsDoNotLimitTheList() {
        PluginSetting setting = parse("type: list, itemType: file, itemLabels: [Drive A, Drive B]");

        assertEquals(List.of("Drive A", "Drive B"), setting.getItemLabels());
        assertEquals(List.of(Path.of(""), Path.of("b"), Path.of("c")), setting.convert(List.of("", "b", "c")));
    }

    @Test
    public void testConvertRejectsWrongTypes() {
        assertNotConvertible("type: string", 1);
        assertNotConvertible("type: integer", 1.0);
        assertNotConvertible("type: integer", "1");
        assertNotConvertible("type: float", "1.0");
        assertNotConvertible("type: boolean", "true");
        assertNotConvertible("type: file", 1);
        assertNotConvertible("type: local_date", "31. 1. 1975");
        assertNotConvertible("type: list, itemType: string", "a");
        assertNotConvertible("type: list, itemType: string", Arrays.asList("a", null));
        assertNotConvertible("type: string", null);
    }

    @Test
    public void testErrors() {
        assertInvalid("label: X", "'settings[0].type' is missing");
        assertInvalid("type: number", "'settings[0].type' is unknown: number");
        assertInvalid("type: integer, default: abc", "'settings[0].default' must be of type integer, but is abc");
        assertInvalid("type: integer, choices: [1, b]", "'settings[0].choices[1]' must be of type integer, but is b");
        assertInvalid("type: integer, choices: [1], default: 2", "'settings[0].default' must be one of [1], but is 2");
        assertInvalid("type: string, extensions: [txt]", "'settings[0].extensions' is allowed only for files");
        assertInvalid("type: file, extensions: [.txt]", "'settings[0].extensions' must contain texts without a leading dot");
        assertInvalid("type: string, itemType: string", "'settings[0].itemType' is allowed only for type list");
        assertInvalid("type: list", "'settings[0].itemType' is missing");
        assertInvalid("type: list, itemType: list", "'settings[0].itemType' must not be list");
        assertInvalid("type: list, itemType: string, default: a", "'settings[0].default' must be of type list, but is a");
        assertInvalid("type: file, itemLabels: [A]", "'settings[0].itemLabels' is allowed only for type list");
        assertInvalid("type: list, itemType: string, itemLabels: [A, ' ']", "'settings[0].itemLabels' must contain texts");
        assertInvalid("type: list, itemType: local_date, itemLabels: [A]",
                "'settings[0].itemLabels' is not allowed for items of type local_date");
        assertInvalid("type: list, itemType: integer, choices: [1], itemLabels: [A]",
                "'settings[0].itemLabels' is not allowed together with choices");
        assertInvalid("type: string, tooltip: a", "'settings[0].tooltip' is not a known key");
    }

    @Test
    public void testNumbersInRange() {
        PluginSetting setting = parse("type: integer, min: 0x10, max: 0xFF, format: hex");
        assertEquals(Optional.of(16L), setting.getMin());
        assertEquals(Optional.of(255L), setting.getMax());
        assertTrue(setting.isHexadecimal());
        assertEquals(16L, setting.convert(16));
        String message = assertThrows(IllegalArgumentException.class, () -> setting.convert(256)).getMessage();
        assertEquals("Setting 'x' must be between 0x10 and 0xFF, but is 0x100", message);

        assertNotConvertible("type: integer, min: 1", 0);
        assertNotConvertible("type: integer, max: 1", 2);
        assertNotConvertible("type: list, itemType: integer, max: 1", List.of(1, 2));
        assertEquals(List.of(0L, 5L), parse("type: list, itemType: integer, itemLabels: [A, B], min: 4")
                .convert(List.of(0, 5)));
        assertInvalid("type: string, min: 1", "'settings[0].min' is allowed only for integers");
        assertInvalid("type: string, format: hex", "'settings[0].format' is allowed only for integers");
        assertInvalid("type: integer, format: oct", "'settings[0].format' is unknown: oct");
        assertInvalid("type: integer, min: 2, max: 1", "'settings[0].min' must not be greater than max");
        assertInvalid("type: integer, min: 2, default: 1", "'settings[0].default' must be at least 2, but is 1");
    }

    @Test
    public void testChoicesMustBeInRange() {
        assertEquals(List.of(1L, 100L), parse("type: integer, choices: [1, 100], min: 1, max: 100").getChoices());

        assertInvalid("type: integer, choices: [1, 300], max: 100",
                "'settings[0].choices[1]' must be at most 100, but is 300");
        assertInvalid("type: list, itemType: integer, choices: [0x0F, 0x10], min: 0x10, format: hex",
                "'settings[0].choices[0]' must be at least 0x10, but is 0x0F");
    }

    @Test
    public void testPresets() {
        String port = "}, {name: port, label: Port, type: integer, max: 0xFF";
        PluginSetting setting = parse("type: string, section: Ports, choices: [a, b], presets: {a: {port: 0x10}}" + port);
        assertEquals(Optional.of("Ports"), setting.getSection());
        assertEquals(Map.of("port", 16), setting.getPreset("a"));
        assertEquals(Map.of(), setting.getPreset("b"));

        assertInvalid("type: string, choices: [a], presets: {b: {port: 1}}" + port,
                "'settings[0].presets.b' is not one of the choices");
        assertInvalid("type: string, choices: [a], presets: {a: {x: 1}}" + port, "is not another setting");
        assertInvalid("type: string, choices: [a], presets: {a: {port: 0x100}}" + port, "must be at most 255");
    }

    @Test
    public void testListInPresetCannotBeChanged() {
        String ports = "}, {name: ports, label: Ports, type: list, itemType: integer";
        PluginSetting setting = parse("type: string, choices: [a], presets: {a: {ports: [1, 2]}}" + ports);

        List<?> preset = (List<?>) setting.getPreset("a").get("ports");
        assertThrows(UnsupportedOperationException.class, () -> preset.remove(0));
        assertEquals(List.of(1, 2), preset);

        assertInvalid("type: string, choices: [a], presets: {a: {ports: [1, null]}}" + ports,
                "must be of type integer, but is null");
    }

    private static void assertDefault(Object expected, String fields) {
        assertEquals(Optional.of(expected), parse(fields).getDefault());
    }

    private static void assertNotConvertible(String fields, Object value) {
        PluginSetting setting = parse(fields);
        assertThrows(IllegalArgumentException.class, () -> setting.convert(value));
    }

    private static void assertInvalid(String fields, String reason) {
        String message = assertThrows(IllegalArgumentException.class, () -> parse(fields)).getMessage();
        assertTrue(message, message.contains(reason));
    }

    private static PluginSetting parse(String fields) {
        String label = fields.startsWith("label") ? "" : "label: X, ";
        return PluginDescriptor.parse("type: memory\npluginClass: a.Memory\ntitle: Memory\nversion: 1.0.0\n"
                + "settings: [{name: x, " + label + fields + "}]\n", "plugin.yaml").getSettings().get(0);
    }
}
