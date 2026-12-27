/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.annotations;

import net.emustudio.emulib.plugin.compiler.SourceCodePosition;
import net.jcip.annotations.Immutable;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * A note attached to a range of memory addresses.
 * <p>
 * Plugins create annotations with {@link Annotations#add(int, int, Annotations.Kind, String)}. Two annotations with the same
 * content are two different annotations.
 */
@Immutable
public final class Annotation {
    private final OptionalLong pluginId;
    private final int start;
    private final int end;
    private final Annotations.Kind kind;
    private final String text;
    private final SourceCodePosition source;

    private Annotation(OptionalLong pluginId, int start, int end, Annotations.Kind kind, String text,
                       SourceCodePosition source) {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("Invalid address range of an annotation: from " + start + " to " + end);
        }
        this.pluginId = pluginId;
        this.start = start;
        this.end = end;
        this.kind = Objects.requireNonNull(kind);
        this.text = Objects.requireNonNull(text);
        this.source = source;
    }

    /**
     * Creates an annotation which belongs to a plugin. Only emuStudio needs it.
     *
     * @param pluginId ID of the plugin
     * @param start    first address
     * @param end      address after the last one
     * @param kind     kind
     * @param text     text, which can be empty
     * @param source   position in a source file, or null
     * @return new annotation
     * @throws IllegalArgumentException if {@code start} is negative, or {@code end} is not greater than {@code start}
     */
    public static Annotation ofPlugin(long pluginId, int start, int end, Annotations.Kind kind, String text,
                                      SourceCodePosition source) {
        return new Annotation(OptionalLong.of(pluginId), start, end, kind, text, source);
    }

    /**
     * Creates an annotation which belongs to the user. Only emuStudio needs it.
     *
     * @param start first address
     * @param end   address after the last one
     * @param kind  {@link Annotations.Kind#COMMENT} or {@link Annotations.Kind#BREAKPOINT}
     * @param text  text, which can be empty
     * @return new annotation
     * @throws IllegalArgumentException if {@code start} is negative, {@code end} is not greater than {@code start}, or the
     *                                  user cannot add this kind
     */
    public static Annotation ofUser(int start, int end, Annotations.Kind kind, String text) {
        if (kind != Annotations.Kind.COMMENT && kind != Annotations.Kind.BREAKPOINT) {
            throw new IllegalArgumentException("User cannot add an annotation of kind " + kind);
        }
        return new Annotation(OptionalLong.empty(), start, end, kind, text, null);
    }

    /**
     * Returns the owner, who is the only one that can remove the annotation, besides emuStudio.
     *
     * @return ID of the plugin which added the annotation, or empty if the user did
     */
    public OptionalLong getPluginId() {
        return pluginId;
    }

    /**
     * Returns the start of the range.
     *
     * @return first address
     */
    public int getStart() {
        return start;
    }

    /**
     * Returns the end of the range.
     *
     * @return address after the last one
     */
    public int getEnd() {
        return end;
    }

    /**
     * Returns the meaning of the annotation.
     *
     * @return kind
     */
    public Annotations.Kind getKind() {
        return kind;
    }

    /**
     * Returns the text.
     *
     * @return text, which can be empty
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the position in a source file.
     *
     * @return position, or empty if the annotation did not come from a source file
     */
    public Optional<SourceCodePosition> getSource() {
        return Optional.ofNullable(source);
    }

    @Override
    public String toString() {
        return kind + " " + start + "-" + (end - 1) + ": " + text;
    }
}
