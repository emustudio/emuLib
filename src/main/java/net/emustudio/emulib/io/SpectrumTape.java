/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static net.emustudio.emulib.io.TzxTiming.Field.*;

/**
 * Encoder of ZX Spectrum tapes. The result can be loaded with {@link FileLoader}.
 */
public final class SpectrumTape {
    /**
     * Header type of a memory block. Its first parameter is the start address and the second one is 32768.
     */
    public static final int TYPE_CODE = 3;

    private static final byte[] TZX_SIGNATURE = "ZXTape!\032".getBytes(StandardCharsets.US_ASCII);
    private static final int HEADER_FLAG = 0;
    private static final int DATA_FLAG = 0xFF;
    private static final int WORD_MAX = 0xFFFF;
    private static final int PACKET_OVERHEAD = 2; // flag and checksum

    private SpectrumTape() {
    }

    /**
     * Encodes a header and its data as two TAP blocks. TAP blocks can be appended to an existing TAP file.
     *
     * @param type       0 = program, 1 = number array, 2 = character array, 3 = code
     * @param name       file name; it is cut to 10 characters, and characters outside of ASCII are replaced with '?'
     * @param parameter1 the first header parameter, see {@link FileLoader.SpectrumHeader#getParameter1()}
     * @param parameter2 the second header parameter, see {@link FileLoader.SpectrumHeader#getParameter2()}
     * @param data       data
     * @return TAP blocks
     * @throws IllegalArgumentException if data does not fit into one block
     */
    public static byte[] encodeTap(int type, String name, int parameter1, int parameter2, byte[] data) {
        requireSize(data, WORD_MAX - PACKET_OVERHEAD);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writeTapBlock(bytes, header(type, name, data.length, parameter1, parameter2));
        writeTapBlock(bytes, packet(DATA_FLAG, data));
        return bytes.toByteArray();
    }

    /**
     * Encodes data without a header as one TAP block.
     *
     * @param flag the first byte of the block; standard data blocks have 255
     * @param data data
     * @return TAP block
     * @throws IllegalArgumentException if data does not fit into one block
     */
    public static byte[] encodeHeadlessTap(int flag, byte[] data) {
        requireSize(data, WORD_MAX - PACKET_OVERHEAD);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writeTapBlock(bytes, packet(flag, data));
        return bytes.toByteArray();
    }

    /**
     * Encodes a header and its data as a whole TZX file. The header always has the standard speed.
     *
     * @param type       0 = program, 1 = number array, 2 = character array, 3 = code
     * @param name       file name; it is cut to 10 characters, and characters outside of ASCII are replaced with '?'
     * @param parameter1 the first header parameter, see {@link FileLoader.SpectrumHeader#getParameter1()}
     * @param parameter2 the second header parameter, see {@link FileLoader.SpectrumHeader#getParameter2()}
     * @param data       data
     * @param timing     timing of the tape
     * @return TZX file
     * @throws IllegalArgumentException if data does not fit into one block
     */
    public static byte[] encodeTzx(int type, String name, int parameter1, int parameter2, byte[] data, TzxTiming timing) {
        requireSize(data, timing.isTurbo() ? WORD_MAX : WORD_MAX - PACKET_OVERHEAD);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes(TZX_SIGNATURE);
        bytes.write(1);
        bytes.write(20);
        writeStandardBlock(bytes, timing.get(PAUSE), header(type, name, data.length, parameter1, parameter2));
        if (timing.isTurbo()) {
            writeTurboBlock(bytes, timing, packet(DATA_FLAG, data));
        } else {
            writeStandardBlock(bytes, timing.get(PAUSE), packet(DATA_FLAG, data));
        }
        return bytes.toByteArray();
    }

    private static void requireSize(byte[] data, int maximum) {
        if (data.length > maximum) {
            throw new IllegalArgumentException("The data is too large for one Spectrum tape block");
        }
    }

    private static byte[] header(int type, String name, int size, int parameter1, int parameter2) {
        ByteArrayOutputStream header = new ByteArrayOutputStream(17);
        header.write(type);
        byte[] tapeName = new byte[10];
        Arrays.fill(tapeName, (byte) ' ');
        int[] characters = name.codePoints().limit(tapeName.length).toArray();
        for (int i = 0; i < characters.length; i++) {
            int character = characters[i];
            tapeName[i] = (byte) (character >= 32 && character <= 126 ? character : '?');
        }
        header.writeBytes(tapeName);
        writeWord(header, size);
        writeWord(header, parameter1);
        writeWord(header, parameter2);
        return packet(HEADER_FLAG, header.toByteArray());
    }

    private static byte[] packet(int flag, byte[] payload) {
        byte[] bytes = new byte[payload.length + PACKET_OVERHEAD];
        bytes[0] = (byte) flag;
        System.arraycopy(payload, 0, bytes, 1, payload.length);
        int checksum = flag;
        for (byte value : payload) {
            checksum ^= value;
        }
        bytes[bytes.length - 1] = (byte) checksum;
        return bytes;
    }

    private static void writeTapBlock(ByteArrayOutputStream bytes, byte[] packet) {
        writeWord(bytes, packet.length);
        bytes.writeBytes(packet);
    }

    private static void writeStandardBlock(ByteArrayOutputStream bytes, int pause, byte[] packet) {
        bytes.write(0x10);
        writeWord(bytes, pause);
        writeTapBlock(bytes, packet);
    }

    private static void writeTurboBlock(ByteArrayOutputStream bytes, TzxTiming timing, byte[] packet) {
        if (timing.get(TONE_COUNT) > 0) {
            bytes.write(0x12);
            writeWord(bytes, timing.get(TONE_LENGTH));
            writeWord(bytes, timing.get(TONE_COUNT));
        }
        bytes.write(0x11);
        writeWord(bytes, timing.get(PILOT_LENGTH));
        writeWord(bytes, timing.get(SYNC1_LENGTH));
        writeWord(bytes, timing.get(SYNC2_LENGTH));
        writeWord(bytes, timing.get(ZERO_LENGTH));
        writeWord(bytes, timing.get(ONE_LENGTH));
        writeWord(bytes, timing.get(PILOT_COUNT));
        bytes.write(8);
        writeWord(bytes, timing.get(PAUSE));
        writeWord(bytes, packet.length);
        bytes.write(packet.length >>> 16);
        bytes.writeBytes(packet);
    }

    private static void writeWord(ByteArrayOutputStream bytes, int value) {
        bytes.write(value);
        bytes.write(value >>> 8);
    }
}
