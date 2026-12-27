/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.number;

import net.emustudio.emulib.number.Numbers.Strategy;
import org.junit.Test;

import java.util.Arrays;

import static net.emustudio.emulib.number.Numbers.*;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class NumbersTest {

    @Test
    public void testReverseBitsInt() {
        assertEquals(3, reverseBits(6, 3));
        assertEquals(0xD96D, reverseBits(0xB69B, 16));
        assertEquals(0xB6D9, reverseBits(0xB69B, 8));
        assertEquals(0xD96DD96D, reverseBits(0xB69BB69B, 32));
        // zero/negative bits = identity
        assertEquals(0x12345678, reverseBits(0x12345678, 0));
        assertEquals(0x12345678, reverseBits(0x12345678, -1));
        assertEquals(0x12345678, reverseBits(0x12345678, -100));
        // more than 32 bits = full reverse
        assertEquals(Integer.reverse(0x12345678), reverseBits(0x12345678, 33));
        assertEquals(Integer.reverse(0x12345678), reverseBits(0x12345678, 64));
        // single bit
        assertEquals(0, reverseBits(0, 1));
        assertEquals(1, reverseBits(1, 1));
    }

    @Test
    public void testReverseBitsLong() {
        assertEquals(3L, reverseBits(6L, 3));
        assertEquals(0xD96DL, reverseBits(0xB69BL, 16));
        assertEquals(0xD9L, reverseBits(0xB69BL, 8));
        assertEquals(0xD96DD96DL, reverseBits(0xB69BB69BL, 32));
        // zero/negative bits
        assertEquals(0L, reverseBits(0x12345678L, 0));
        assertEquals(0L, reverseBits(0x12345678L, -1));
        assertEquals(0L, reverseBits(0x12345678L, -100));
        // 64 bits = full reverse
        assertEquals(Long.reverse(0x123456789ABCDEF0L), reverseBits(0x123456789ABCDEF0L, 64));
        // more than 64 bits = full reverse
        assertEquals(Long.reverse(0x123456789ABCDEF0L), reverseBits(0x123456789ABCDEF0L, 65));
        assertEquals(Long.reverse(0x123456789ABCDEF0L), reverseBits(0x123456789ABCDEF0L, 100));
        // single bit
        assertEquals(0L, reverseBits(0L, 1));
        assertEquals(1L, reverseBits(1L, 1));
    }

    @Test
    public void testReadBitsLittleEndian() {
        byte[] word = new byte[]{(byte) 0xAB, (byte) 0xCD, (byte) 0xEF, 0x12};
        assertEquals(0xEFC, readBits(word, 12, 12, Strategy.LITTLE_ENDIAN));

        byte[] word2 = new byte[]{(byte) 0xFA, (byte) 0xAF, 0, 0};
        assertEquals(0x7F, readBits(word2, 5, 8, Strategy.LITTLE_ENDIAN));

        assertEquals(0x60258220, readBits(new byte[]{0x20, (byte) 0x82, 0x25, 0x60}, 0, 32, Strategy.LITTLE_ENDIAN));
        assertEquals(0xAB, readBits(new byte[]{(byte) 0xAB}, 0, 8, Strategy.LITTLE_ENDIAN));
        assertEquals(1, readBits(new byte[]{0x01}, 0, 1, Strategy.LITTLE_ENDIAN));
        assertEquals(0, readBits(new byte[]{0x01}, 1, 1, Strategy.LITTLE_ENDIAN));
        // start beyond first byte
        assertEquals(0xAB, readBits(new byte[]{(byte) 0xFF, (byte) 0xAB}, 8, 8, Strategy.LITTLE_ENDIAN));
    }

    @Test
    public void testReadBitsBigEndian() {
        byte[] word = new byte[]{(byte) 0xAB, (byte) 0xCD, (byte) 0xEF, 0x12};
        assertEquals(0xDEF, readBits(word, 12, 12, Strategy.BIG_ENDIAN));

        byte[] word2 = new byte[]{(byte) 0xFA, (byte) 0xAF, 0, 0};
        assertEquals(0x55, readBits(word2, 5, 8, Strategy.BIG_ENDIAN));

        assertEquals(0x60258220, readBits(new byte[]{0x60, 0x25, (byte) 0x82, 0x20}, 0, 32, Strategy.BIG_ENDIAN));
        assertEquals(0xAB, readBits(new byte[]{(byte) 0xAB}, 0, 8, Strategy.BIG_ENDIAN));
        assertEquals(1, readBits(new byte[]{(byte) 0x80}, 0, 1, Strategy.BIG_ENDIAN));
        assertEquals(0, readBits(new byte[]{(byte) 0x80}, 1, 1, Strategy.BIG_ENDIAN));
    }

    @Test
    public void testReadBitsFromFiveBytes() {
        byte[] bytes = new byte[]{0x10, 0x32, 0x54, 0x76, (byte) 0x98};
        assertEquals(0x87654321, readBits(bytes, 4, 32, Strategy.LITTLE_ENDIAN));
        assertEquals(0x03254769, readBits(bytes, 4, 32, Strategy.BIG_ENDIAN));
        assertEquals(0x03254769 >>> 1, readBits(bytes, 4, 31, Strategy.BIG_ENDIAN));
    }

    @Test
    public void testReadZeroBits() {
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xFF};
        for (int start = 0; start <= 16; start++) {
            assertEquals(0, readBits(bytes, start, 0, Strategy.LITTLE_ENDIAN));
            assertEquals(0, readBits(bytes, start, 0, Strategy.BIG_ENDIAN));
        }
    }

    @Test
    public void testReadBitsReverseBits() {
        // 0xAB = 10101011, reversed = 11010101 = 0xD5
        byte[] word = new byte[]{(byte) 0xAB};
        assertEquals(0xD5, readBits(word, 0, 8, Strategy.LITTLE_ENDIAN | Strategy.REVERSE_BITS));
        assertEquals(0xD5, readBits(word, 0, 8, Strategy.BIG_ENDIAN | Strategy.REVERSE_BITS));
    }

    @Test
    public void testReadInt() {
        Byte[] word = {(byte) 0xAB, (byte) 0xCD, (byte) 0xEF, 0x12};
        assertEquals(0x12EFCDAB, readInt(word, Strategy.LITTLE_ENDIAN));
        assertEquals(0xABCDEF12, readInt(word, Strategy.BIG_ENDIAN));
        assertEquals(0xCDAB, readInt(new Byte[]{(byte) 0xAB, (byte) 0xCD}, Strategy.LITTLE_ENDIAN));
        assertEquals(0xABCD, readInt(new Byte[]{(byte) 0xAB, (byte) 0xCD}, Strategy.BIG_ENDIAN));
        assertEquals(0xAB, readInt(new Byte[]{(byte) 0xAB}, Strategy.BIG_ENDIAN));
        assertEquals(0, readInt(new Byte[0], Strategy.BIG_ENDIAN));
        // extra cells are ignored, higher-order bits of cells are cut
        assertEquals(0x12EFCDAB, readInt(new Integer[]{0xAB, 0xCD, 0xEF, 0x12, 0x30, 0x50}, Strategy.LITTLE_ENDIAN));
        assertEquals(0x0201, readInt(new Short[]{0x101, 0x302}, Strategy.LITTLE_ENDIAN));
        assertEquals(0xFFFFFFFF, readInt(new Byte[]{-1, -1, -1, -1}, Strategy.BIG_ENDIAN));
    }

    @Test
    public void testReadIntReverseBits() {
        assertEquals(0xD09060D0, readInt(new Byte[]{0xB, 6, 9, 0xB}, Strategy.REVERSE_BITS));
        assertEquals(0xD06090D0, readInt(new Byte[]{0xB, 6, 9, 0xB}, Strategy.REVERSE_BITS | Strategy.BIG_ENDIAN));
        assertEquals(0xD09060D0, readInt(new Integer[]{0x0B, 0x06, 0x09, 0x0B}, Strategy.REVERSE_BITS));
    }

    @Test
    public void testWriteInt() {
        Byte[] word = new Byte[4];
        writeInt(0x12EFCDAB, word, Strategy.LITTLE_ENDIAN);
        assertArrayEquals(new Byte[]{(byte) 0xAB, (byte) 0xCD, (byte) 0xEF, 0x12}, word);
        writeInt(0x0B06090B, word, Strategy.BIG_ENDIAN);
        assertArrayEquals(new Byte[]{0xB, 6, 9, 0xB}, word);
        writeInt(0xD06090D0, word, Strategy.REVERSE_BITS);
        assertArrayEquals(new Byte[]{0xB, 9, 6, 0xB}, word);
        writeInt(0xD06090D0, word, Strategy.REVERSE_BITS | Strategy.BIG_ENDIAN);
        assertArrayEquals(new Byte[]{0xB, 6, 9, 0xB}, word);

        // does not modify other cells
        Byte[] longer = new Byte[]{1, 2, 3, 4, 5, 6};
        writeInt(0x0B06090B, longer, Strategy.BIG_ENDIAN);
        assertArrayEquals(new Byte[]{0xB, 6, 9, 0xB, 5, 6}, longer);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void testWriteIntFewBytes() {
        writeInt(2, new Byte[2], Strategy.LITTLE_ENDIAN);
    }

    @Test
    public void testWriteThenReadRoundTrip() {
        int[] strategies = {Strategy.LITTLE_ENDIAN, Strategy.BIG_ENDIAN, Strategy.REVERSE_BITS,
                Strategy.REVERSE_BITS | Strategy.BIG_ENDIAN};
        Byte[] word = new Byte[4];
        for (int strategy : strategies) {
            writeInt(0xDEADBEEF, word, strategy);
            assertEquals(0xDEADBEEF, readInt(word, strategy));
        }
    }

    @Test
    public void testNativeBytesToBytes() {
        assertArrayEquals(new Byte[]{0, 1, -1}, nativeBytesToBytes(new byte[]{0, 1, -1}));
        assertArrayEquals(new Byte[0], nativeBytesToBytes(new byte[0]));
    }

    @Test
    public void testBcdConversions() {
        // bcd2bin
        assertEquals(44, bcd2bin(0x44));
        assertEquals(99, bcd2bin(0x99));
        assertEquals(0, bcd2bin(0x00));
        assertEquals(1, bcd2bin(0x01));
        assertEquals(10, bcd2bin(0x10));
        assertEquals(9, bcd2bin(0x09));
        assertEquals(19, bcd2bin(0x19));
        assertEquals(90, bcd2bin(0x90));

        // bin2bcd
        assertEquals(0x22, bin2bcd(22));
        assertEquals(0x99, bin2bcd(99));
        assertEquals(0x62, bin2bcd(62));
        assertEquals(0x81, bin2bcd(81));
        assertEquals(0x00, bin2bcd(0));
        assertEquals(0x09, bin2bcd(9));
        assertEquals(0x10, bin2bcd(10));
        assertEquals(0x50, bin2bcd(50));

        // round trip
        for (int i = 0; i < 100; i++) {
            assertEquals(i, bcd2bin(bin2bcd(i)));
        }
    }

    @Test
    public void testReadIntFromNativeBytes() {
        assertEquals(0xABCD, readInt(new byte[]{(byte) 0xAB, (byte) 0xCD}, Strategy.BIG_ENDIAN));
        assertEquals(0xCDAB, readInt(new byte[]{(byte) 0xAB, (byte) 0xCD}, Strategy.LITTLE_ENDIAN));

        byte[] bytes = {(byte) 0xAB, (byte) 0xCD, (byte) 0xEF, 0x12, 0x34, 0x56};
        for (int length = 0; length <= bytes.length; length++) {
            byte[] word = Arrays.copyOf(bytes, length);
            for (int strategy = 0; strategy < 8; strategy++) {
                assertEquals(readInt(nativeBytesToBytes(word), strategy), readInt(word, strategy));
            }
        }
    }

    @Test
    public void testParseEveryNotation() {
        assertParsed(32, "0x20");
        assertParsed(0xAB, "0XaB");
        assertParsed(0x1F, "1Fh");
        assertParsed(0xB, "bH");
        assertParsed(0x0B1, "0b1h");
        assertParsed(5, "101b");
        assertParsed(5, "0b101");
        assertParsed(0, "0b");
        assertParsed(15, "17o");
        assertParsed(15, "17Q");
        assertParsed(12, "12d");
        assertParsed(12, "12");
        assertParsed(12, "012");
        assertParsed(0, "0");
    }

    @Test
    public void testParseSign() {
        assertParsed(-32, "-0x20");
        assertParsed(32, "+20h");
        assertParsed(-5, "-101b");
        assertParsed(-15, "-17q");
        assertParsed(-12, "-12");
        assertParsed(0, "-0");
    }

    private static void assertParsed(int expected, String number) {
        assertEquals(number, expected, parseInt(number));
        assertEquals(number, expected, parseLong(number));
    }

    @Test
    public void testParseInvalid() {
        String[] invalid = {"", "-", "+", "ppp", "89o", "12b", "0x", "h", "d", "0x10h", "0x-1", "--1", " 1", "1 ",
                "1F", "0b12", "1.5", "0x1FFFFFFFFFFFFFFFF", "18446744073709551616", "99999999999999999999999", "١٢"};
        for (String number : invalid) {
            assertThrows(number, NumberFormatException.class, () -> parseInt(number));
            assertThrows(number, NumberFormatException.class, () -> parseLong(number));
        }
    }

    @Test
    public void testParseIntRange() {
        assertEquals(Integer.MIN_VALUE, parseInt("-0x80000000"));
        assertEquals(Integer.MAX_VALUE, parseInt("2147483647"));
        for (String number : new String[]{"2147483648", "0x80000000", "-0x80000001", "0xFFFFFFFFFF",
                "0xFFFFFFFFFFFFFFFF", "18446744073709551615"}) {
            assertThrows(number, NumberFormatException.class, () -> parseInt(number));
        }
    }

    @Test
    public void testParseLongRange() {
        assertEquals(Long.MAX_VALUE, parseLong("9223372036854775807"));
        assertEquals(Long.MIN_VALUE, parseLong("-9223372036854775808"));
        assertEquals(-1L, parseLong("0xFFFFFFFFFFFFFFFF"));
        assertEquals(-1L, parseLong("1777777777777777777777o"));
        assertEquals(Long.MIN_VALUE, parseLong("8000000000000000h"));
        for (String number : new String[]{"9223372036854775808", "18446744073709551615", "-9223372036854775809",
                "-0xFFFFFFFFFFFFFFFF", "2777777777777777777777o"}) {
            assertThrows(number, NumberFormatException.class, () -> parseLong(number));
        }
    }

    @Test
    public void testFormatHex() {
        assertEquals("0x0F", formatHex(0xF, 8));
        assertEquals("0xFF", formatHex((byte) -1, 8));
        assertEquals("0x031F", formatHex(0x031F, 16));
        assertEquals("0xFE5A231F", formatHex(0xFE5A231F, 32));
        assertEquals("0x0123456789ABCDEF", formatHex(0x0123456789ABCDEFL, 64));
        assertEquals("0xFFFFFFFFFFFFFFFF", formatHex(-1, 64));
    }

    @Test
    public void testFormatHexDigits() {
        assertEquals("1F", formatHexDigits(0x1F, 8));
        assertEquals("0000", formatHexDigits(0, 16));
        assertEquals("0E5A231F", formatHexDigits(0x0E5A231F, 32));
        assertEquals("000000000000001F", formatHexDigits(0x1F, 64));
        // widths which are not a multiple of 4; bits over the width are ignored
        assertEquals("1", formatHexDigits(0xFF, 1));
        assertEquals("3FF", formatHexDigits(-1, 10));
        assertEquals("23", formatHexDigits(0x123, 8));
    }

    @Test
    public void testFormatHexDigitsOfBytes() {
        assertEquals("3E 0A FF", formatHexDigits(new byte[]{0x3E, 0x0A, (byte) 0xFF}));
        assertEquals("00", formatHexDigits(new byte[1]));
        assertEquals("", formatHexDigits(new byte[0]));
    }

    @Test
    public void testFormatUnsigned() {
        assertEquals("255", formatUnsigned((byte) -1, 8));
        assertEquals("65535", formatUnsigned(-1, 16));
        assertEquals("4294967295", formatUnsigned(-1, 32));
        assertEquals("18446744073709551615", formatUnsigned(-1, 64));
        assertEquals("0", formatUnsigned(0x100, 8));
    }

    @Test
    public void testFormatSigned() {
        assertEquals("-1", formatSigned(0xFF, 8));
        assertEquals("127", formatSigned(0x7F, 8));
        assertEquals("-32768", formatSigned(0x8000, 16));
        assertEquals("-2147483648", formatSigned(0x80000000L, 32));
        assertEquals("-9223372036854775808", formatSigned(Long.MIN_VALUE, 64));
    }

    @Test
    public void testFormatBinary() {
        assertEquals("00100000", formatBinary(32, 8));
        assertEquals("0000101111", formatBinary(0x2F, 10));
        assertEquals("1000000000000001", formatBinary(0x8001, 16));
        assertEquals("1".repeat(32), formatBinary(-1, 32));
        assertEquals("0".repeat(63) + "1", formatBinary(1, 64));
    }

    @Test
    public void testFormatBinaryGrouped() {
        assertEquals("0010 0000", formatBinary(32, 8, 4));
        assertEquals("00 0010 1111", formatBinary(0x2F, 10, 4));
        assertEquals("0 000 101 111", formatBinary(0x2F, 10, 3));
        assertEquals("0000101111", formatBinary(0x2F, 10, 0));
        assertEquals("1", formatBinary(1, 1, 4));
    }

    @Test
    public void testFormatChar() {
        assertEquals("A", formatChar('A'));
        assertEquals(" ", formatChar(0x20));
        assertEquals("~", formatChar(0x7E));
        assertEquals(".", formatChar(0x7F));
        assertEquals(".", formatChar(0x0A));
        assertEquals(".", formatChar((byte) 0x80));
        assertEquals("A", formatChar(0x4241));
    }

    @Test
    public void testFormatFloat() {
        assertEquals("1.5", formatFloat(Float.floatToRawIntBits(1.5f), 32));
        assertEquals("-0.1", formatFloat(Double.doubleToRawLongBits(-0.1), 64));
        assertThrows(IllegalArgumentException.class, () -> formatFloat(0, 16));
    }

    @Test
    public void testFormatRejectsInvalidWidth() {
        for (int bits : new int[]{-1, 0, 65}) {
            assertThrows(IllegalArgumentException.class, () -> formatHex(0, bits));
            assertThrows(IllegalArgumentException.class, () -> formatUnsigned(0, bits));
            assertThrows(IllegalArgumentException.class, () -> formatSigned(0, bits));
            assertThrows(IllegalArgumentException.class, () -> formatBinary(0, bits));
        }
    }

    @Test
    public void testFormattedNumbersParseBack() {
        for (long value : new long[]{0, 1, 0x1F, Long.MAX_VALUE, Long.MIN_VALUE, -1}) {
            assertEquals(value, parseLong(formatHex(value, 64)));
            assertEquals(value, parseLong(formatSigned(value, 64)));
            assertEquals(value, parseLong(formatBinary(value, 64) + "b"));
        }
    }

    @Test
    public void testFormatOperandAsInDecoderTemplate() {
        assertEquals("A", formatOperand('c', new Bits(0x41, 8)));
        assertEquals("A", formatOperand('c', new Bits(0x41424344, 32)));
        assertEquals("254", formatOperand('d', new Bits(0xFE, 8)));
        assertEquals("-2", formatOperand('d', new Bits(-2, 32)));
        assertEquals("1.5", formatOperand('f', new Bits(Integer.reverseBytes(Float.floatToRawIntBits(1.5f)), 32)));
        assertEquals("NaN", formatOperand('f', new Bits(1, 16)));
        assertEquals("AB", formatOperand('s', new Bits(0x4142, 16)));
        assertEquals("fe", formatOperand('x', new Bits(0xFE, 8)));
        assertEquals("FE", formatOperand('X', new Bits(0xFE, 8)));
        assertEquals("%", formatOperand('%', new Bits(0xFE, 8)));
        assertEquals("q", formatOperand('q', new Bits(0xFE, 8)));
    }
}
