/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.sectorops.SectorOps;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;
import static org.junit.Assert.*;

/**
 * Integration tests for CpmFileSystem with NATIVE2 timestamp format.
 * Verifies that timestamps are written and cleared during file operations.
 */
public class CpmFileSystemTimestampTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private CpmFormat cpmFormat;
    private Path imageFile;

    /**
     * Create a CP/M format with NATIVE2 timestamps.
     * With timestamps, every 4th directory entry is an SFCB, so only 3 out of 4 entries per record
     * are usable for files.
     */
    @Before
    public void setup() throws IOException {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 3, 59, 31, 0x80, 0, 2);
        cpmFormat = new CpmFormat("test-ts", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NATIVE2);

        imageFile = folder.newFile("test-ts.dsk").toPath();
        java.nio.file.Files.delete(imageFile);
        DriveIO.format(imageFile, cpmFormat);
    }

    private CpmFileSystem openFs() throws IOException {
        return new CpmFileSystem(new DriveIO(imageFile, cpmFormat, READ, WRITE));
    }

    @Test
    public void testWriteFileWithTimestamps() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("A.TXT", "hello");
        assertTrue(fs.exists("A.TXT"));
    }

    @Test
    public void testListNativeDatesAfterWrite() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("TS.TXT", "data");

        List<String> dates = fs.listNativeDates();
        assertFalse("Native dates should be present after writing a file", dates.isEmpty());
        assertTrue(dates.get(0).contains("TS.TXT"));
    }

    @Test
    public void testTimestampsAreNonZeroAfterWrite() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("NEW.TXT", "content");

        List<String> dates = fs.listNativeDates();
        assertFalse(dates.isEmpty());
        String dateStr = dates.get(0);
        // Format: "    NEW.TXT : create | modify | access"
        // For NATIVE2, access is always empty (epoch). Check that the modify field (2nd) has current year.
        String[] parts = dateStr.split("\\|");
        assertTrue("Should have 3 date parts", parts.length >= 2);
        // Modify timestamp (parts[1]) should not contain 1978 epoch
        String modifyPart = parts[1].trim();
        assertFalse("Modify timestamp should not be from epoch", modifyPart.contains("-78 "));
    }

    @Test
    public void testRemoveFileClearsTimestamp() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("DEL.TXT", "to-delete");

        List<String> datesBefore = fs.listNativeDates();
        assertFalse(datesBefore.isEmpty());

        fs.removeFile("DEL.TXT");

        List<String> datesAfter = fs.listNativeDates();
        // After removal, no valid file dates should reference DEL.TXT
        for (String d : datesAfter) {
            assertFalse("Removed file should not have dates", d.contains("DEL.TXT"));
        }
    }

    @Test
    public void testMultipleFilesWithTimestamps() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("F1.TXT", "one");
        fs.writeFile("F2.TXT", "two");
        fs.writeFile("F3.TXT", "three");

        assertEquals(3, fs.listExistingFiles().count());
        List<String> dates = fs.listNativeDates();
        // Should have date entries for all 3 files
        assertEquals(3, dates.size());
    }

    @Test
    public void testWriteAndReadWithTimestamps() throws IOException {
        CpmFileSystem fs = openFs();
        String content = "timestamp test content";
        fs.writeFile("TST.TXT", content);

        String read = fs.readFile("TST.TXT");
        assertTrue(read.startsWith(content));
    }

    @Test
    public void testRemoveOneFilePreservesOtherTimestamps() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("KEEP.TXT", "keep");
        fs.writeFile("GONE.TXT", "gone");

        fs.removeFile("GONE.TXT");

        assertTrue(fs.exists("KEEP.TXT"));
        assertFalse(fs.exists("GONE.TXT"));

        List<String> dates = fs.listNativeDates();
        boolean keepFound = dates.stream().anyMatch(d -> d.contains("KEEP.TXT"));
        assertTrue("KEEP.TXT timestamp should still be present", keepFound);
    }

    // Directory starts at track 2: 2 tracks * 16 sectors * 128 bytes
    private static final int DIRECTORY_OFFSET = 2 * 16 * 128;
    private static final int FIRST_SFCB_P1 = DIRECTORY_OFFSET + 3 * 32 + 9;
    private static final int FIRST_SFCB_C1_HOUR = DIRECTORY_OFFSET + 3 * 32 + 3;
    private static final int FIRST_SFCB_C1_MINUTE = DIRECTORY_OFFSET + 3 * 32 + 4;

    private byte readImageByte(int offset) throws IOException {
        return java.nio.file.Files.readAllBytes(imageFile)[offset];
    }

    private void writeImageByte(int offset, byte value) throws IOException {
        byte[] image = java.nio.file.Files.readAllBytes(imageFile);
        image[offset] = value;
        java.nio.file.Files.write(imageFile, image);
    }

    @Test
    public void testWriteAndRemoveKeepPasswordModeOfOtherEntries() throws IOException {
        openFs().writeFile("F1.TXT", "one");
        assertEquals('F', readImageByte(DIRECTORY_OFFSET + 1));
        writeImageByte(FIRST_SFCB_P1, (byte) 0x80);

        CpmFileSystem fs = openFs();
        fs.writeFile("F2.TXT", "two");
        assertEquals((byte) 0x80, readImageByte(FIRST_SFCB_P1));

        fs.removeFile("F2.TXT");
        assertEquals((byte) 0x80, readImageByte(FIRST_SFCB_P1));

        fs.removeFile("F1.TXT");
        assertEquals(0, readImageByte(FIRST_SFCB_P1));
    }

    @Test
    public void testMissingStampIsListedAsBlank() throws IOException {
        CpmFileSystem fs = openFs();
        fs.writeFile("NEW.TXT", "content");

        String[] parts = fs.listNativeDates().get(0).split("\\|");
        assertEquals(3, parts.length);
        assertTrue("NATIVE2 has no access stamp: '" + parts[2] + "'", parts[2].trim().isEmpty());
    }

    @Test
    public void testListNativeDatesListsFileWhoseFirstEntryHasNonZeroEx() throws IOException {
        // 2K blocks and DSM < 256 give EXM = 1, so the only entry of a 20K file has EX = 1
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(16, 16, 4, 59, 31, 0x80, 0, 2);
        CpmFormat format = new CpmFormat("grouped-ts", dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NATIVE2);
        Path image = folder.getRoot().toPath().resolve("grouped-ts.dsk");
        DriveIO.format(image, format);

        try (DriveIO drive = new DriveIO(image, format, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            fs.writeFileBytes("BIG.BIN", new byte[20 * 1024]);

            List<String> dates = fs.listNativeDates();
            assertEquals(1, dates.size());
            assertTrue(dates.get(0), dates.get(0).contains("BIG.BIN"));
        }
    }

    @Test
    public void testListNativeDatesPairsStampsWithEntriesOfTheSameRecord() throws IOException {
        openFs().writeFile("MOVED.TXT", "moved");
        // Move the first directory record, with its SFCB, to the second one. The first record has no SFCB then.
        byte[] image = Files.readAllBytes(imageFile);
        System.arraycopy(image, DIRECTORY_OFFSET, image, DIRECTORY_OFFSET + 128, 128);
        Arrays.fill(image, DIRECTORY_OFFSET, DIRECTORY_OFFSET + 128, (byte) 0xE5);
        Files.write(imageFile, image);

        List<String> dates = openFs().listNativeDates();
        assertEquals(1, dates.size());
        assertTrue(dates.get(0), dates.get(0).contains("MOVED.TXT"));
    }

    @Test
    public void testOutOfRangeStampIsListedAndKept() throws IOException {
        openFs().writeFile("F1.TXT", "one");
        writeImageByte(FIRST_SFCB_C1_HOUR, (byte) 0x25);

        CpmFileSystem fs = openFs();
        String line = fs.listNativeDates().get(0);
        assertTrue(line, line.split("\\|")[0].contains("invalid"));

        fs.writeFile("F2.TXT", "two");
        fs.removeFile("F2.TXT");
        assertEquals(0x25, readImageByte(FIRST_SFCB_C1_HOUR));
    }

    @Test
    public void testNonBcdStampIsKept() throws IOException {
        openFs().writeFile("F1.TXT", "one");
        writeImageByte(FIRST_SFCB_C1_MINUTE, (byte) 0x1A);

        CpmFileSystem fs = openFs();
        fs.writeFile("F2.TXT", "two");
        assertEquals(0x1A, readImageByte(FIRST_SFCB_C1_MINUTE));
    }

    @Test
    public void testFileInTimestampSlotIsKept() throws IOException {
        // A disk written without timestamps can have a file in entry 3
        CpmFormat plain = new CpmFormat("plain", cpmFormat.dpb, 128, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
        try (DriveIO drive = new DriveIO(imageFile, plain, READ, WRITE)) {
            CpmFileSystem fs = new CpmFileSystem(drive);
            for (String name : List.of("A.TXT", "B.TXT", "C.TXT", "D.TXT")) {
                fs.writeFile(name, name);
            }
            fs.removeFile("A.TXT");
        }

        CpmFileSystem fs = openFs();
        fs.writeFile("NEW.TXT", "new");

        assertTrue(fs.exists("NEW.TXT"));
        assertEquals("D.TXT", fs.readFile("D.TXT"));
    }

    @Test
    public void testDatesHave12HourClock() throws IOException {
        openFs().writeFile("F1.TXT", "one");
        writeImageByte(FIRST_SFCB_C1_MINUTE, (byte) 0x30);
        byte[] hours = {0x00, 0x09, 0x12, 0x14};
        String[] expected = {" 12.30", " 09.30", " 12.30", " 02.30"};
        for (int i = 0; i < hours.length; i++) {
            writeImageByte(FIRST_SFCB_C1_HOUR, hours[i]);

            String created = openFs().listNativeDates().get(0).split("\\|")[0];

            assertTrue(created, created.contains(expected[i]));
        }
    }
}
