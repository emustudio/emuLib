/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import javax.annotation.concurrent.Immutable;
import java.nio.ByteBuffer;
import java.util.Objects;

import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;

/**
 * A CP/M 3 (CP/M Plus) disc label entry.
 * <p>
 * CP/M 3 keeps the volume name and the disk-wide settings for passwords and timestamps in one directory entry with
 * status {@code 20h}. The entry can be anywhere in the directory. Its mode byte tells the BDOS whether to check
 * file passwords and which timestamps to record.
 * <pre>
 * 20 F0 F1 F2 F3 F4 F5 F6 F7 E0 E1 E2 LB PB RR RR
 * P1 P2 P3 P4 P5 P6 P7 P8 D1 D1 D1 D1 D2 D2 D2 D2
 * </pre>
 * <ul>
 *   <li>F0–E2 – label name, 7-bit ASCII, padded with spaces</li>
 *   <li>LB – mode, see the {@code MODE_*} constants</li>
 *   <li>PB – password decode byte</li>
 *   <li>RR – reserved, 0</li>
 *   <li>P1–P8 – encoded password</li>
 *   <li>D1, D2 – label creation and update timestamps, in the {@link DateStamp} format</li>
 * </ul>
 * A password is stored encoded. The decode byte is the low byte of the sum of the 8 password characters
 * (padded with spaces). Each character is XORed with the decode byte and the result is stored in reverse order.
 * To decode, XOR the stored bytes with the decode byte and read them backwards. The encoding only hides the
 * password from a casual look at the disk. This class keeps the encoded bytes and does not decode them.
 *
 * @see <a href="https://www.seasip.info/Cpm/format31.html">CP/M 3.1 disc formats (seasip.info)</a>
 * @see <a href="https://manpages.debian.org/testing/cpmtools/cpm.5.en.html">cpm(5) – disc labels</a>
 */
@Immutable
public class CpmPlusDiscLabel implements CpmEntry {
    /** Status byte of a disc label entry. */
    public final static byte STATUS_LABEL = 0x20;

    /** Mode bit 0: the label exists. */
    public static final int MODE_LABEL_EXISTS = 0x01;
    /** Mode bit 4: record creation timestamps. Cannot be combined with {@link #MODE_TIMESTAMPS_ON_ACCESS}. */
    public static final int MODE_TIMESTAMPS_ON_CREATION = 0x10;
    /** Mode bit 5: record update timestamps. */
    public static final int MODE_TIMESTAMPS_ON_MODIFICATION = 0x20;
    /**
     * Mode bit 6: record access timestamps. They take the slot of the creation timestamp, which is why this bit and
     * {@link #MODE_TIMESTAMPS_ON_CREATION} cannot both be set.
     */
    public static final int MODE_TIMESTAMPS_ON_ACCESS = 0x40;
    /** Mode bit 7: the BDOS checks file passwords on this disk. */
    public static final int MODE_PASSWORD_PROTECTION = 0x80;

    /** Label name, 11 characters with the space padding. */
    public final String label;
    /** Mode byte (LB). */
    public final byte mode;
    /** Password decode byte (PB). */
    public final byte passwordDecodeByte;
    /** The 8 password bytes as stored, still encoded. */
    public final byte[] password;
    /** When the label was created. */
    public final DateStamp createStamp;
    /** When the label was last updated. */
    public final DateStamp modifyStamp;

    /**
     * Creates a label entry.
     *
     * @param label              label name; only the first 11 characters are written
     * @param mode               mode byte, see the {@code MODE_*} constants
     * @param passwordDecodeByte password decode byte
     * @param password           encoded password; only the first 8 bytes are written
     * @param createStamp        label creation timestamp
     * @param modifyStamp        label update timestamp
     */
    public CpmPlusDiscLabel(String label, byte mode, byte passwordDecodeByte, byte[] password,
                            DateStamp createStamp, DateStamp modifyStamp) {
        this.label = Objects.requireNonNull(label);
        this.mode = mode;
        this.passwordDecodeByte = passwordDecodeByte;
        this.password = Objects.requireNonNull(password);
        this.createStamp = Objects.requireNonNull(createStamp);
        this.modifyStamp = Objects.requireNonNull(modifyStamp);
    }

    /**
     * Parses a label entry. Bit 7 of the name bytes is cleared.
     *
     * @param entry 32 bytes of a directory entry, read from the current position
     * @return the label
     * @throws IllegalArgumentException if the status is not {@link #STATUS_LABEL}
     */
    public static CpmPlusDiscLabel fromEntry(ByteBuffer entry) {
        byte status = entry.get();
        if (status != STATUS_LABEL) {
            throw new IllegalArgumentException("Invalid entry status (expected " + STATUS_LABEL + ")");
        }
        byte[] labelBytes = new byte[11];
        entry.get(labelBytes);
        for (int i = 0; i < labelBytes.length; i++) {
            labelBytes[i] = (byte) (labelBytes[i] & 0x7F);
        }
        String label = new String(labelBytes);

        byte mode = entry.get();
        byte passwordDecodeByte = entry.get();

        // 2 reserved bytes
        entry.get();
        entry.get();

        // 8 password bytes
        byte[] password = new byte[8];
        entry.get(password);

        // 4 bytes creation timestamp (days low, days high, hour BCD, minute BCD)
        DateStamp createStamp = readDateStamp(entry);
        // 4 bytes modification timestamp
        DateStamp modifyStamp = readDateStamp(entry);

        return new CpmPlusDiscLabel(label, mode, passwordDecodeByte, password, createStamp, modifyStamp);
    }

    private static DateStamp readDateStamp(ByteBuffer entry) {
        int days = (entry.get() & 0xFF) | ((entry.get() & 0xFF) << 8);
        int hour = net.emustudio.emulib.Numbers.bcd2bin(entry.get() & 0xFF);
        int minute = net.emustudio.emulib.Numbers.bcd2bin(entry.get() & 0xFF);
        return new DateStamp(days, hour, minute);
    }

    private static void writeDateStamp(ByteBuffer entry, DateStamp stamp) {
        entry.put((byte) (stamp.days & 0xFF));
        entry.put((byte) (stamp.days >>> 8));
        entry.put((byte) net.emustudio.emulib.Numbers.bin2bcd(stamp.hour & 0xFF));
        entry.put((byte) net.emustudio.emulib.Numbers.bin2bcd(stamp.minute & 0xFF));
    }

    /**
     * Encodes this label.
     *
     * @return 32 bytes, positioned at 0
     */
    public ByteBuffer toEntry() {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put(STATUS_LABEL);

        byte[] labelBytes = new byte[11];
        int i;
        for (i = 0; i < label.length() && i < 11; i++) {
            labelBytes[i] = (byte) label.charAt(i);
        }
        for (; i < 11; i++) {
            labelBytes[i] = 0x20; // space
        }
        entry.put(labelBytes);
        entry.put(mode);
        entry.put(passwordDecodeByte);

        // 2 reserved bytes
        entry.put((byte) 0);
        entry.put((byte) 0);

        // 8 password bytes
        byte[] pw = new byte[8];
        System.arraycopy(password, 0, pw, 0, Math.min(password.length, 8));
        entry.put(pw);

        // timestamps
        writeDateStamp(entry, createStamp);
        writeDateStamp(entry, modifyStamp);

        entry.position(0);
        entry.limit(ENTRY_SIZE);
        return entry;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("'").append(label.trim()).append("'");
        sb.append("; mode=").append(Integer.toHexString(mode & 0xFF));
        if ((mode & MODE_LABEL_EXISTS) != 0) sb.append(" [label]");
        if ((mode & MODE_TIMESTAMPS_ON_CREATION) != 0) sb.append(" [create-ts]");
        if ((mode & MODE_TIMESTAMPS_ON_MODIFICATION) != 0) sb.append(" [modify-ts]");
        if ((mode & MODE_TIMESTAMPS_ON_ACCESS) != 0) sb.append(" [access-ts]");
        if ((mode & MODE_PASSWORD_PROTECTION) != 0) sb.append(" [password]");
        sb.append("; created=").append(createStamp);
        sb.append("; modified=").append(modifyStamp);
        return sb.toString();
    }
}
