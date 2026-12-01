/* SPDX-FileCopyrightText: 2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.io.File;
import java.nio.file.Path;

/** Path resolution for compilers that accept both slash styles in relative includes. */
public final class IncludePaths {
    private IncludePaths() { }

    public static Path resolve(Path sourceFile, String filename) {
        Path target = Path.of(filename);
        if (target.isAbsolute()) return target;
        String relative = filename.replace('\\', File.separatorChar).replace('/', File.separatorChar);
        return sourceFile.toAbsolutePath().resolveSibling(relative).normalize();
    }
}
