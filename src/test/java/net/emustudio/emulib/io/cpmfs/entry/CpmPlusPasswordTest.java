/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.cpmfs.entry;

import org.junit.Test;

import java.nio.ByteBuffer;

import static net.emustudio.emulib.io.cpmfs.entry.CpmFile.ENTRY_SIZE;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CpmPlusPasswordTest {
    // "ABC     ": decode byte = sum of the 8 bytes = 66h; each byte XOR 66h, stored backwards
    private static final byte[] ENCODED_ABC = {0x46, 0x46, 0x46, 0x46, 0x46, 0x25, 0x24, 0x27};

    @Test
    public void testFromEntryParsesAll() {
        ByteBuffer entry = ByteBuffer.allocate(ENTRY_SIZE);
        entry.put((byte) 0x10); // status (user 0 + 16)
        entry.put("HELLO   COM".getBytes()); // 11 bytes
        entry.put((byte) 0xE0); // mode (read+write+delete)
        entry.put((byte) 0x66); // password decode byte
        entry.put((byte) 0); // reserved
        entry.put((byte) 0); // reserved
        entry.put(ENCODED_ABC); // 8 bytes
        entry.flip();

        CpmPlusPassword pw = CpmPlusPassword.fromEntry(entry);
        assertEquals(0x10, pw.status);
        assertEquals("HELLO.COM", pw.getFileName());
        assertEquals((byte) 0xE0, pw.mode);
        assertEquals((byte) 0x66, pw.passwordDecodeByte);
        assertArrayEquals(ENCODED_ABC, pw.password);
        assertEquals("ABC", pw.passwordString);
    }

    @Test
    public void testRoundTrip() {
        CpmPlusPassword original = new CpmPlusPassword(
                (byte) 0x12, "TESTFILE", "TXT",
                (byte) 0x80, (byte) 0x33, "PASS1234".getBytes()
        );
        ByteBuffer entry = original.toEntry();
        CpmPlusPassword parsed = CpmPlusPassword.fromEntry(entry);

        assertEquals(original.status, parsed.status);
        assertEquals(original.getFileName(), parsed.getFileName());
        assertEquals(original.mode, parsed.mode);
        assertEquals(original.passwordDecodeByte, parsed.passwordDecodeByte);
        assertEquals(original.passwordString, parsed.passwordString);
    }

    @Test
    public void testExtensionRoundTrip() {
        CpmPlusPassword pw = new CpmPlusPassword(
                (byte) 0x10, "AB      ", "XYZ",
                (byte) 0, (byte) 0, new byte[8]
        );
        ByteBuffer entry = pw.toEntry();
        CpmPlusPassword parsed = CpmPlusPassword.fromEntry(entry);
        assertEquals("XYZ", parsed.fileExt.trim());
    }

    @Test
    public void testToStringShowsDecodedPassword() {
        CpmPlusPassword pw = new CpmPlusPassword((byte) 0x10, "HELLO   ", "COM", (byte) 0x80, (byte) 0x66, ENCODED_ABC);
        assertTrue(pw.toString(), pw.toString().endsWith("mode=80; passwordByte=66; password='ABC'"));
    }

    @Test
    public void testFromEntryClearsBit7OfName() {
        ByteBuffer entry = new CpmPlusPassword((byte) 0x10, "HELLO", "COM", (byte) 0, (byte) 0, new byte[8]).toEntry();
        entry.put(1, (byte) ('H' | 0x80));
        entry.put(9, (byte) ('C' | 0x80));

        assertEquals("HELLO.COM", CpmPlusPassword.fromEntry(entry).getFileName());
    }
}
