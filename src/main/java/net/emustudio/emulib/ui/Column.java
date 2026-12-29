/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

import java.util.Objects;

/**
 * Description of a column of a {@link Table}. Methods return a changed copy.
 */
@Immutable
public final class Column {
    private final String name;
    private final int length;
    private final boolean numeric;
    private final boolean toggle;

    private Column(String name, int length, boolean numeric, boolean toggle) {
        this.name = name;
        this.length = length;
        this.numeric = numeric;
        this.toggle = toggle;
    }

    /**
     * Creates a column of texts, which shares free space with other such columns.
     *
     * @param name title; can be empty
     * @return new column
     */
    public static Column of(String name) {
        return new Column(Objects.requireNonNull(name), 0, false, false);
    }

    /**
     * Sets the usual length of a text in the column, which determines its width.
     *
     * @param length number of characters; 0 if the column should share the space which is left
     * @return changed copy
     * @throws IllegalArgumentException if the length is negative
     */
    public Column length(int length) {
        if (length < 0) {
            throw new IllegalArgumentException("The length must not be negative, but it is " + length);
        }
        return new Column(name, length, numeric, toggle);
    }

    /**
     * Aligns texts to the right, because they are numbers.
     *
     * @return changed copy
     */
    public Column numeric() {
        return new Column(name, length, true, toggle);
    }

    /**
     * Shows check boxes instead of texts. The text of a cell is then {@code "true"} or {@code "false"}. The user changes
     * an {@link Cell#editable() editable} cell by a click or Space. If the table selects {@link Table#wholeRows() whole
     * rows}, Space changes the first check box of the selected row.
     *
     * @return changed copy
     */
    public Column toggle() {
        return new Column(name, length, numeric, true);
    }

    /**
     * Returns the title.
     *
     * @return title; can be empty
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the usual length of a text.
     *
     * @return number of characters; 0 if the column shares free space
     */
    public int getLength() {
        return length;
    }

    /**
     * Tells whether the column contains numbers.
     *
     * @return true if texts are aligned to the right
     */
    public boolean isNumeric() {
        return numeric;
    }

    /**
     * Tells whether the column contains check boxes.
     *
     * @return true for check boxes, false for texts
     */
    public boolean isToggle() {
        return toggle;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Column)) return false;
        Column that = (Column) o;
        return length == that.length && numeric == that.numeric && toggle == that.toggle && name.equals(that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, length, numeric, toggle);
    }

    @Override
    public String toString() {
        return name;
    }
}
