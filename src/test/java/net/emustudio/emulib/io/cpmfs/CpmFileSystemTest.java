/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.entry.CpmFile;
import net.emustudio.emulib.io.cpmfs.entry.CpmPlusDiscLabel;
import net.emustudio.emulib.io.cpmfs.entry.DateStamp;
import net.emustudio.emulib.io.cpmfs.sectorops.Altair8mits;
import net.emustudio.emulib.io.cpmfs.sectorops.SectorOps;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;
import static org.junit.Assert.*;

/**
 * Integration tests for CpmFileSystem using a formatted disk image.
 * Uses DUMMY sector ops (sector = record, no prefix/suffix) for simplicity.
 */
public class CpmFileSystemTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private CpmFormat cpmFormat;
    private Path imageFile;

    /**
     * Create a small CP/M 2.2-like format with DUMMY sector ops.
     * bsh=3 (1K blocks), dsm=59, drm=31, spt=16, ofs=2, sectorSize=128 (DUMMY)
     * al0=0x80 => 1 directory block (block 0)
     */
    @Before
    public void setup() throws IOException {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 3, 59, 31, 0x80, 0, 2);
        cpmFormat = new CpmFormat("test", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);

        imageFile = folder.newFile("test.dsk").toPath();
        java.nio.file.Files.delete(imageFile); // DriveIO.format expects non-existing file
        DriveIO.format(imageFile, cpmFormat);
    }

    private CpmFileSystem openFs() throws IOException {
        return new CpmFileSystem(new DriveIO(imageFile, cpmFormat, READ, WRITE));
    }

    @Test
    public void testFormatCreatesImage() {
        assertTrue(java.nio.file.Files.exists(imageFile));
    }

    @Test
    public void testFormattedDiskHasNoFiles() throws IOException {
        CpmFileSystem fs = openFs();
        assertEquals(0, fs.listExistingFiles().count());
    }

    @Test
    public void testWriteAndReadTextFile() throws IOException {
        CpmFileSystem fs = openFs();
        String content = "Hello, CP/M world!";
        fs.writeFile("HELLO.TXT", content);

        String read = fs.readFile("HELLO.TXT");
        assertTrue(read.startsWith(content));
    }

    @Test
    public void testWriteAndReadBinaryFile() throws IOException {
        CpmFileSystem fs = openFs();
        byte[] data = new byte[256];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) (i & 0xFF);
        }
        fs.writeFileBytes("DATA.BIN", data);

        byte[] read = fs.readFileBytes("DATA.BIN");
        // read may have trailing padding, so compare only the first data.length bytes
        assertTrue(read.length >= data.length);
        for (int i = 0; i < data.length; i++) {
            assertEquals("byte at index " + i, data[i], read[i]);
        }
    }

    @Test
    public void testFileExistsAfterWrite() throws IOException {
        CpmFileSystem fs = openFs();
        assertFalse(fs.exists("TEST.COM"));
        fs.writeFile("TEST.COM", "data");
        assertTrue(fs.exists("TEST.COM"));
    }

    @Test
    public void testExistsCaseInsensitive() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("MY.TXT", "hello");
        assertTrue(fs.exists("my.txt"));
        assertTrue(fs.exists("MY.TXT"));
    }

    @Test(expected = IOException.class)
    public void testWriteDuplicateFileThrows() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("X.Y", "a");
        fs.writeFile("X.Y", "b"); // should throw
    }

    @Test
    public void testListExistingFiles() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("A.TXT", "aa");
        fs.writeFile("B.COM", "bb");

        List<String> names = fs.listExistingFiles()
                .map(CpmFile::getFileName)
                .collect(Collectors.toList());
        assertEquals(2, names.size());
        assertTrue(names.contains("A.TXT"));
        assertTrue(names.contains("B.COM"));
    }

    @Test
    public void testRemoveFile() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("DEL.ME", "content");
        assertTrue(fs.exists("DEL.ME"));

        fs.removeFile("DEL.ME");
        assertFalse(fs.exists("DEL.ME"));
    }

    @Test
    public void testRemoveNonExistentFileDoesNothing() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("KEEP.TXT", "data");
        fs.removeFile("NOPE.TXT"); // should not throw
        assertTrue(fs.exists("KEEP.TXT"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testReadNonExistentFileThrows() throws IOException {
        CpmFileSystem fs = openFs();
        fs.readFile("NOFILE.TXT");
    }

    @Test
    public void testWriteAndReadFileAcrossMultipleExtents() throws IOException {
        CpmFileSystem fs = openFs();
        byte[] content = new byte[48 * 1024 + 37];
        new Random(514).nextBytes(content);

        fs.writeFileBytes("DATA.BIN", content);

        assertEquals(4, fs.listValidFiles().count());
        assertEquals(1, fs.listExistingFiles().count());
        assertArrayEquals(content, fs.readFileBytes("DATA.BIN"));
    }

    @Test
    public void testWriteAndReadFileWithGroupedLogicalExtents() throws Exception {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 4, 59, 31, 0x80, 0, 2);
        CpmFormat format = new CpmFormat("grouped", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, true, DateFormat.NOT_USED);
        Path image = folder.getRoot().toPath().resolve("grouped.dsk");
        DriveIO.format(image, format);
        byte[] content = new byte[50 * 1024 + 37];
        new Random(514).nextBytes(content);

        try (DriveIO drive = new DriveIO(image, format, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            fs.writeFileBytes("DATA.BIN", content);

            assertEquals(2, fs.listValidFiles().count());
            assertTrue(fs.exists("DATA.BIN"));
            assertArrayEquals(content, fs.readFileBytes("DATA.BIN"));
        }
    }

    @Test
    public void testCopyWithTooFewDirectoryEntriesLeavesDiskUnchanged() throws IOException {
        CpmFileSystem fs = openFs();
        for (int i = 0; i < cpmFormat.dpb.drm; i++) {
            fs.writeFile("F" + i + ".TXT", "a");
        }
        byte[] before = Files.readAllBytes(imageFile);
        byte[] content = new byte[16 * 1024 + 1];

        IOException error = assertThrows(IOException.class, () -> fs.writeFileBytes("DATA.BIN", content));

        assertEquals("No free space in directory", error.getMessage());
        assertArrayEquals(before, Files.readAllBytes(imageFile));
    }

    @Test
    public void testGetLabelReturnsEmptyOnFormattedDisk() throws IOException {
        CpmFileSystem fs = openFs();
        assertEquals("", fs.getLabel());
    }

    @Test
    public void testListPasswordsReturnsEmptyOnFormattedDisk() throws IOException {
        CpmFileSystem fs = openFs();
        assertTrue(fs.listPasswords().isEmpty());
    }

    @Test
    public void testListNativeDatesReturnsEmptyWhenNotUsed() throws IOException {
        CpmFileSystem fs = openFs();
        assertTrue(fs.listNativeDates().isEmpty());
    }

    @Test
    public void testWriteMultipleFiles() throws IOException {
        CpmFileSystem fs = openFs();
        for (int i = 0; i < 5; i++) {
            fs.writeFile("F" + i + ".TXT", "content" + i);
        }
        assertEquals(5, fs.listExistingFiles().count());
    }

    @Test
    public void testRemoveOneOfMultipleFiles() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("A.TXT", "a");
        fs.writeFile("B.TXT", "b");
        fs.writeFile("C.TXT", "c");

        fs.removeFile("B.TXT");

        assertTrue(fs.exists("A.TXT"));
        assertFalse(fs.exists("B.TXT"));
        assertTrue(fs.exists("C.TXT"));
        assertEquals(2, fs.listExistingFiles().count());
    }

    @Test
    public void testWriteAfterRemoveReusesSpace() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("OLD.TXT", "old data");
        fs.removeFile("OLD.TXT");
        fs.writeFile("NEW.TXT", "new data");

        assertTrue(fs.exists("NEW.TXT"));
        String read = fs.readFile("NEW.TXT");
        assertTrue(read.startsWith("new data"));
    }

    // Directory starts at track 2: 2 tracks * 16 sectors * 128 bytes
    private static final int DIRECTORY_OFFSET = 2 * 16 * 128;
    private static final int BC = 13;

    @Test
    public void testFullLastRecordIsWrittenWithBcZero() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFileBytes("FULL.BIN", new byte[2 * CpmFormat.RECORD_SIZE]);

        assertEquals(0, Files.readAllBytes(imageFile)[DIRECTORY_OFFSET + BC]);
        assertEquals(2 * CpmFormat.RECORD_SIZE, fs.readFileBytes("FULL.BIN").length);
    }

    @Test
    public void testOnlyLastEntryHasPartialBc() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFileBytes("BIG.BIN", new byte[16 * 1024 + 10]);

        byte[] image = Files.readAllBytes(imageFile);
        assertEquals(0, image[DIRECTORY_OFFSET + BC]);
        assertEquals(10, image[DIRECTORY_OFFSET + 32 + BC]);
        assertEquals(16 * 1024 + 10, fs.readFileBytes("BIG.BIN").length);
    }

    @Test
    public void testRemoveFileKeepsDiscLabelWithSameName() throws IOException {
        openFs().writeFile("HELLO.TXT", "hello");
        ByteBuffer label = new CpmPlusDiscLabel("HELLO   TXT", (byte) CpmPlusDiscLabel.MODE_LABEL_EXISTS,
                (byte) 0, new byte[8], DateStamp.EMPTY, DateStamp.EMPTY).toEntry();
        byte[] image = Files.readAllBytes(imageFile);
        label.get(image, DIRECTORY_OFFSET + 32, 32);
        Files.write(imageFile, image);

        openFs().removeFile("HELLO.TXT");

        image = Files.readAllBytes(imageFile);
        assertEquals((byte) 0xE5, image[DIRECTORY_OFFSET]);
        assertEquals(CpmPlusDiscLabel.STATUS_LABEL, image[DIRECTORY_OFFSET + 32]);
    }

    @Test
    public void testWriteDoesNotUseEntriesAboveDrm() throws IOException {
        // 2 KiB directory block holds 64 entries, but DRM allows only 32
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 4, 59, 31, 0x80, 0, 2);
        CpmFormat format = new CpmFormat("grouped", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
        Path image = folder.getRoot().toPath().resolve("grouped.dsk");
        DriveIO.format(image, format);

        try (DriveIO drive = new DriveIO(image, format, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            for (int i = 0; i <= dpb.drm; i++) {
                fs.writeFile("F" + i + ".TXT", "a");
            }

            IOException error = assertThrows(IOException.class, () -> fs.writeFile("EXTRA.TXT", "a"));

            assertEquals("No free space in directory", error.getMessage());
            assertEquals(dpb.drm + 1, fs.listExistingFiles().count());
        }
    }

    @Test
    public void testReadRejectsNameInMoreUserAreas() throws IOException {
        openFs().writeFile("DATA.TXT", "user 1");
        byte[] image = Files.readAllBytes(imageFile);
        image[DIRECTORY_OFFSET] = 1;
        Files.write(imageFile, image);
        CpmFileSystem fs = openFs();
        fs.writeUserZeroFile("DATA.TXT", "user 0".getBytes());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> fs.readFileBytes("DATA.TXT"));

        assertEquals("File 'DATA.TXT' exists in user areas 0, 1; read it from one user area", error.getMessage());
        assertEquals("user 0", new String(fs.readFileBytes(0, "DATA.TXT")));
        assertEquals("user 1", new String(fs.readFileBytes(1, "DATA.TXT")));
    }

    @Test
    public void testInvalidNameIsRejectedBeforeWriting() throws IOException {
        CpmFileSystem fs = openFs();
        byte[] before = Files.readAllBytes(imageFile);

        assertThrows(IllegalArgumentException.class, () -> fs.writeFileBytes("ABCDEFGHI.TXT", new byte[10]));
        assertThrows(IllegalArgumentException.class, () -> fs.writeFileBytes("ABC.TEXT", new byte[10]));
        assertThrows(IllegalArgumentException.class, () -> fs.writeFileBytes(".", new byte[10]));

        assertArrayEquals(before, Files.readAllBytes(imageFile));
    }

    @Test
    public void testNameWithForeignCharactersIsRejected() throws IOException {
        CpmFileSystem fs = openFs();
        for (String name : List.of("ŽLTÝ.TXT", "A\tB.TXT", "A\u007F.TXT", "A.T\u00A0T")) {
            assertThrows(name, IllegalArgumentException.class, () -> fs.writeFileBytes(name, new byte[1]));
        }
        assertEquals(0, fs.listExistingFiles().count());
    }

    @Test
    public void testNamesWithSameDirectoryEntryAreDuplicates() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("FILE", "a");
        fs.writeFile("B.COM", "b");

        assertThrows(IOException.class, () -> fs.writeFile("FILE.", "c"));
        assertThrows(IOException.class, () -> fs.writeFile("B .COM", "c"));
        assertThrows(IOException.class, () -> fs.writeUserZeroFile("file.", new byte[1]));
        assertThrows(IOException.class, () -> fs.writeUserZeroFile("B  .COM", new byte[1]));

        assertEquals(2, fs.listExistingFiles().count());
        fs.writeFile("C.", "c");
        assertTrue(fs.exists("C"));
    }

    @Test
    public void testFileIsFoundByTheNameItWasWrittenWith() throws IOException {
        CpmFileSystem fs = openFs();
        for (String name : List.of("README.", "B  .COM", "low.txt")) {
            fs.writeFile(name, name);
            assertTrue(name, fs.exists(name));
            assertEquals(name, fs.readFile(name));
            assertEquals(name, new String(fs.readFileBytes(0, name)));
            fs.removeFile(name);
            assertFalse(name, fs.exists(name));

            fs.writeFile(name, name);
            fs.removeFile(0, name);
            assertEquals(0, fs.listExistingFiles().count());
        }
        assertFalse(fs.exists("a name which is too long"));
        fs.removeFile("a name which is too long");
    }

    @Test
    public void testUnusualNameOnDiskIsFoundExactly() throws IOException {
        openFs().writeFile("NAME", "plain");
        openFs().writeFile("NAMEX", "dot");
        byte[] image = Files.readAllBytes(imageFile);
        image[DIRECTORY_OFFSET + 32 + 5] = '.';
        Files.write(imageFile, image);

        CpmFileSystem fs = openFs();
        assertEquals("plain", fs.readFile("name"));
        assertEquals("dot", fs.readFile("name."));
        fs.removeFile("name.");
        assertEquals("plain", fs.readFile("name"));
    }

    @Test
    public void testPasswordsDoNotReserveBlocks() throws IOException {
        openFs().writeFile("SECRET.TXT", "secret");
        byte[] image = Files.readAllBytes(imageFile);
        new CpmPlusDiscLabel("LABEL", (byte) CpmPlusDiscLabel.MODE_LABEL_EXISTS, (byte) 0, new byte[8],
                DateStamp.EMPTY, DateStamp.EMPTY).toEntry().get(image, DIRECTORY_OFFSET + 32, 32);
        System.arraycopy(image, DIRECTORY_OFFSET, image, DIRECTORY_OFFSET + 64, 32);
        image[DIRECTORY_OFFSET + 64] = 0x10;
        int nextBlock = image[DIRECTORY_OFFSET + 16] + 1;
        image[DIRECTORY_OFFSET + 64 + 16] = (byte) nextBlock;
        Files.write(imageFile, image);

        openFs().writeFile("NEW.TXT", "new");

        assertEquals(nextBlock, Files.readAllBytes(imageFile)[DIRECTORY_OFFSET + 96 + 16]);
    }

    @Test
    public void testBlocksOfHighUserAreasAreNotOverwritten() throws IOException {
        openFs().writeFile("P2DOS.TXT", "user 20");
        byte[] image = Files.readAllBytes(imageFile);
        image[DIRECTORY_OFFSET] = 20;
        Files.write(imageFile, image);
        int block = image[DIRECTORY_OFFSET + 16];

        openFs().writeFile("NEW.TXT", "new");

        image = Files.readAllBytes(imageFile);
        assertNotEquals(block, image[DIRECTORY_OFFSET + 32 + 16]);
        int blockOffset = DIRECTORY_OFFSET + block * cpmFormat.blockSize;
        assertEquals("user 20", new String(image, blockOffset, 7));
    }

    @Test
    public void testRemoveFromUserAreaRemovesPasswordOnlyOnLabeledDisk() throws IOException {
        for (boolean labeled : new boolean[]{false, true}) {
            openFs().writeFile("SECRET.TXT", "user 0");
            byte[] image = Files.readAllBytes(imageFile);
            System.arraycopy(image, DIRECTORY_OFFSET, image, DIRECTORY_OFFSET + 32, 32);
            image[DIRECTORY_OFFSET + 32] = 0x10;
            if (labeled) {
                new CpmPlusDiscLabel("LABEL", (byte) CpmPlusDiscLabel.MODE_LABEL_EXISTS, (byte) 0, new byte[8],
                        DateStamp.EMPTY, DateStamp.EMPTY).toEntry().get(image, DIRECTORY_OFFSET + 64, 32);
            }
            Files.write(imageFile, image);

            openFs().removeFile(0, "SECRET.TXT");

            image = Files.readAllBytes(imageFile);
            assertEquals((byte) 0xE5, image[DIRECTORY_OFFSET]);
            assertEquals(labeled ? (byte) 0xE5 : 0x10, image[DIRECTORY_OFFSET + 32]);
        }
    }

    @Test
    public void testLabelAndRemoveDoNotUseEntriesAboveDrm() throws IOException {
        // 2 KiB directory block holds 64 entries, but DRM allows only 32
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 4, 59, 31, 0x80, 0, 2);
        CpmFormat format = new CpmFormat("grouped", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
        Path path = folder.getRoot().toPath().resolve("grouped.dsk");
        DriveIO.format(path, format);
        byte[] image = Files.readAllBytes(path);
        int hidden = DIRECTORY_OFFSET + (dpb.drm + 1) * 32;
        new CpmFile((byte) 0, "HIDDEN", 0, 0, (byte) 0, (byte) 0, (byte) 0, Collections.nCopies(16, (byte) 0))
                .toEntry().get(image, hidden, 32);
        new CpmPlusDiscLabel("LABEL", (byte) CpmPlusDiscLabel.MODE_LABEL_EXISTS, (byte) 0, new byte[8],
                DateStamp.EMPTY, DateStamp.EMPTY).toEntry().get(image, hidden + 32, 32);
        Files.write(path, image);

        try (DriveIO drive = new DriveIO(path, format, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            assertEquals("", fs.getLabel());
            fs.removeFile("HIDDEN");
        }

        assertArrayEquals(image, Files.readAllBytes(path));
    }

    @Test
    public void testRemoveFileChangesOnlyStatus() throws IOException {
        openFs().writeFile("FILE.TXT", "text");
        byte[] image = Files.readAllBytes(imageFile);
        image[DIRECTORY_OFFSET + 2] |= (byte) 0x80; // user-defined attribute
        image[DIRECTORY_OFFSET + 12] |= (byte) 0xE0; // EX
        image[DIRECTORY_OFFSET + 14] |= (byte) 0xC0; // S2
        Files.write(imageFile, image);

        openFs().removeFile("FILE.TXT");

        image[DIRECTORY_OFFSET] = (byte) 0xE5;
        assertArrayEquals(image, Files.readAllBytes(imageFile));
    }

    @Test
    public void testRemoveFileWritesOnlyBlocksWithTheFile() throws IOException {
        final int sectorSize = 137;
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 3, 59, 63, 0xC0, 0, 2);
        CpmFormat format = new CpmFormat("altair", dpb, sectorSize, 1, Collections.emptyList(),
                new Altair8mits(), false, DateFormat.NOT_USED);
        Path path = folder.getRoot().toPath().resolve("altair.dsk");
        DriveIO.format(path, format);

        try (DriveIO drive = new DriveIO(path, format, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            fs.writeFile("A", "text");
            // Encoding of a sector writes the stop byte FFh, so 0 stays only in sectors which are not written
            byte[] image = Files.readAllBytes(path);
            int stopByte = 2 * 16 * sectorSize + 131;
            int stopByteOfSecondBlock = stopByte + 8 * sectorSize;
            image[stopByte] = 0;
            image[stopByteOfSecondBlock] = 0;
            Files.write(path, image);

            fs.removeFile("NONE");
            assertArrayEquals(image, Files.readAllBytes(path));

            fs.removeFile("A");
            image = Files.readAllBytes(path);
            assertEquals((byte) 0xFF, image[stopByte]);
            assertEquals(0, image[stopByteOfSecondBlock]);
        }
    }

    @Test
    public void testFileCanHave32MiB() throws IOException {
        CpmFileSystem fs = openFs();
        byte[] before = Files.readAllBytes(imageFile);
        int maxSize = 32 * 1024 * 1024;

        IOException error = assertThrows(IOException.class, () -> fs.writeFileBytes("BIG.BIN", new byte[maxSize + 1]));
        assertEquals("File cpm://BIG.BIN is too big for CP/M", error.getMessage());

        error = assertThrows(IOException.class, () -> fs.writeFileBytes("BIG.BIN", new byte[maxSize]));
        assertEquals("No free space in directory", error.getMessage());
        assertArrayEquals(before, Files.readAllBytes(imageFile));
    }

    @Test
    public void testTooManyUnusedBytesMeanFullRecord() throws IOException {
        CpmFormat format = new CpmFormat("unused", cpmFormat.dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, true, DateFormat.NOT_USED);
        openFs().writeFileBytes("DATA.BIN", new byte[10]);
        byte[] image = Files.readAllBytes(imageFile);
        image[DIRECTORY_OFFSET + BC] = (byte) 200;
        Files.write(imageFile, image);

        try (DriveIO drive = new DriveIO(imageFile, format, READ)) {
            assertEquals(CpmFormat.RECORD_SIZE, new CpmFileSystem(drive).readFileBytes("DATA.BIN").length);
        }
    }
}
