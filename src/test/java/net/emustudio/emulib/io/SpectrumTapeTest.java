/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SpectrumTapeTest {
    private static final byte[] DATA = {(byte) 0x80, 0x7F, 0};
    private static final TzxTiming STANDARD = new TzxTiming(false, Map.of());

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testTapHasHeaderAndData() throws IOException {
        byte[] tape = SpectrumTape.encodeTap(SpectrumTape.TYPE_CODE, "Demo", 0x8123, 0x8000, DATA);

        assertArrayEquals(new byte[]{
                19, 0, 0, 3, 'D', 'e', 'm', 'o', ' ', ' ', ' ', ' ', ' ', ' ',
                3, 0, 0x23, (byte) 0x81, 0, (byte) 0x80, 1,
                5, 0, (byte) 0xFF, (byte) 0x80, 0x7F, 0, 0
        }, tape);
        List<FileLoader.Block> blocks = load(tape, FileLoader.Format.TAP);
        assertEquals(2, blocks.size());
        assertTrue(blocks.get(0).hasValidChecksum());
        assertTrue(blocks.get(1).hasValidChecksum());
    }

    @Test
    public void testNameIsCutAndHasOnlyPrintableCharacters() throws IOException {
        byte[] tape = SpectrumTape.encodeTap(SpectrumTape.TYPE_CODE, "Wide \u2603 name++", 0, 0, DATA);

        FileLoader.SpectrumHeader header = load(tape, FileLoader.Format.TAP).get(0).getSpectrumHeader().orElseThrow();
        assertEquals("Wide ? nam", header.getFileName());
    }

    @Test
    public void testHeadlessTapHasOneBlockWithGivenFlag() {
        assertArrayEquals(new byte[]{5, 0, 0x10, (byte) 0x80, 0x7F, 0, (byte) 0xEF},
                SpectrumTape.encodeHeadlessTap(0x10, DATA));
    }

    @Test
    public void testStandardTzx() throws IOException {
        byte[] tape = SpectrumTape.encodeTzx(SpectrumTape.TYPE_CODE, "Demo", 0x8123, 0x8000, DATA, STANDARD);

        List<FileLoader.Block> blocks = load(tape, FileLoader.Format.TZX);
        assertEquals(List.of(0x10, 0x10), ids(blocks));
        FileLoader.SpectrumHeader header = blocks.get(0).getSpectrumHeader().orElseThrow();
        assertEquals(0x8123, header.getParameter1());
        assertEquals(DATA.length, header.getDataLength());
        assertArrayEquals(new byte[]{(byte) 0xFF, (byte) 0x80, 0x7F, 0, 0}, blocks.get(1).getData());
        assertEquals(1000, blocks.get(1).buffer().getShort());
    }

    @Test
    public void testTurboTzxHasToneAndCustomPulses() throws IOException {
        TzxTiming timing = new TzxTiming(true, Map.of(TzxTiming.Field.TONE_COUNT, 900, TzxTiming.Field.ZERO_LENGTH, 500));
        byte[] tape = SpectrumTape.encodeTzx(SpectrumTape.TYPE_CODE, "Demo", 0, 0, DATA, timing);

        List<FileLoader.Block> blocks = load(tape, FileLoader.Format.TZX);
        assertEquals(List.of(0x10, 0x12, 0x11), ids(blocks));
        assertEquals(500, blocks.get(2).buffer().getShort(6));
        assertEquals(1710, blocks.get(2).buffer().getShort(8));
    }

    @Test
    public void testDataMustFitIntoOneBlock() {
        TzxTiming turbo = new TzxTiming(true, Map.of());
        byte[] largest = new byte[0xFFFD];
        byte[] tooLarge = new byte[0xFFFE];

        assertEquals(0xFFFF + 2, SpectrumTape.encodeHeadlessTap(0xFF, largest).length);
        assertThrows(IllegalArgumentException.class, () -> SpectrumTape.encodeHeadlessTap(0xFF, tooLarge));
        assertThrows(IllegalArgumentException.class, () -> SpectrumTape.encodeTap(3, "", 0, 0, tooLarge));
        assertThrows(IllegalArgumentException.class, () -> SpectrumTape.encodeTzx(3, "", 0, 0, tooLarge, STANDARD));
        SpectrumTape.encodeTzx(3, "", 0, 0, tooLarge, turbo); // the length of turbo data has 24 bits
    }

    @Test
    public void testInvalidTiming() {
        assertThrows(IllegalArgumentException.class, () -> new TzxTiming(true, Map.of(TzxTiming.Field.ONE_LENGTH, 0)));
        assertThrows(IllegalArgumentException.class, () -> new TzxTiming(true, Map.of(TzxTiming.Field.PAUSE, 0x10000)));
    }

    private static List<Integer> ids(List<FileLoader.Block> blocks) {
        List<Integer> ids = new ArrayList<>();
        blocks.forEach(block -> ids.add(block.getId()));
        return ids;
    }

    private List<FileLoader.Block> load(byte[] tape, FileLoader.Format format) throws IOException {
        List<FileLoader.Block> blocks = new ArrayList<>();
        FileLoader.load(Files.write(folder.newFile().toPath(), tape), format, blocks::add);
        return blocks;
    }
}
