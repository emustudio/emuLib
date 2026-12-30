/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;

public class IncludeResolverTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Path project;
    private Path library;
    private Path main;

    @Before
    public void setUp() throws IOException {
        project = folder.newFolder("project").toPath();
        library = folder.newFolder("stdlib").toPath();
        main = write(project.resolve("src/main.asm"));
    }

    @Test
    public void testFileBesideIncludingFileWins() throws IOException {
        Path beside = write(project.resolve("src/lib/io.inc"));
        write(project.resolve("lib/io.inc"));
        IncludeResolver resolver = new IncludeResolver(List.of(project, library));

        assertEquals(Optional.of(beside), resolver.find(main, "lib/io.inc"));
    }

    @Test
    public void testSearchFoldersAreSearchedInTheirOrder() throws IOException {
        Path inProject = write(project.resolve("z80/altair/putstr.inc"));
        Path inLibrary = write(library.resolve("z80/altair/putchar.inc"));
        write(library.resolve("z80/altair/putstr.inc"));
        IncludeResolver resolver = new IncludeResolver(List.of(project, library));

        assertEquals(Optional.of(inProject), resolver.find(main, "z80/altair/putstr.inc"));
        assertEquals(Optional.of(inLibrary), resolver.find(main, "z80\\altair\\putchar.inc"));
    }

    @Test
    public void testFindInSearchFoldersSkipsFolderOfIncludingFile() throws IOException {
        write(project.resolve("src/io.inc"));
        Path inLibrary = write(library.resolve("io.inc"));
        IncludeResolver resolver = new IncludeResolver(List.of(library));

        assertEquals(Optional.of(inLibrary), resolver.findInSearchFolders("io.inc"));
    }

    @Test
    public void testUnsavedFileUsesOnlySearchFolders() throws IOException {
        Path inLibrary = write(library.resolve("io.inc"));

        assertEquals(Optional.of(inLibrary), new IncludeResolver(List.of(library)).find(null, "io.inc"));
        assertEquals(Optional.empty(), new IncludeResolver(List.of()).find(null, "io.inc"));
    }

    @Test
    public void testAbsolutePathIsUsedAsItIs() throws IOException {
        Path file = write(folder.getRoot().toPath().resolve("elsewhere/io.inc"));
        IncludeResolver resolver = new IncludeResolver(List.of(library));

        assertEquals(Optional.of(file), resolver.find(main, file.toString()));
        assertEquals(Optional.empty(), resolver.find(main, library.resolve("missing.inc").toString()));
    }

    @Test
    public void testMissingFileOrInvalidNameIsNotFound() {
        IncludeResolver resolver = new IncludeResolver(List.of(project, library));

        assertEquals(Optional.empty(), resolver.find(main, "missing.inc"));
        assertEquals(Optional.empty(), resolver.find(main, "  "));
        assertEquals(Optional.empty(), resolver.find(main, "src"));
    }

    private static Path write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, "; " + file.getFileName()).toAbsolutePath().normalize();
    }
}
