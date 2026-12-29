/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;
import java.util.Set;

/**
 * Content of a {@link Table}. The table asks only for the cells which are visible, so the model can show a whole memory
 * without copying it.
 * <p>
 * It is called on the UI thread. Rows and columns are numbered from 0. When the content changes, call
 * {@link Table#update()}.
 */
public interface TableModel {

    /**
     * Returns the number of rows.
     *
     * @return number of rows
     */
    int getRowCount();

    /**
     * Returns the number of columns.
     *
     * @return number of columns
     */
    int getColumnCount();

    /**
     * Returns the title of a column.
     *
     * @param column column
     * @return title; can be empty
     */
    String getColumnName(int column);

    /**
     * Returns the text of a cell. It must be fast.
     *
     * @param row    row
     * @param column column
     * @return text; can be empty
     */
    String getText(int row, int column);

    /**
     * Returns the usual length of a text in a column, which determines its width.
     *
     * @param column column
     * @return number of characters; 0 if the column should share the space which is left
     */
    default int getColumnLength(int column) {
        return 0;
    }

    /**
     * Tells whether a column contains numbers. They are aligned to the right.
     *
     * @param column column
     * @return true if texts should be aligned to the right
     */
    default boolean isNumeric(int column) {
        return false;
    }

    /**
     * Returns an explanation of a cell. A graphical window shows it when the mouse stops over the cell, a terminal when the
     * cell is selected.
     *
     * @param row    row
     * @param column column
     * @return explanation; empty for none
     */
    default String getTooltip(int row, int column) {
        return "";
    }

    /**
     * Returns the style of a cell.
     *
     * @param row    row
     * @param column column
     * @return styles; empty for a plain look
     */
    default Set<Style> getStyle(int row, int column) {
        return Set.of();
    }

    /**
     * Returns colors which mark a cell, e.g. those of its annotations. The table mixes them into the background, so the
     * text stays readable. A terminal does not show them, so they should not be the only way to get the information.
     *
     * @param row    row
     * @param column column
     * @return colors {@code 0xRRGGBB}; empty for the usual background
     */
    default List<Integer> getMarks(int row, int column) {
        return List.of();
    }

    /**
     * Tells whether the user can edit a cell.
     *
     * @param row    row
     * @param column column
     * @return true if {@link #setText(int, int, String)} can be called for the cell
     */
    default boolean isEditable(int row, int column) {
        return false;
    }

    /**
     * Returns texts from which the user chooses the content of an editable cell. The user cannot type another text then.
     * The chosen text is passed to {@link #setText(int, int, String)}.
     *
     * @param row    row
     * @param column column
     * @return texts to choose from; empty if the user types the text
     */
    default List<String> getChoices(int row, int column) {
        return List.of();
    }

    /**
     * Tells whether a column contains check boxes instead of texts. The text of its cells is then {@code "true"} or
     * {@code "false"}. If a cell is editable, the user changes it by a click or Space, and the new value is passed to
     * {@link #setText(int, int, String)}. If the table selects {@link Table#wholeRows() whole rows}, Space changes the
     * first check box of the selected row.
     *
     * @param column column
     * @return true if the column contains check boxes
     */
    default boolean isToggle(int column) {
        return false;
    }

    /**
     * Called after the user edited a cell.
     *
     * @param row    row
     * @param column column
     * @param text   new text
     * @throws IllegalArgumentException if the text is not valid. The message is shown to the user and the cell keeps the
     *                                  old text. {@link NumberFormatException} is one of these exceptions.
     */
    default void setText(int row, int column, String text) {
        throw new IllegalArgumentException("The cell cannot be edited");
    }
}
