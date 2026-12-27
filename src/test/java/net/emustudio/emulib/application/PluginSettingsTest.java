/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.PluginDescriptor;
import org.junit.Test;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class PluginSettingsTest {
    private final PluginSettings settings = new InMemoryPluginSettings(PluginDescriptor.parse(
            "type: memory\npluginClass: a.Memory\ntitle: Memory\nversion: 1.0.0\n"
                    + "settings:\n"
                    + "  - {name: text, label: Text, type: string, default: abc}\n"
                    + "  - {name: size, label: Size, type: integer}\n"
                    + "  - {name: speed, label: Speed, type: float}\n"
                    + "  - {name: fast, label: Fast, type: boolean}\n"
                    + "  - {name: rom, label: ROM, type: file}\n"
                    + "  - {name: images, label: Images, type: list, itemType: file}\n"
                    + "  - {name: date, label: Date, type: local_date}\n"
                    + "  - {name: time, label: Time, type: local_time}\n"
                    + "  - {name: local, label: Local, type: local_date_time}\n"
                    + "  - {name: offset, label: Offset, type: offset_date_time}\n", "test"));

    @Test
    public void testDefaultIsNotReturned() {
        assertEquals(Optional.empty(), settings.getString("text"));
    }

    @Test
    public void testTypedGetters() {
        OffsetDateTime offset = OffsetDateTime.parse("1975-01-31T10:00:00+01:00");
        settings.set("text", "x");
        settings.set("size", 1024);
        settings.set("speed", 2000);
        settings.set("fast", true);
        settings.set("rom", "a/b.rom");
        settings.set("images", List.of("1.img", Path.of("2.img")));
        settings.set("date", LocalDate.EPOCH);
        settings.set("time", LocalTime.NOON);
        settings.set("local", LocalDate.EPOCH.atStartOfDay());
        settings.set("offset", offset);

        assertEquals(Optional.of("x"), settings.getString("text"));
        assertEquals(Optional.of(1024), settings.getInt("size"));
        assertEquals(Optional.of(1024L), settings.getLong("size"));
        assertEquals(Optional.of(2000.0), settings.getDouble("speed"));
        assertEquals(Optional.of(true), settings.getBoolean("fast"));
        assertEquals(Optional.of(Path.of("a/b.rom")), settings.getPath("rom"));
        assertEquals(Optional.of(List.of(Path.of("1.img"), Path.of("2.img"))), settings.getList("images", Path.class));
        assertEquals(Optional.of(LocalDate.EPOCH), settings.getLocalDate("date"));
        assertEquals(Optional.of(LocalTime.NOON), settings.getLocalTime("time"));
        assertEquals(Optional.of(LocalDateTime.of(1970, 1, 1, 0, 0)), settings.getLocalDateTime("local"));
        assertEquals(Optional.of(offset), settings.getOffsetDateTime("offset"));
    }

    @Test
    public void testGetIntDoesNotCutTheValue() {
        settings.set("size", 1L << 32);

        assertEquals(Optional.of(1L << 32), settings.getLong("size"));
        assertThrows(IllegalArgumentException.class, () -> settings.getInt("size"));
    }

    @Test
    public void testRemove() {
        settings.set("size", 1);
        settings.remove("size");
        settings.remove("size");

        assertEquals(Optional.empty(), settings.getInt("size"));
    }

    @Test
    public void testUndeclaredSettingOrWrongType() {
        assertThrows(IllegalArgumentException.class, () -> settings.getString("other"));
        assertThrows(IllegalArgumentException.class, () -> settings.set("other", 1));
        assertThrows(IllegalArgumentException.class, () -> settings.remove("other"));
        assertThrows(IllegalArgumentException.class, () -> settings.getString("size"));
        assertThrows(IllegalArgumentException.class, () -> settings.set("size", "1"));
        assertThrows(IllegalArgumentException.class, () -> settings.getList("images", String.class));
    }
}
