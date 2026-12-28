/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.annotations;

import net.emustudio.emulib.plugin.compiler.SourceCodePosition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * Simple but slow. All annotations added with it belong to one plugin.
 */
public class InMemoryAnnotations implements Annotations {
    private final long pluginId;
    private final List<Annotation> annotations = new CopyOnWriteArrayList<>();
    private final List<AnnotationListener> listeners = new CopyOnWriteArrayList<>();

    public InMemoryAnnotations(long pluginId) {
        this.pluginId = pluginId;
    }

    public List<Annotation> getAll() {
        return new ArrayList<>(annotations);
    }

    public Annotation add(Annotation annotation) {
        annotations.add(annotation);
        listeners.forEach(listener -> listener.added(annotation));
        return annotation;
    }

    @Override
    public Annotation add(int start, int end, Kind kind, String text) {
        return add(start, end, kind, text, null);
    }

    @Override
    public Annotation add(int start, int end, Kind kind, String text, SourceCodePosition source) {
        return add(Annotation.ofPlugin(pluginId, start, end, kind, text, source));
    }

    @Override
    public void remove(Annotation annotation) {
        if (!annotation.getPluginId().equals(OptionalLong.of(pluginId))) {
            throw new IllegalStateException("Not an owner");
        }
        if (annotations.remove(annotation)) {
            listeners.forEach(listener -> listener.removed(annotation));
        }
    }

    @Override
    public void removeAll() {
        List<Annotation> removed = annotations.stream()
                .filter(annotation -> annotation.getPluginId().equals(OptionalLong.of(pluginId)))
                .collect(Collectors.toList());
        annotations.removeAll(removed);
        removed.forEach(annotation -> listeners.forEach(listener -> listener.removed(annotation)));
    }

    @Override
    public boolean contains(int address, Kind kind) {
        return get(address).stream().anyMatch(annotation -> annotation.getKind() == kind);
    }

    @Override
    public List<Annotation> get(int address) {
        return get(address, address + 1);
    }

    @Override
    public List<Annotation> get(int start, int end) {
        return annotations.stream()
                .filter(annotation -> annotation.getStart() < end && annotation.getEnd() > start)
                .sorted(Comparator.comparingInt(Annotation::getStart))
                .collect(Collectors.toList());
    }

    @Override
    public void addListener(AnnotationListener listener) {
        listeners.add(listener);
    }

    @Override
    public void removeListener(AnnotationListener listener) {
        listeners.remove(listener);
    }
}
