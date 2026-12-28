/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;

/**
 * A picture. A terminal does not show it, so important information must be in a text too.
 */
public interface Image extends Widget<Image> {

    /**
     * Changes the picture.
     *
     * @param image PNG or GIF image, usually from {@link Class#getResource(String)}. A GIF can be animated.
     * @return this
     */
    Image image(URL image);
}
