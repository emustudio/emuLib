/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.List;

/**
 * Content of a {@link Table}. The table asks only for the cells which are visible, so the model can show a whole memory
 * without copying it.
 * <p>
 * It is called on the UI thread and must be fast. Rows and columns are numbered from 0. When the content changes, call
 * {@link Table#update()}. Edits of the user come to {@link Table#onEdit(Table.EditAction)}.
 */
public interface TableModel {

    /**
     * Returns the number of rows.
     *
     * @return number of rows
     */
    int getRowCount();

    /**
     * Returns the columns. It is called often, so it should not create them again each time.
     *
     * @return columns, in order
     */
    List<Column> getColumns();

    /**
     * Returns the content of a cell.
     *
     * @param row    row
     * @param column column
     * @return cell
     */
    Cell getCell(int row, int column);
}
