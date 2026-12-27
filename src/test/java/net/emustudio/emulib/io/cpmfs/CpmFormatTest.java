/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs;

import net.emustudio.emulib.io.cpmfs.sectorops.SectorOps;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class CpmFormatTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    // CP/M 1.4 SIMH: bsh=3, dsm=242, drm=63, al0=0xC0, al1=0, ofs=2, spt=26
    private CpmFormat makeCpm1Format() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 26, 3, 242, 63, 0xC0, 0, 2);
        return new CpmFormat("cpm1-simh", dpb, 137, 6, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
    }

    // CP/M 3 SIMH: bsh=4, dsm=0x07F9, drm=0x03FF, al0=0xF0, al1=0, ofs=6, spt=32
    private CpmFormat makeCpm3Format() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 32, 4, 0x07F9, 0x03FF, 0xF0, 0, 6);
        return new CpmFormat("cpm3-simh", dpb, 137, 17, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
    }

    // CP/M 2 SIMH: bsh=3, dsm=254, drm=255, al0=0xFF, al1=0, ofs=6, spt=32
    private CpmFormat makeCpm2Format() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 32, 3, 254, 255, 0xFF, 0, 6);
        return new CpmFormat("cpm2-simh", dpb, 137, 17, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
    }

    @Test
    public void testBlockSizeCpm1() {
        CpmFormat fmt = makeCpm1Format();
        // bsh=3 => blm=7 => blockSize = 128 * 8 = 1024
        assertEquals(1024, fmt.blockSize);
    }

    @Test
    public void testBlockSizeCpm3() {
        CpmFormat fmt = makeCpm3Format();
        // bsh=4 => blm=15 => blockSize = 128 * 16 = 2048
        assertEquals(2048, fmt.blockSize);
    }

    @Test
    public void testDirectoryBlocksAl0Only() {
        CpmFormat fmt = makeCpm1Format();
        // al0=0xC0, al1=0 => bits 7,6 set => blocks 0,1
        assertEquals(List.of(0, 1), fmt.directoryBlocks);
    }

    @Test
    public void testDirectoryBlocksAl0_0xFF() {
        CpmFormat fmt = makeCpm2Format();
        // al0=0xFF, al1=0 => blocks 0-7
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), fmt.directoryBlocks);
    }

    @Test
    public void testDirectoryBlocksAl1Included() {
        // al0=0x80, al1=0x01 => block 0 and block 15
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 32, 3, 242, 63, 0x80, 0x01, 2);
        CpmFormat fmt = new CpmFormat("test", dpb, 137, 1, Collections.emptyList(),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
        assertTrue(fmt.directoryBlocks.contains(0));
        assertTrue(fmt.directoryBlocks.contains(15));
        assertEquals(2, fmt.directoryBlocks.size());
    }

    @Test
    public void testBlockPointerIsWord() {
        CpmFormat cpm1 = makeCpm1Format(); // dsm=242 <= 255
        assertFalse(cpm1.blockPointerIsWord);

        CpmFormat cpm3 = makeCpm3Format(); // dsm=0x07F9 > 255
        assertTrue(cpm3.blockPointerIsWord);
    }

    @Test
    public void testBlockPointersCountByte() {
        CpmFormat fmt = makeCpm1Format();
        assertFalse(fmt.blockPointerIsWord);
        assertEquals(16, fmt.blockPointersCount);
    }

    @Test
    public void testBlockPointersCountWord() {
        CpmFormat fmt = makeCpm3Format();
        assertTrue(fmt.blockPointerIsWord);
        assertEquals(8, fmt.blockPointersCount);
    }

    @Test
    public void testTracksCalculation() {
        CpmFormat fmt = makeCpm1Format();
        // 243 blocks * 8 records require 74 full tracks and one partial track, plus two reserved tracks.
        assertEquals(77, fmt.tracks);
    }

    @Test
    public void testRecordsPerBlock() {
        CpmFormat fmt = makeCpm1Format();
        assertEquals(8, fmt.recordsPerBlock); // blm+1 = 8
    }

    @Test
    public void testEntriesPerBlock() {
        CpmFormat fmt = makeCpm1Format();
        assertEquals(1024 / 32, fmt.entriesPerBlock); // 32
    }

    @Test
    public void testBlockToPositionBlock0() {
        CpmFormat fmt = makeCpm1Format();
        Position pos = fmt.blockToPosition(0);
        // linearSector = 0 * 8 + 26 * 2 = 52
        // track = 52 / 26 = 2, sector = 52 % 26 = 0
        assertEquals(2, pos.track);
        assertEquals(0, pos.sector);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testBlockToPositionBlockTooLarge() {
        CpmFormat fmt = makeCpm1Format();
        fmt.blockToPosition(fmt.dpb.dsm + 1);
    }

    @Test
    public void testPositionToOffset() {
        CpmFormat fmt = makeCpm1Format();
        Position pos = new Position(0, 0);
        long offset = fmt.positionToOffset(pos);
        // track=0, sector=0, skewTable[0]=0 => offset = 0
        assertEquals(0, offset);
    }

    @Test
    public void testSectorSkewTableComputed() {
        CpmFormat fmt = makeCpm1Format(); // sectorSkew=6
        assertNotNull(fmt.sectorSkewTable);
        assertEquals(26, fmt.sectorSkewTable.length); // spt=26
    }

    @Test(expected = IllegalArgumentException.class)
    public void testSectorSkewAndTableCannotBothBePresent() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 4, 3, 100, 63, 0xC0, 0, 2);
        new CpmFormat("test", dpb, 137, 6, List.of(0, 1, 2, 3),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
    }

    @Test
    public void testCustomSectorSkewTable() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 4, 3, 100, 63, 0xC0, 0, 2);
        CpmFormat fmt = new CpmFormat("test", dpb, 137, null, List.of(0, 2, 1, 3),
                SectorOps.DUMMY, false, DateFormat.NOT_USED);
        assertArrayEquals(new int[]{0, 2, 1, 3}, fmt.sectorSkewTable);
    }

    @Test
    public void testInvalidSkewIsRejected() {
        for (List<Integer> table : List.of(List.of(0, 1, 2), List.of(0, 1, 2, 3, 4), List.of(0, 1, 1, 3),
                List.of(1, 2, 3, 32), List.of(-1, 0, 1, 2))) {
            assertThrows(table.toString(), IllegalArgumentException.class, () -> formatWithSkew(32, null, table));
        }
        assertThrows(IllegalArgumentException.class, () -> formatWithSkew(32, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> formatWithSkew(32, -1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> formatWithSkew(3, null, List.of()));
        assertArrayEquals(new int[]{31, 0, 2, 1}, formatWithSkew(32, null, List.of(31, 0, 2, 1)).sectorSkewTable);
    }

    private CpmFormat formatWithSkew(int driveSpt, Integer skew, List<Integer> table) {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(driveSpt, 4, 3, 100, 63, 0xC0, 0, 2);
        return new CpmFormat("test", dpb, 137, skew, table, SectorOps.DUMMY, false, DateFormat.NOT_USED);
    }

    @Test
    public void testTooSmallSectorIsRejected() {
        DiskParameterBlock dpb = DiskParameterBlock.fromBSH(32, 32, 3, 254, 255, 0xFF, 0, 6);
        for (String ops : List.of("dummy", "altair-floppy-mits", "altair-floppy-deramp", "altair-minidisk-deramp")) {
            SectorOps sectorOps = SectorOps.fromString(ops);
            int size = ops.equals("dummy") ? 128 : 137;
            new CpmFormat("test", dpb, size, 1, List.of(), sectorOps, false, DateFormat.NOT_USED);
            assertThrows(ops, IllegalArgumentException.class, () -> new CpmFormat("test", dpb, size - 1, 1, List.of(),
                    sectorOps, false, DateFormat.NOT_USED));
        }
    }

    @Test
    public void testEntriesPerRecord() {
        assertEquals(4, CpmFormat.ENTRIES_PER_RECORD); // 128 / 32 = 4
    }

    @Test
    public void testLoadReadsAllKeys() throws IOException {
        List<CpmFormat> formats = CpmFormat.load(catalog(
                "format:",
                "  - id: first",
                "    sectorSize: 137",
                "    sectorSkew: 17",
                "    sectorOps: altair-floppy-mits",
                "    dateFormat: DATE_STAMPER",
                "    bcInterpretsAsUnused: true",
                "    dpb: {driveSpt: 32, spt: 32, bsh: 4, dsm: 0x7F9, drm: 0x3FF, al0: 0xF0, al1: 0, ofs: 6, exm: 0}",
                "  - id: second",
                "    sectorSize: 128",
                "    sectorSkewTable: [0, 2, 1, 3]",
                "    dpb: {driveSpt: 4, spt: 4, blm: 7, dsm: 100, drm: 63, al0: 0xC0, al1: 0, ofs: 2}"
        ));

        assertEquals(2, formats.size());
        CpmFormat first = formats.get(0);
        assertEquals("first", first.id);
        assertEquals(137, first.sectorSize);
        assertEquals(Integer.valueOf(17), first.sectorSkew);
        assertEquals(SectorOps.fromString("altair-floppy-mits"), first.sectorOps);
        assertEquals(DateFormat.DATE_STAMPER, first.dateFormat);
        assertTrue(first.bcInterpretsAsUnused);
        assertEquals(0x7F9, first.dpb.dsm);
        assertEquals(15, first.dpb.blm);
        assertEquals(0, first.dpb.exm);
        CpmFormat second = formats.get(1);
        assertNull(second.sectorSkew);
        assertArrayEquals(new int[]{0, 2, 1, 3}, second.sectorSkewTable);
        assertEquals(3, second.dpb.bsh);
        assertEquals(SectorOps.DUMMY, second.sectorOps);
        assertEquals(DateFormat.NOT_USED, second.dateFormat);
    }

    @Test
    public void testLoadOfEmptyCatalog() throws IOException {
        assertTrue(CpmFormat.load(catalog("")).isEmpty());
        assertTrue(CpmFormat.load(catalog("format: []")).isEmpty());
    }

    @Test
    public void testLoadErrorsNameFileAndKey() throws IOException {
        assertLoadFails("'format[0].id' is missing", "format:", "  - sectorSize: 137", "    dpb: {}");
        assertLoadFails("'format[0].dpb' must be a map", "format:", "  - id: a", "    dpb: 5");
        assertLoadFails("'format[0].dpb.dsm' must be of type integer", "format:", "  - id: a",
                "    dpb: {driveSpt: 32, spt: 32, bsh: 3, dsm: many}");
        assertLoadFails("altair-floppy-mtis", "format:", "  - id: typo", "    sectorSize: 137",
                "    sectorOps: altair-floppy-mtis",
                "    dpb: {driveSpt: 32, spt: 32, bsh: 3, dsm: 254, drm: 255, al0: 0xFF, al1: 0, ofs: 6}");
        assertLoadFails("while parsing", "format: [", "  a: b: c");
        assertThrows(IllegalArgumentException.class,
                () -> CpmFormat.load(folder.getRoot().toPath().resolve("missing.yaml")));
    }

    private void assertLoadFails(String message, String... lines) throws IOException {
        Path file = catalog(lines);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> CpmFormat.load(file));
        assertTrue(e.getMessage(), e.getMessage().contains(message));
        assertTrue(e.getMessage(), e.getMessage().contains(file.toString()));
    }

    private Path catalog(String... lines) throws IOException {
        return Files.write(folder.getRoot().toPath().resolve("formats.yaml"), List.of(lines));
    }
}
