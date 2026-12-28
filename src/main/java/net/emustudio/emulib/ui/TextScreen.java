/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;

/**
 * A screen of characters in a grid, e.g. of a terminal. The user can copy text from it.
 * <p>
 * Columns and rows are numbered from 0, from the upper left corner. Characters out of the screen are ignored, so an
 * emulated program cannot break the plugin.
 */
public interface TextScreen extends Widget<TextScreen> {

    /**
     * Writes a character with the {@link TextAttributes#DEFAULT default attributes}.
     *
     * @param column    column
     * @param row       row
     * @param character character
     */
    default void put(int column, int row, char character) {
        put(column, row, character, TextAttributes.DEFAULT);
    }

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
    default void put(int column, int row, String text, TextAttributes attributes) {
        for (int i = 0; i < text.length(); i++) {
            put(column + i, row, text.charAt(i), attributes);
        }
    }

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
     * Draws the screen in a picture, e.g. of the case of the original device. The picture with the text is as large as the
     * place for the screen allows, and keeps its proportions. A terminal shows only the text.
     * <p>
     * The text is in the middle of the given area of the picture. If the area is higher than the text, the rows are spread
     * over it. The area should be large enough for the text, because the text is not made smaller.
     *
     * @param image  PNG image, usually from {@link Class#getResource(String)}
     * @param x      left edge of the area in the picture, in pixels
     * @param y      upper edge of the area in the picture, in pixels
     * @param width  width of the area, at least 1
     * @param height height of the area, at least 1
     * @return this
     * @throws IllegalArgumentException if a size is lower than 1
     */
    TextScreen background(URL image, int x, int y, int width, int height);

    /**
     * Sets a listener of keys, which are pressed when this screen is focused. A click on the screen focuses it.
     *
     * @param listener listener
     * @return this
     */
    TextScreen onKey(KeyListener listener);
}
