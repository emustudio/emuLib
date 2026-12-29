/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Content of a cell of a {@link Table}. Methods return a changed copy.
 */
@Immutable
public final class Cell {
    private final String text;
    private final String tooltip;
    private final Set<Style> style;
    private final List<Integer> marks;
    private final boolean editable;
    private final List<String> choices;

    private Cell(String text, String tooltip, Set<Style> style, List<Integer> marks, boolean editable,
                 List<String> choices) {
        this.text = text;
        this.tooltip = tooltip;
        this.style = style;
        this.marks = marks;
        this.editable = editable;
        this.choices = choices;
    }

    /**
     * Creates a cell with a plain text, which the user cannot edit.
     *
     * @param text text; can be empty
     * @return new cell
     */
    public static Cell of(String text) {
        return new Cell(Objects.requireNonNull(text), "", Set.of(), List.of(), false, List.of());
    }

    /**
     * Sets an explanation. A graphical window shows it when the mouse stops over the cell, a terminal when the cell is
     * selected.
     *
     * @param tooltip explanation; empty for none
     * @return changed copy
     */
    public Cell tooltip(String tooltip) {
        return new Cell(text, Objects.requireNonNull(tooltip), style, marks, editable, choices);
    }

    /**
     * Sets the look of the text. It replaces the previous styles.
     *
     * @param styles all styles; none for a plain look
     * @return changed copy
     */
    public Cell style(Style... styles) {
        Set<Style> newStyle = (styles.length == 0)
            ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(Arrays.asList(styles)));
        return new Cell(text, tooltip, newStyle, marks, editable, choices);
    }

    /**
     * Sets colors which mark the cell, e.g. those of its annotations. The table mixes them into the background, so the
     * text stays readable. A terminal does not show them, so they should not be the only way to get the information.
     *
     * @param colors colors {@code 0xRRGGBB}; empty for the usual background
     * @return changed copy
     */
    public Cell marks(List<Integer> colors) {
        return new Cell(text, tooltip, style, List.copyOf(colors), editable, choices);
    }

    /**
     * Lets the user edit the cell. The new text is given to {@link Table#onEdit(Table.EditAction)}.
     *
     * @return changed copy
     */
    public Cell editable() {
        return new Cell(text, tooltip, style, marks, true, choices);
    }

    /**
     * Sets texts from which the user chooses the content of an {@link #editable() editable} cell. The user cannot type
     * another text then.
     *
     * @param choices texts to choose from; empty if the user types the text
     * @return changed copy
     */
    public Cell choices(List<String> choices) {
        return new Cell(text, tooltip, style, marks, editable, List.copyOf(choices));
    }

    /**
     * Returns the text.
     *
     * @return text; can be empty
     */
    public String getText() {
        return text;
    }

    /**
     * Returns the explanation.
     *
     * @return explanation; empty for none
     */
    public String getTooltip() {
        return tooltip;
    }

    /**
     * Returns the look of the text.
     *
     * @return unmodifiable set of styles; empty for a plain look
     */
    public Set<Style> getStyle() {
        return style;
    }

    /**
     * Returns colors which mark the cell.
     *
     * @return unmodifiable list of colors {@code 0xRRGGBB}; empty for the usual background
     */
    public List<Integer> getMarks() {
        return marks;
    }

    /**
     * Tells whether the user can edit the cell.
     *
     * @return true if the user can edit it
     */
    public boolean isEditable() {
        return editable;
    }

    /**
     * Returns texts from which the user chooses.
     *
     * @return unmodifiable list of texts; empty if the user types the text
     */
    public List<String> getChoices() {
        return choices;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Cell)) return false;
        Cell that = (Cell) o;
        return editable == that.editable && text.equals(that.text) && tooltip.equals(that.tooltip)
            && style.equals(that.style) && marks.equals(that.marks) && choices.equals(that.choices);
    }

    @Override
    public int hashCode() {
        return Objects.hash(text, tooltip, style, marks, editable, choices);
    }

    @Override
    public String toString() {
        return text;
    }
}
