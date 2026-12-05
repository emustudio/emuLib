/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import org.junit.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

public class PluginSettingTest {
    private static final String ORIGINAL = "[{ name = \"alpha\", legacy = 1 }, { name = \"beta\", legacy = 2 }]";

    @Test
    public void movingTableEntriesKeepsReadOnlyValuesWithTheirOriginalEntry() throws Exception {
        PluginSetting definition = tableList();
        Object previous = parseValue(ORIGINAL);

        assertEquals(List.of(2, 1), legacyValues(definition.edit(
                parseValue("[{ name = \"beta\" }, { name = \"alpha\" }]"), previous)));
        assertEquals(List.of(2, 1), legacyValues(definition.edit(
                parseValue("[{ name = \"updated\", legacy = 2 }, { name = \"alpha\", legacy = 1 }]"), previous)));
        assertEquals(List.of(1, 2), legacyValues(definition.edit(
                parseValue("[{ name = \"beta\", legacy = 1 }, { name = \"alpha\", legacy = 2 }]"), previous)));
        assertEquals(List.of(1), legacyValues(definition.edit(
                parseValue("[{ name = \"beta\", legacy = 1 }]"), previous)));
        assertEquals(List.of(1, 2), legacyValues(previous));
    }

    @Test
    public void rejectsAmbiguousListEditsAndNewUndeclaredKeys() throws Exception {
        PluginSetting definition = tableList();
        Object previous = parseValue(ORIGINAL);
        assertThrows(IllegalArgumentException.class, () -> definition.edit(
                parseValue("[{ name = \"first\" }, { name = \"second\" }]"), previous));
        assertThrows(IllegalArgumentException.class, () -> definition.edit(
                parseValue("[{ name = \"alpha\", legacy = 99 }, { name = \"beta\", legacy = 2 }]"), previous));
        assertThrows(IllegalArgumentException.class, () -> definition.edit(
                parseValue("[{ name = 3 }]"), null));
    }

    @Test
    public void rejectsDescriptorsWithMissingOrNonSequentialIndexes() {
        assertThrows(IOException.class, () -> descriptor(
                "[[requires]]\ninterface = \"example.Context\""));
        assertThrows(IOException.class, () -> descriptor(
                "[[provides]]\ninterface = \"example.Context\"\nindex = 1"));
    }

    private static PluginSetting tableList() throws IOException {
        return descriptor("[settings.entries]\nlabel = \"Entries\"\ntype = \"list\"\n"
                + "[settings.entries.items]\ntype = \"table\"\n"
                + "[settings.entries.items.keys.name]\nlabel = \"Name\"\ntype = \"string\"")
                .settings().get("entries");
    }

    private static PluginDescriptor descriptor(String declarations) throws IOException {
        return PluginDescriptor.parse(new StringReader(
                "pluginClass = \"example.Root\"\ntype = \"device\"\ntitle = \"Example\"\n" + declarations));
    }

    private static Object parseValue(String text) {
        return new TomlParser().parse("value = " + text).get("value");
    }

    private static List<Integer> legacyValues(Object value) {
        return ((List<?>) value).stream().map(table -> ((UnmodifiableConfig) table).getInt("legacy"))
                .collect(Collectors.toList());
    }
}
