/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;

/**
 * A CP/M 3 (CP/M Plus) file password entry.
 * <p>
 * CP/M 3 keeps the password of a file in a separate directory entry; the file entries keep the CP/M 2.2 layout.
 * The status is the user number of the file plus 16 ({@code 10h}–{@code 1Fh}), and the name is the name
 * of the protected file. The entry can be anywhere in the directory. The BDOS checks it only if the
 * {@link CpmPlusDiscLabel disc label} enables password protection.
 * <pre>
 * 1U F0 F1 F2 F3 F4 F5 F6 F7 E0 E1 E2 PM PB RR RR
 * P1 P2 P3 P4 P5 P6 P7 P8 RR RR RR RR RR RR RR RR
 * </pre>
 * <ul>
 *   <li>PM – password mode: bit 7 – password needed to read, bit 6 – to write, bit 5 – to delete</li>
 *   <li>PB – password decode byte</li>
 *   <li>P1–P8 – encoded password</li>
 *   <li>RR – reserved, 0</li>
 * </ul>
 * A password is stored encoded. The decode byte is the low byte of the sum of the 8 password characters
 * (padded with spaces). Each character is XORed with the decode byte and the result is stored in reverse order.
 * To decode, XOR the stored bytes with the decode byte and read them backwards. The encoding only hides the
 * password from a casual look at the disk. This class keeps the encoded bytes in {@link #password}, so that
 * {@link #toEntry()} writes them back unchanged, and the decoded password in {@link #passwordString}.
 * <p>
 * Some CP/M 2.2 systems (P2DOS) use statuses {@code 10h}–{@code 1Fh} for files in user areas 16–31 instead. Such
 * entries are read as passwords too.
 *
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – passwords</a>
 */
public class CpmPlusPassword implements CpmEntry {
    /** Status byte: the user number of the protected file plus 16. */
    public final byte status;
    /** Name of the protected file, 8 characters with the space padding. */
    public final String fileName;
    /** Extension of the protected file, 3 characters with the space padding. */
    public final String fileExt;

    /** Password mode byte (PM). */
    public final byte mode;
    /** Password decode byte (PB). */
    public final byte passwordDecodeByte;
    /** The 8 password bytes as stored, still encoded. */
    public final byte[] password;
    /** The decoded password, without the space padding. */
    public final String passwordString;

    /**
     * Creates a password entry.
     *
     * @param status             user number of the protected file plus 16
     * @param fileName           name of the protected file, without the extension
     * @param fileExt            extension of the protected file
     * @param mode               password mode byte
     * @param passwordDecodeByte password decode byte
     * @param password           the 8 encoded password bytes
     */
    public CpmPlusPassword(byte status, String fileName, String fileExt, byte mode, byte passwordDecodeByte,
                           byte[] password) {
        this.status = status;
        this.fileName = Objects.requireNonNull(fileName);
        this.fileExt = Objects.requireNonNull(fileExt);
        this.mode = mode;
        this.passwordDecodeByte = passwordDecodeByte;
        this.password = Objects.requireNonNull(password);
        this.passwordString = decode(password, passwordDecodeByte);
    }

    private static String decode(byte[] password, byte passwordDecodeByte) {
        byte[] decoded = new byte[password.length];
        for (int i = 0; i < password.length; i++) {
            decoded[i] = (byte) (password[password.length - 1 - i] ^ passwordDecodeByte);
        }
        return new String(decoded, StandardCharsets.ISO_8859_1).stripTrailing();
    }

    /**
     * Parses a password entry. The status is not checked. Bit 7 of the name bytes is cleared, as in names of files.
     *
     * @param entry 32 bytes of a directory entry, read from the current position
     * @return the password entry
     */
    public static CpmPlusPassword fromEntry(ByteBuffer entry) {
        byte status = entry.get();

        byte[] fileNameBytes = new byte[11];
        entry.get(fileNameBytes);
        for (int i = 0; i < fileNameBytes.length; i++) {
            fileNameBytes[i] = (byte) (fileNameBytes[i] & 0x7F);
        }

        String fileNameExt = new String(fileNameBytes);
        String fileName = fileNameExt.substring(0, 8);
        String fileExt = fileNameExt.substring(8);

        byte mode = entry.get();
        byte passwordDecodeByte = entry.get();

        entry.get();
        entry.get(); // 2 bytes reserved

        byte[] password = new byte[8];
        entry.get(password);

        return new CpmPlusPassword(status, fileName, fileExt, mode, passwordDecodeByte, password);
    }

    /**
     * Encodes this password entry.
     *
     * @return 32 bytes, positioned at 0
     */
    public ByteBuffer toEntry() {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put(status);

        byte[] fileNameBytes = new byte[11];
        int i;
        for (i = 0; i < fileName.length(); i++) {
            fileNameBytes[i] = (byte) (fileName.charAt(i) & 0x7F);
        }
        for (; i < 8; i++) {
            fileNameBytes[i] = 0x20; // space
        }
        for (; i < 8 + fileExt.length(); i++) {
            fileNameBytes[i] = (byte) (fileExt.charAt(i - 8) & 0x7F);
        }
        for (; i < 11; i++) {
            fileNameBytes[i] = 0x20; // space
        }

        entry.put(fileNameBytes);
        entry.put(mode);
        entry.put(passwordDecodeByte);
        entry.put((byte) 0);
        entry.put((byte) 0); // 2 bytes reserved
        entry.put(password);

        entry.position(0);
        entry.limit(ENTRY_SIZE);
        return entry;
    }

    /**
     * Returns the name of the protected file in the {@code NAME.EXT} form, without padding.
     *
     * @return the file name
     */
    public String getFileName() {
        String result = fileName.trim();

        String ext = fileExt.trim();
        if (!ext.isEmpty()) {
            result += "." + ext;
        }
        return result;
    }

    @Override
    public String toString() {
        return "'" + getFileName() + "'; mode=" + Integer.toHexString(mode & 0xFF) + "; passwordByte=" +
                Integer.toHexString(passwordDecodeByte & 0xFF) + "; password='" + passwordString + "'";
    }
}
