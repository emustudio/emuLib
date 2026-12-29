/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CellTest {

    @Test
    public void changesKeepOtherProperties() {
        Cell cell = Cell.of("NOP").tooltip("No operation").style(Style.ERROR).marks(List.of(0xFF0000)).editable()
            .choices(List.of("NOP", "HLT"));
        assertEquals("NOP", cell.getText());
        assertEquals("No operation", cell.getTooltip());
        assertEquals(Set.of(Style.ERROR), cell.getStyle());
        assertEquals(List.of(0xFF0000), cell.getMarks());
        assertTrue(cell.isEditable());
        assertEquals(List.of("NOP", "HLT"), cell.getChoices());
    }

    @Test
    public void changesDoNotAffectOriginal() {
        Cell cell = Cell.of("NOP");
        cell.editable();
        cell.style(Style.ERROR);
        assertFalse(cell.isEditable());
        assertTrue(cell.getStyle().isEmpty());
    }

    @Test
    public void styleReplacesPreviousOne() {
        assertTrue(Cell.of("NOP").style(Style.ERROR).style().getStyle().isEmpty());
    }

    @Test
    public void laterChangesOfListsAreIgnored() {
        List<Integer> marks = new ArrayList<>(List.of(1));
        Cell cell = Cell.of("NOP").marks(marks);
        marks.add(2);
        assertEquals(List.of(1), cell.getMarks());
    }
}
