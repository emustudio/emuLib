/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.application.annotations.MemoryAnnotations;
import net.emustudio.emulib.io.FileType;

import javax.annotation.concurrent.Immutable;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.TreeMap;

/** Immutable data from a successful build, independent of the files it produced. */
@Immutable
public final class CompiledProgram {
    /** An immutable program representation supported by the target memory plugin. */
    public interface Payload { }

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

    @Immutable
    public static final class Artifact {
        private final Path path;
        private final FileType format;

        public Artifact(Path path, FileType format) {
            this.path = Objects.requireNonNull(path);
            this.format = Objects.requireNonNull(format);
        }

        public Path getPath() {
            return path;
        }

        public FileType getFormat() {
            return format;
        }
    }

    /** Addressed data for byte-wide memory. */
    @Immutable
    public static final class ByteCode implements Payload {
        private final List<ByteBlock> blocks;
        private final boolean replacesMemory;

        public ByteCode(List<ByteBlock> blocks) {
            this(blocks, false);
        }

        private ByteCode(List<ByteBlock> blocks, boolean replacesMemory) {
            this.blocks = List.copyOf(blocks);
            this.replacesMemory = replacesMemory;
        }

        public ByteCode(int address, byte[] data) {
            this(List.of(new ByteBlock(address, data)));
        }

        public ByteCode(Map<Integer, Byte> bytes) {
            this(toBlocks(bytes), false);
        }

        /** Creates an image that replaces the writable content of the target memory. */
        public static ByteCode replacing(Map<Integer, Byte> bytes) {
            return new ByteCode(toBlocks(bytes), true);
        }

        private static List<ByteBlock> toBlocks(Map<Integer, Byte> bytes) {
            List<ByteBlock> result = new ArrayList<>();
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            int start = 0;
            for (Map.Entry<Integer, Byte> entry : new TreeMap<>(bytes).entrySet()) {
                int address = entry.getKey();
                if (data.size() == 0) {
                    start = address;
                } else if (address != (long) start + data.size()) {
                    result.add(new ByteBlock(start, data.toByteArray()));
                    start = address;
                    data.reset();
                }
                data.write(entry.getValue());
            }
            if (data.size() != 0) result.add(new ByteBlock(start, data.toByteArray()));
            return result;
        }

        public boolean replacesMemory() {
            return replacesMemory;
        }

        public List<ByteBlock> getBlocks() {
            return blocks;
        }
    }

    @Immutable
    public static final class ByteBlock {
        private final int address;
        private final byte[] data;

        public ByteBlock(int address, byte[] data) {
            this.address = address;
            this.data = data.clone();
        }

        public int getAddress() {
            return address;
        }

        public byte[] getData() {
            return data.clone();
        }
    }
}
