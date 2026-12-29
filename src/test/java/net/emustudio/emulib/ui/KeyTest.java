/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class KeyTest {

    @Test
    public void testKeyOfCharacterIgnoresCase() {
        assertEquals(Key.of(Key.Code.D), Key.of('d'));
        assertEquals(Key.of('D'), Key.of('d'));
        assertEquals(Key.of(Key.Code.DIGIT_7), Key.of('7'));
        assertEquals(Key.of(Key.Code.SPACE), Key.of(' '));
        assertEquals(Key.of(Key.Code.BACK_SLASH), Key.of('\\'));
    }

    @Test
    public void testAllDocumentedPunctuationHasKey() {
        for (char character : "`-=[]\\;',./".toCharArray()) {
            assertEquals(String.valueOf(character), Key.of(character).toString());
        }
    }

    @Test
    public void testCharacterWithoutKey() {
        for (char character : new char[]{'č', '!', '\n', 0, 'ı'}) {
            assertThrows(IllegalArgumentException.class, () -> Key.of(character));
        }
    }

    @Test
    public void testModifiers() {
        Key key = Key.ctrl('D').withShift();
        assertEquals(Key.Code.D, key.getCode());
        assertTrue(key.isCtrl());
        assertTrue(key.isShift());
        assertFalse(key.isAlt());
        assertNotEquals(Key.of('D'), key);
        assertEquals(Key.of('D').withShift().withCtrl(), key);
        assertEquals(Key.of('D').withShift().withCtrl().hashCode(), key.hashCode());
        assertEquals(Key.of(Key.Code.F4).withAlt(), Key.of(Key.Code.F4).withAlt().withAlt());
        assertTrue(Key.alt('x').isAlt());
    }

    @Test
    public void testText() {
        assertEquals("Ctrl+D", Key.ctrl('d').toString());
        assertEquals("Ctrl+Alt+Shift+Page Up", Key.of(Key.Code.PAGE_UP).withShift().withAlt().withCtrl().toString());
    }

    @Test
    public void testTextsAreUnique() {
        assertEquals(
            Key.Code.values().length,
            new HashSet<>(Arrays.stream(Key.Code.values()).map(Key.Code::toString).collect(Collectors.toList())).size()
        );
    }

    @Test
    public void testEvent() {
        KeyEvent event = new KeyEvent(Key.of('a').withShift(), 'A', true);
        assertEquals(Key.of('A').withShift(), event.getKey());
        assertEquals('A', event.getCharacter());
        assertTrue(event.isPressed());
        assertFalse(event.isRight());
        assertEquals("Shift+A pressed", event.toString());
        assertEquals("Right Shift released",
                new KeyEvent(Key.of(Key.Code.SHIFT), KeyEvent.NO_CHARACTER, false, true).toString());
    }
}
