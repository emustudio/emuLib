/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.payload;

import net.emustudio.emulib.io.FileType;

import javax.annotation.concurrent.Immutable;
import java.nio.file.Path;
import java.util.Objects;

@Immutable
public final class Artifact {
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
