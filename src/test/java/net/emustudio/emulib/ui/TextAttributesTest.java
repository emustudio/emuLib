/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import org.junit.Test;

import java.util.EnumSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class TextAttributesTest {

    @Test
    public void testCopiesKeepOtherAttributes() {
        TextAttributes attributes = TextAttributes.DEFAULT
            .withForeground(0xFF00FF00)
            .withBackground(0x000080)
            .withEffects(TextAttributes.Effect.BOLD, TextAttributes.Effect.INVERSE);

        assertEquals(0x00FF00, attributes.getForeground());
        assertEquals(0x000080, attributes.getBackground());
        assertEquals(EnumSet.of(TextAttributes.Effect.BOLD, TextAttributes.Effect.INVERSE), attributes.getEffects());
        assertTrue(TextAttributes.DEFAULT.getEffects().isEmpty());
        assertTrue(attributes.withEffects().getEffects().isEmpty());
    }

    @Test
    public void testEquality() {
        TextAttributes green = TextAttributes.DEFAULT.withForeground(0x00FF00);
        assertEquals(green, TextAttributes.DEFAULT.withForeground(0x00FF00));
        assertEquals(green.hashCode(), TextAttributes.DEFAULT.withForeground(0x00FF00).hashCode());
        assertNotEquals(green, TextAttributes.DEFAULT);
        assertNotEquals(green, green.withEffects(TextAttributes.Effect.DIM));
    }

    @Test
    public void testEffectsCannotBeChanged() {
        assertThrows(
            UnsupportedOperationException.class,
            () -> TextAttributes.DEFAULT.getEffects().add(TextAttributes.Effect.BOLD)
        );
    }
}
