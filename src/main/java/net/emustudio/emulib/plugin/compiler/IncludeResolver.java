/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Finds files which include directives of source code name, for example {@code include "lib/io.inc"}.
 * <p>
 * A relative name is searched first in the folder of the file with the directive, and then in the search folders in their
 * order. Both {@code /} and {@code \} separate folders on every system. The found file keeps the path which the
 * search made, so that messages and debugger mappings show it as the user wrote it; symbolic links are not resolved.
 * <p>
 * Compilers get it from {@link AbstractCompiler#getIncludeResolver()}, and emuStudio uses it to open included files from
 * the editor, so both find the same file.
 */
public final class IncludeResolver {
    private final List<Path> searchFolders;

    /**
     * Creates the resolver.
     *
     * @param searchFolders folders searched after the folder of the file with the directive, in this order
     */
    public IncludeResolver(List<Path> searchFolders) {
        this.searchFolders = searchFolders.stream()
                .map(folder -> folder.toAbsolutePath().normalize())
                .collect(Collectors.toUnmodifiableList());
    }

    /**
     * Returns the search folders.
     *
     * @return folders searched after the folder of the file with the directive, in their order
     */
    public List<Path> getSearchFolders() {
        return searchFolders;
    }

    /**
     * Finds an included file. An absolute name is used as it is. A relative one is searched in the folder of the file with
     * the directive, and then in the search folders.
     *
     * @param includingFile file with the directive, or null if it is not saved yet; then only the search folders are used
     * @param name          name of the included file, without quotes
     * @return the existing file; empty if it was not found, or if the name is not a valid path
     */
    public Optional<Path> find(Path includingFile, String name) {
        return toPath(name).flatMap(path -> {
            if (path.isAbsolute()) {
                return existing(path);
            }
            Optional<Path> beside = Optional.ofNullable(includingFile)
                    .map(file -> file.toAbsolutePath().getParent())
                    .flatMap(folder -> existing(folder.resolve(path)));
            return beside.or(() -> findInSearchFolders(path));
        });
    }

    /**
     * Finds an included file only in the search folders. An absolute name is used as it is.
     *
     * @param name name of the included file, without quotes
     * @return the existing file; empty if it was not found, or if the name is not a valid path
     */
    public Optional<Path> findInSearchFolders(String name) {
        return toPath(name).flatMap(path -> path.isAbsolute() ? existing(path) : findInSearchFolders(path));
    }

    private Optional<Path> findInSearchFolders(Path path) {
        for (Path folder : searchFolders) {
            Optional<Path> file = existing(folder.resolve(path));
            if (file.isPresent()) {
                return file;
            }
        }
        return Optional.empty();
    }

    private static Optional<Path> existing(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        return Files.isRegularFile(normalized) ? Optional.of(normalized) : Optional.empty();
    }

    private static Optional<Path> toPath(String name) {
        Objects.requireNonNull(name);
        String path = name.replace('\\', File.separatorChar).replace('/', File.separatorChar);
        if (path.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(path));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }
}
