/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

/**
 * Plain container without a title or border.
 */
public interface Panel extends Container<Panel> {

    /**
     * Paints the panel in given colors, e.g. of the case of the original device. Labels and lamps inside have the color of
     * the text, unless they have a {@link Style} with another color. Buttons and fields keep their look. A terminal ignores
     * the colors.
     *
     * @param background color of the background, 0xRRGGBB
     * @param text       color of texts, 0xRRGGBB
     * @return this
     */
    Panel colors(int background, int text);

    /**
     * Sets free space between the edges of the panel and its widgets. There is none at first. A terminal ignores it.
     *
     * @param pixels space in pixels, at least 0
     * @return this
     * @throws IllegalArgumentException if the space is negative
     */
    Panel margin(int pixels);

    /**
     * Sets free space between the widgets. At first it is up to emuStudio. A terminal ignores it.
     *
     * @param pixels space in pixels, at least 0
     * @return this
     * @throws IllegalArgumentException if the space is negative
     */
    Panel gap(int pixels);
}
