/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ColumnTest {

    @Test
    public void changesKeepOtherProperties() {
        Column column = Column.of("Size").toggle().numeric().length(5);
        assertEquals("Size", column.getName());
        assertEquals(5, column.getLength());
        assertTrue(column.isNumeric());
        assertTrue(column.isToggle());
    }

    @Test
    public void changesDoNotAffectOriginal() {
        Column column = Column.of("Size");
        column.numeric();
        assertFalse(column.isNumeric());
    }

    @Test(expected = IllegalArgumentException.class)
    public void negativeLengthIsRefused() {
        Column.of("Size").length(-1);
    }
}
