/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * A table, which scrolls. The user can select cells and copy them. The content is in a {@link TableModel}.
 */
public interface Table extends Widget<Table> {

    /**
     * Tells that the content of the model changed, including the number of rows and columns. The model is read later, at
     * the next drawing.
     */
    void update();

    /**
     * Lets the user select whole rows instead of cells. The column of the selection is then the last used one.
     *
     * @return this
     */
    Table wholeRows();

    /**
     * Selects a cell and scrolls to it.
     *
     * @param row    row
     * @param column column
     * @return this
     * @throws IndexOutOfBoundsException if the cell does not exist
     */
    Table select(int row, int column);

    /**
     * Cancels the selection, so that nothing is selected.
     *
     * @return this
     */
    Table clearSelection();

    /**
     * Returns the row of the selected cell.
     *
     * @return row; -1 if nothing is selected
     */
    int getSelectedRow();

    /**
     * Returns the column of the selected cell.
     *
     * @return column; -1 if nothing is selected
     */
    int getSelectedColumn();

    /**
     * Sets a callback for a selection made by the user.
     *
     * @param action called with the selected cell
     * @return this
     */
    Table onSelect(CellAction action);

    /**
     * Sets a callback for a double click or Enter on a cell which cannot be edited.
     *
     * @param action called with the cell
     * @return this
     */
    Table onOpen(CellAction action);

    /**
     * Sets a callback for an edit of a cell made by the user. The user can edit only cells which are
     * {@link Cell#editable() editable}. The callback should change the content of the model; the table then reads it again.
     *
     * @param action called with the cell and its new text
     * @return this
     */
    Table onEdit(EditAction action);

    /**
     * Something done with a cell.
     */
    @FunctionalInterface
    interface CellAction {

        /**
         * Called on the UI thread.
         *
         * @param row    row of the cell
         * @param column column of the cell
         */
        void accept(int row, int column);
    }

    /**
     * An edit of a cell.
     */
    @FunctionalInterface
    interface EditAction {

        /**
         * Called on the UI thread.
         *
         * @param row    row of the cell
         * @param column column of the cell
         * @param text   new text; {@code "true"} or {@code "false"} for a check box
         * @throws IllegalArgumentException if the text is not valid. The message is shown to the user and the cell keeps the
         *                                  old text. {@link NumberFormatException} is one of these exceptions.
         */
        void accept(int row, int column, String text);
    }
}
