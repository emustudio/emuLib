/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.function.Consumer;

/**
 * A screen of characters in a grid, e.g. of a terminal. The user can copy text from it.
 * {@link Image#textScreen(Area, int, int)} puts a screen in a picture, e.g. of the original device.
 * <p>
 * Columns and rows are numbered from 0, from the upper left corner. Characters out of the screen are ignored, so an
 * emulated program cannot break the plugin.
 */
public interface TextScreen extends Widget<TextScreen> {

    /**
     * Writes a character.
     *
     * @param column     column
     * @param row        row
     * @param character  character
     * @param attributes colors and effects
     */
    void put(int column, int row, char character, TextAttributes attributes);

    /**
     * Writes a text. It does not continue on the next row.
     *
     * @param column     column of the first character
     * @param row        row
     * @param text       text
     * @param attributes colors and effects
     */
    void put(int column, int row, String text, TextAttributes attributes);

    /**
     * Fills the whole screen with spaces.
     *
     * @param attributes colors and effects of the spaces
     */
    void clear(TextAttributes attributes);

    /**
     * Moves rows up or down. Rows which leave the area are lost and new rows are filled with spaces.
     *
     * @param firstRow   first row of the area
     * @param lastRow    last row of the area, inclusive
     * @param rows       how many rows to move; positive moves the text up, negative down
     * @param attributes colors and effects of the new rows
     */
    void scroll(int firstRow, int lastRow, int rows, TextAttributes attributes);

    /**
     * Moves the cursor. It is in the upper left corner at first.
     *
     * @param column column
     * @param row    row
     */
    void cursor(int column, int row);

    /**
     * Shows or hides the cursor. It is visible at first.
     *
     * @param visible true if the cursor should be visible
     */
    void cursorVisible(boolean visible);

    /**
     * Changes the size and fills the screen with spaces.
     *
     * @param columns number of columns, at least 1
     * @param rows    number of rows, at least 1
     * @throws IllegalArgumentException if a size is lower than 1
     */
    void resize(int columns, int rows);

    /**
     * Sets a font, e.g. one which looks like the original device. It is ignored in a terminal.
     *
     * @param font TrueType font with characters of the same width, usually from {@link Class#getResource(String)}
     * @return this
     */
    TextScreen font(URL font);

    /**
     * Sets a listener of keys, which are pressed when this screen is focused. A click on the screen focuses it.
     *
     * @param listener listener
     * @return this
     */
    TextScreen onKey(KeyListener listener);

    /**
     * Sets a callback for the keyboard focus. When the screen loses the focus or closes, releases of the keys held at that
     * moment will not come, so a plugin which remembers held keys, e.g. of a keyboard matrix, should release them all.
     *
     * @param action called with true if the screen got the focus, false if it lost it or closed
     * @return this
     */
    TextScreen onFocus(Consumer<Boolean> action);
}
