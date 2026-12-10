/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.annotations.MemoryAnnotations;
import net.emustudio.emulib.plugin.compiler.payload.Artifact;

import javax.annotation.concurrent.Immutable;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Immutable data from a successful build, independent of the files it produced.
 *
 * @param <Payload> immutable program representation supplied by the compiler
 */
@Immutable
public final class CompiledProgram<Payload> {
    private final Payload payload;
    private final OptionalInt entryPoint;
    private final List<MemoryAnnotations.Entry> sourceMappings;
    private final Map<Path, String> sourceTexts;
    private final SourceCodePosition.ColumnUnit sourcePositionColumnUnit;
    private final List<Artifact> artifacts;

    public CompiledProgram(Payload payload, OptionalInt entryPoint, List<MemoryAnnotations.Entry> sourceMappings,
                           Map<Path, String> sourceTexts, SourceCodePosition.ColumnUnit sourcePositionColumnUnit,
                           List<Artifact> artifacts) {
        this.payload = Objects.requireNonNull(payload);
        this.entryPoint = Objects.requireNonNull(entryPoint);
        this.sourceMappings = List.copyOf(sourceMappings);
        this.sourceTexts = Map.copyOf(sourceTexts);
        this.sourcePositionColumnUnit = Objects.requireNonNull(sourcePositionColumnUnit);
        this.artifacts = List.copyOf(artifacts);
    }

    public Payload getPayload() {
        return payload;
    }

    public OptionalInt getEntryPoint() {
        return entryPoint;
    }

    public List<MemoryAnnotations.Entry> getSourceMappings() {
        return sourceMappings;
    }

    public Map<Path, String> getSourceTexts() {
        return sourceTexts;
    }

    public SourceCodePosition.ColumnUnit getSourcePositionColumnUnit() {
        return sourcePositionColumnUnit;
    }

    /** Files actually written by the build. The first is the primary artifact. */
    public List<Artifact> getArtifacts() {
        return artifacts;
    }
}
