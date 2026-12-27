/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.PluginDescriptor;
import net.emustudio.emulib.plugin.PluginSetting;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryPluginSettings implements PluginSettings {
    private final PluginDescriptor descriptor;
    private final Map<String, Object> values = new ConcurrentHashMap<>();

    public InMemoryPluginSettings(PluginDescriptor descriptor) {
        this.descriptor = descriptor;
    }

    @Override
    public <T> Optional<T> get(String name, Class<T> type) {
        if (getSetting(name).getType().getJavaType() != type) {
            throw new IllegalArgumentException("Setting '" + name + "' is not of type " + type.getSimpleName());
        }
        return Optional.ofNullable(values.get(name)).map(type::cast);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<List<T>> getList(String name, Class<T> itemType) {
        PluginSetting setting = getSetting(name);
        if (setting.getType() != PluginSetting.Type.LIST || setting.getItemType().getJavaType() != itemType) {
            throw new IllegalArgumentException("Setting '" + name + "' is not a list of " + itemType.getSimpleName());
        }
        return Optional.ofNullable((List<T>) values.get(name));
    }

    @Override
    public void set(String name, Object value) {
        values.put(name, getSetting(name).convert(value));
    }

    @Override
    public void remove(String name) {
        getSetting(name);
        values.remove(name);
    }

    private PluginSetting getSetting(String name) {
        return descriptor.getSetting(name)
                .orElseThrow(() -> new IllegalArgumentException("Setting '" + name + "' is not declared"));
    }
}
