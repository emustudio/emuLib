/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.number;

import net.jcip.annotations.ThreadSafe;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Parsing, formatting, bit, byte-order and BCD operations on numbers and memory cells.
 * <p>
 * emuStudio, plugins and generated instruction decoders use this class for every number they show or read, so numbers
 * look and parse the same everywhere.
 * <p>
 * The {@code format...} methods take a value and its width in bits, and use only that many lowest bits of the value.
 * Sign extension therefore does not matter: {@code formatHex((byte) -1, 8)} is {@code "0xFF"}.
 */
@ThreadSafe
public final class Numbers {
    private static final char[] HEX_DIGITS = "0123456789ABCDEF".toCharArray();
    private static final int[] REVERSED_BYTES = new int[256];
    private static final int[] BCD_TO_BIN = new int[256];
    private static final int[] BIN_TO_BCD = new int[100];

    static {
        for (int i = 0; i < 256; i++) {
            REVERSED_BYTES[i] = Integer.reverse(i) >>> 24;
            BCD_TO_BIN[i] = (i >> 4) * 10 + (i & 0xF);
        }
        for (int i = 0; i < 100; i++) {
            BIN_TO_BCD[i] = ((i / 10) << 4) | (i % 10);
        }
    }

    private Numbers() {
    }

    /**
     * Strategy defining how bytes are combined into a number. Strategies can be combined with | (or) operator.
     */
    public static final class Strategy {
        private Strategy() {
        }

        /**
         * Bytes are read/written in the little endian (the default, if BIG_ENDIAN is not set)
         */
        public final static int LITTLE_ENDIAN = 1;

        /**
         * Bytes are read/written in the big endian
         */
        public final static int BIG_ENDIAN = 2;

        /**
         * Bits in particular bytes are reversed
         */
        public final static int REVERSE_BITS = 4;
    }

    /**
     * Reverse bits in integer (max 32-bit) value.
     *
     * @param value        value which bits will be reversed
     * @param numberOfBits how many bits should be reversed. If the value has more bits, the rest will be preserved.
     * @return value with reversed bits
     */
    public static int reverseBits(int value, int numberOfBits) {
        if (numberOfBits <= 0) {
            return value;
        }
        if (numberOfBits >= 32) {
            return Integer.reverse(value);
        }
        int mask = -1 >>> (32 - numberOfBits);
        return (value & ~mask) | (Integer.reverse(value & mask) >>> (32 - numberOfBits));
    }

    /**
     * Reverse bits in long (max 64-bit) value.
     * <p>
     * Unlike {@link #reverseBits(int, int)}, higher bits of {@code value} are discarded (not preserved), and
     * {@code numberOfBits <= 0} yields {@code 0}.
     *
     * @param value        value which bits will be reversed
     * @param numberOfBits how many lowest bits should be reversed
     * @return value with the lowest {@code numberOfBits} bits reversed and higher bits cleared
     */
    public static long reverseBits(long value, int numberOfBits) {
        if (numberOfBits <= 0) {
            return 0;
        }
        if (numberOfBits >= 64) {
            return Long.reverse(value);
        }
        return Long.reverse(value & (-1L >>> (64 - numberOfBits))) >>> (64 - numberOfBits);
    }

    /**
     * Reads an arbitrary number of bits (max 32) from bytes.
     * <p>
     * If the strategy is LITTLE_ENDIAN, bits are read from LSB to MSB. If it is BIG_ENDIAN, bits are read from MSB
     * to LSB.
     *
     * @param bytes    bytes
     * @param start    the bit index where reading starts
     * @param length   the number of bits to read
     * @param strategy combination of {@link Strategy} flags
     * @return the bits read
     */
    public static int readBits(byte[] bytes, int start, int length, int strategy) {
        if (length == 0) {
            return 0;
        }
        int startByte = start >>> 3;
        int endByte = (start + length - 1) >>> 3;
        boolean bigEndian = (strategy & Strategy.BIG_ENDIAN) != 0;
        boolean reverse = (strategy & Strategy.REVERSE_BITS) != 0;

        long value = 0;     // 32 bits can be spread over 5 bytes
        for (int i = 0; i <= endByte - startByte; i++) {
            int cell = bytes[bigEndian ? startByte + i : endByte - i] & 0xFF;
            value = (value << 8) | (reverse ? REVERSED_BYTES[cell] : cell);
        }
        int shift = bigEndian ? (8 - ((start + length) & 7)) & 7 : start & 7;
        long clear = (1L << length) - 1;
        return (int) ((value >>> shift) & clear);
    }

    /**
     * Combines up to 4 memory cells into an integer.
     * <p>
     * Each cell represents one byte; higher-order bits of a cell are cut. If there are more than 4 cells, only the
     * first 4 are used. If there are fewer, the missing most significant bytes are zero.
     *
     * @param word     the cells (e.g. {@code Byte[]}, {@code Short[]} or {@code Integer[]})
     * @param strategy combination of {@link Strategy} flags
     * @return 32-bit value
     */
    public static int readInt(Number[] word, int strategy) {
        boolean bigEndian = (strategy & Strategy.BIG_ENDIAN) != 0;
        boolean reverse = (strategy & Strategy.REVERSE_BITS) != 0;
        int length = Math.min(4, word.length);

        int value = 0;
        for (int i = 0; i < length; i++) {
            int cell = word[bigEndian ? i : length - 1 - i].intValue() & 0xFF;
            value = (value << 8) | (reverse ? REVERSED_BYTES[cell] : cell);
        }
        return value;
    }

    /**
     * Combines up to 4 bytes into an integer. It works like {@link #readInt(Number[], int)}.
     *
     * @param word     the bytes
     * @param strategy combination of {@link Strategy} flags
     * @return 32-bit value
     */
    public static int readInt(byte[] word, int strategy) {
        return readBits(word, 0, Math.min(4, word.length) * 8, strategy);
    }

    /**
     * Splits an integer into 4 bytes. It is the inverse of {@link #readInt(Number[], int)}.
     *
     * @param value    the value
     * @param output   the output; must have space for 4 bytes. Other elements are untouched.
     * @param strategy combination of {@link Strategy} flags
     */
    public static void writeInt(int value, Byte[] output, int strategy) {
        boolean bigEndian = (strategy & Strategy.BIG_ENDIAN) != 0;
        boolean reverse = (strategy & Strategy.REVERSE_BITS) != 0;

        for (int i = 0; i < 4; i++) {
            int cell = (value >>> (i * 8)) & 0xFF;
            output[bigEndian ? 3 - i : i] = (byte) (reverse ? REVERSED_BYTES[cell] : cell);
        }
    }

    /**
     * Converts native byte[] array to boxed Byte[] array (e.g. for writing into memory).
     *
     * @param array native byte[] array
     * @return boxed Byte[] array
     */
    public static Byte[] nativeBytesToBytes(byte[] array) {
        Byte[] result = new Byte[array.length];
        for (int i = 0; i < array.length; i++) {
            result[i] = array[i];
        }
        return result;
    }

    /**
     * Converts packed BCD code (1 byte, 2 BCD digits) to binary.
     *
     * @param bcd packed BCD code
     * @return binary number
     */
    public static int bcd2bin(int bcd) {
        return BCD_TO_BIN[bcd & 0xFF];
    }

    /**
     * Converts a binary number into packed BCD (1 byte, 2 BCD digits).
     *
     * @param bin binary number (0-99)
     * @return number in packed BCD code
     */
    public static int bin2bcd(int bin) {
        return BIN_TO_BCD[bin];
    }

    /**
     * Parses a number that fits into 32 bits.
     * <p>
     * The syntax is the one of {@link #parseLong(String)}. The value must be between {@link Integer#MIN_VALUE} and
     * {@link Integer#MAX_VALUE}, whatever its radix.
     *
     * @param number the number text
     * @return parsed value
     * @throws NumberFormatException if the text is not a number in a recognized format, or it is out of range
     */
    public static int parseInt(String number) throws NumberFormatException {
        ParsedNumber parsed = ParsedNumber.of(number);
        long value = parsed.signedValue();
        if (value != (int) value || (parsed.magnitude < 0 && !parsed.negative)) {
            throw outOfRange(number);
        }
        return (int) value;
    }

    /**
     * Parses a number that fits into 64 bits.
     * <p>
     * Accepted syntax (case-insensitive, no surrounding whitespace): optional sign {@code +}/{@code -}, followed by
     * <ul>
     *   <li>{@code 0x} prefix or {@code h} suffix: hexadecimal ({@code 0x1F}, {@code 1Fh})</li>
     *   <li>{@code 0b} prefix or {@code b} suffix: binary ({@code 0b101}, {@code 101b})</li>
     *   <li>{@code o} or {@code q} suffix: octal ({@code 17o}, {@code 17q})</li>
     *   <li>{@code d} suffix or no affix: decimal ({@code 12d}, {@code 12}; leading zeros are decimal too)</li>
     * </ul>
     * A suffix wins over the prefix {@code 0b}: {@code 0b1h} is hexadecimal.
     * <p>
     * Decimal numbers must be in the range of {@code long}. Hexadecimal, binary and octal numbers without a minus sign
     * describe bits and may use all 64 of them, so {@code 0xFFFFFFFFFFFFFFFF} is {@code -1}.
     *
     * @param number the number text
     * @return parsed value
     * @throws NumberFormatException if the text is not a number in a recognized format, or it is out of range
     */
    public static long parseLong(String number) throws NumberFormatException {
        ParsedNumber parsed = ParsedNumber.of(number);
        if (parsed.magnitude < 0 && !parsed.negative && parsed.radix == 10) {
            throw outOfRange(number);
        }
        return parsed.signedValue();
    }

    /**
     * Formats a value as a hexadecimal number with the prefix {@code 0x}, in uppercase, padded with zeros to the width.
     *
     * @param value the value
     * @param bits  width of the value in bits (1 to 64)
     * @return for example {@code "0x001F"} for 16 bits
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatHex(long value, int bits) {
        return "0x" + formatHexDigits(value, bits);
    }

    /**
     * Formats a value as {@link #formatHex(long, int)} does, but without the prefix. Grids of numbers use this form.
     *
     * @param value the value
     * @param bits  width of the value in bits (1 to 64)
     * @return for example {@code "001F"} for 16 bits
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatHexDigits(long value, int bits) {
        long remaining = value & mask(bits);
        char[] result = new char[(bits + 3) >>> 2];
        for (int i = result.length - 1; i >= 0; i--) {
            result[i] = HEX_DIGITS[(int) (remaining & 0xF)];
            remaining >>>= 4;
        }
        return new String(result);
    }

    /**
     * Formats bytes as hexadecimal digits separated by spaces.
     *
     * @param bytes the bytes
     * @return for example {@code "3E 0A"}; an empty string for no bytes
     */
    public static String formatHexDigits(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 3);
        for (byte value : bytes) {
            if (result.length() > 0) {
                result.append(' ');
            }
            result.append(HEX_DIGITS[(value >>> 4) & 0xF]).append(HEX_DIGITS[value & 0xF]);
        }
        return result.toString();
    }

    /**
     * Formats a value as an unsigned decimal number.
     *
     * @param value the value
     * @param bits  width of the value in bits (1 to 64)
     * @return for example {@code "255"} for {@code -1} in 8 bits
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatUnsigned(long value, int bits) {
        return Long.toUnsignedString(value & mask(bits));
    }

    /**
     * Formats a value as a signed decimal number in two's complement; the highest bit of the width is the sign.
     *
     * @param value the value
     * @param bits  width of the value in bits (1 to 64)
     * @return for example {@code "-1"} for {@code 0xFF} in 8 bits
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatSigned(long value, int bits) {
        checkBits(bits);
        int shift = 64 - bits;
        return Long.toString((value << shift) >> shift);
    }

    /**
     * Formats a value as binary digits, padded with zeros to the width.
     *
     * @param value the value
     * @param bits  width of the value in bits (1 to 64)
     * @return binary digits without a prefix or suffix
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatBinary(long value, int bits) {
        return formatBinary(value, bits, 0);
    }

    /**
     * Formats a value as binary digits, padded with zeros to the width, in groups separated by a space.
     * <p>
     * Groups are counted from the least significant bit, e.g. {@code formatBinary(0x2F, 10, 4)} is
     * {@code "00 0010 1111"}.
     *
     * @param value     the value
     * @param bits      width of the value in bits (1 to 64)
     * @param groupBits number of bits in a group; if &lt;= 0, bits are not grouped
     * @return binary digits without a prefix or suffix
     * @throws IllegalArgumentException if {@code bits} is not between 1 and 64
     */
    public static String formatBinary(long value, int bits, int groupBits) {
        checkBits(bits);
        StringBuilder result = new StringBuilder(bits * 2);
        for (int bit = bits - 1; bit >= 0; bit--) {
            result.append((value >>> bit & 1) == 0 ? '0' : '1');
            if (groupBits > 0 && bit > 0 && bit % groupBits == 0) {
                result.append(' ');
            }
        }
        return result.toString();
    }

    /**
     * Formats the lowest 8 bits of a value as a character.
     *
     * @param value the value
     * @return the ASCII character, or {@code "."} if it is not printable
     */
    public static String formatChar(long value) {
        int character = (int) (value & 0xFF);
        return character >= 0x20 && character < 0x7F ? String.valueOf((char) character) : ".";
    }

    /**
     * Formats bits of an IEEE 754 floating-point number.
     *
     * @param value the bits, as returned by {@link Float#floatToRawIntBits(float)} or
     *              {@link Double#doubleToRawLongBits(double)}
     * @param bits  32 or 64
     * @return the number as Java prints it
     * @throws IllegalArgumentException if {@code bits} is neither 32 nor 64
     */
    public static String formatFloat(long value, int bits) {
        switch (bits) {
            case 32: return Float.toString(Float.intBitsToFloat((int) value));
            case 64: return Double.toString(Double.longBitsToDouble(value));
            default: throw new IllegalArgumentException("A float has 32 or 64 bits, not " + bits);
        }
    }

    /**
     * Formats an instruction operand. Decoders generated by edigen call it for each parameter of a mnemonic format.
     *
     * <table>
     *   <caption>Formatting characters</caption>
     *   <tr><th>Character</th><th>Result</th></tr>
     *   <tr><td>{@code c}</td><td>the first byte as an ISO-8859-1 character</td></tr>
     *   <tr><td>{@code d}</td><td>signed 32-bit integer; a shorter operand is therefore printed as unsigned</td></tr>
     *   <tr><td>{@code f}</td><td>32-bit float in little endian, {@code NaN} for a shorter operand</td></tr>
     *   <tr><td>{@code s}</td><td>the bytes as ISO-8859-1 characters, without NUL characters</td></tr>
     *   <tr><td>{@code x}, {@code X}</td><td>hexadecimal number in lowercase or uppercase, without prefix and
     *   padding</td></tr>
     *   <tr><td>any other</td><td>the character itself</td></tr>
     * </table>
     *
     * @param format  the formatting character
     * @param operand the operand
     * @return formatted operand
     */
    public static String formatOperand(char format, Bits operand) {
        switch (format) {
            case 'c':
                int firstByte = 4 - Math.max(1, Math.min(4, (operand.length + 7) >>> 3));
                return new String(operand.toBytes(), firstByte, 1, StandardCharsets.ISO_8859_1);
            case 'd':
                return Integer.toString(operand.number);
            case 'f':
                return operand.length == 32 ? formatFloat(Integer.reverseBytes(operand.number), 32) : "NaN";
            case 's':
                return new String(operand.toBytes(), StandardCharsets.ISO_8859_1).replace("\0", "");
            case 'x':
                return Integer.toHexString(operand.number);
            case 'X':
                return Integer.toHexString(operand.number).toUpperCase(Locale.ROOT);
            default:
                return String.valueOf(format);
        }
    }

    private static void checkBits(int bits) {
        if (bits < 1 || bits > 64) {
            throw new IllegalArgumentException("Width must be 1 to 64 bits, not " + bits);
        }
    }

    private static long mask(int bits) {
        checkBits(bits);
        return -1L >>> (64 - bits);
    }

    private static NumberFormatException outOfRange(String number) {
        return new NumberFormatException("Number out of range: " + number);
    }

    private static final class ParsedNumber {
        private final boolean negative;
        private final int radix;
        private final long magnitude; // unsigned

        private ParsedNumber(boolean negative, int radix, long magnitude) {
            this.negative = negative;
            this.radix = radix;
            this.magnitude = magnitude;
        }

        static ParsedNumber of(String number) {
            int start = 0;
            int end = number.length();
            boolean negative = false;
            if (end > 0 && (number.charAt(0) == '-' || number.charAt(0) == '+')) {
                negative = number.charAt(0) == '-';
                start++;
            }

            int radix;
            if (hasPrefix(number, start, 'x')) {
                radix = 16;
                start += 2;
            } else {
                radix = end > start ? suffixRadix(number.charAt(end - 1)) : 0;
                if (radix != 0) {
                    end--;
                } else if (hasPrefix(number, start, 'b')) {
                    radix = 2;
                    start += 2;
                } else {
                    radix = 10;
                }
            }
            if (start >= end) {
                throw new NumberFormatException("Number not recognized: " + number);
            }

            long limit = Long.divideUnsigned(-1L, radix);
            long magnitude = 0;
            for (int i = start; i < end; i++) {
                int digit = digit(number.charAt(i));
                if (digit >= radix) {
                    throw new NumberFormatException("Number not recognized: " + number);
                }
                long next = magnitude * radix + digit;
                if (Long.compareUnsigned(magnitude, limit) > 0 || Long.compareUnsigned(next, digit) < 0) {
                    throw outOfRange(number);
                }
                magnitude = next;
            }
            if (negative && Long.compareUnsigned(magnitude, Long.MIN_VALUE) > 0) {
                throw outOfRange(number);
            }
            return new ParsedNumber(negative, radix, magnitude);
        }

        long signedValue() {
            return negative ? -magnitude : magnitude;
        }

        private static boolean hasPrefix(String number, int start, char radixLetter) {
            return number.length() > start + 2 && number.charAt(start) == '0'
                    && Character.toLowerCase(number.charAt(start + 1)) == radixLetter;
        }

        private static int suffixRadix(char suffix) {
            switch (Character.toLowerCase(suffix)) {
                case 'h': return 16;
                case 'b': return 2;
                case 'o': case 'q': return 8;
                case 'd': return 10;
                default: return 0;
            }
        }

        private static int digit(char c) {
            if (c >= '0' && c <= '9') return c - '0';
            if (c >= 'a' && c <= 'f') return c - 'a' + 10;
            if (c >= 'A' && c <= 'F') return c - 'A' + 10;
            return Integer.MAX_VALUE;
        }
    }
}
