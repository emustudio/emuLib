/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;

/**
 * A picture. It can show a real device, e.g. a keyboard, a monitor or a front panel: widgets placed at an {@link Area} of
 * the picture make its parts work. The parts are scaled with the picture.
 * <p>
 * Parts are drawn by the picture itself, so they need no pictures of their own:
 * <ul>
 *     <li>a button, or a toggle which is on, is drawn from the picture for {@link State#PRESSED}. Under the mouse it is
 *     drawn from the picture for {@link State#HOVERED}. Without such a picture it does not change;</li>
 *     <li>a toggle in a circle turns when it is off, if there is no picture for {@link State#PRESSED}. The picture shows
 *     it on;</li>
 *     <li>a slider in a circle turns like a knob; the user drags it up or down, or uses the mouse wheel. The picture shows
 *     it in the middle of its range;</li>
 *     <li>a lamp is darkened when it is off. The picture shows it on.</li>
 * </ul>
 * Buttons, toggles and sliders do not take the focus. Their texts are for users who cannot see the picture; a toggle in a
 * circle and a slider show them also as a tooltip, unless they have {@link Widget#tooltip(String) another one}. Methods
 * which change a text or an icon of a part are not visible in the picture.
 * <p>
 * A terminal shows only text screens of the picture, so important information must be in a text too.
 */
public interface Image extends Widget<Image> {

    /**
     * Changes the picture.
     *
     * @param image PNG or GIF image, usually from {@link Class#getResource(String)}. A GIF can be animated.
     * @return this
     */
    Image image(URL image);

    /**
     * Removes the picture. Only the screens inside stay visible; each of them has the size and look it has without
     * a picture. {@link #image(URL)} shows the picture again.
     *
     * @return this
     */
    Image noImage();

    /**
     * Shows the picture in another size than it has. A picture with a higher resolution is then sharp on every display. If
     * the place is narrower, the picture is smaller and keeps its proportions.
     *
     * @param width  width, at least 1
     * @param height height, at least 1
     * @return this
     * @throws IllegalArgumentException if a size is lower than 1
     */
    Image size(int width, int height);

    /**
     * Sets how buttons and toggles look in a state. A part in that state is drawn from the same place of the given
     * picture.
     *
     * @param state state of a part
     * @param image PNG image with all parts in that state, as large as the main one
     * @return this
     */
    Image state(State state, URL image);

    /**
     * Makes a part of the picture a button.
     *
     * @param area   place in the picture
     * @param text   text of the button; must not be empty
     * @param action called when the user presses the button; see also {@link Button#onPress}
     * @return new button
     * @throws IllegalArgumentException if the text is empty
     */
    Button button(Area area, String text, Runnable action);

    /**
     * Makes a part of the picture a switch, which is off at first.
     *
     * @param area place in the picture
     * @param text text of the switch; must not be empty
     * @return new toggle
     * @throws IllegalArgumentException if the text is empty
     */
    Toggle toggle(Area area, String text);

    /**
     * Makes a part of the picture a slider. The lowest value is selected at first.
     *
     * @param area place in the picture
     * @param text text of the slider; must not be empty
     * @param min  the lowest value
     * @param max  the highest value
     * @return new slider
     * @throws IllegalArgumentException if the text is empty, or the lowest value is greater than the highest
     */
    Slider slider(Area area, String text, int min, int max);

    /**
     * Makes a part of the picture a lamp, which is off at first.
     *
     * @param area place in the picture
     * @param text text of the lamp; must not be empty
     * @return new lamp
     * @throws IllegalArgumentException if the text is empty
     */
    Lamp lamp(Area area, String text);

    /**
     * Puts a screen of characters in the picture. The text is in the middle of the area. If the area is higher than the
     * text, the rows are spread over it. The area should be large enough, because the text is not made smaller.
     *
     * @param area    place in the picture
     * @param columns number of columns, at least 1
     * @param rows    number of rows, at least 1
     * @return new screen
     * @throws IllegalArgumentException if a size is lower than 1
     */
    TextScreen textScreen(Area area, int columns, int rows);

    /**
     * Puts a screen of pixels in the picture. The pixels fill the area, so the area gives the ratio of sides of the
     * screen.
     *
     * @param area   place in the picture
     * @param width  width in pixels, at least 1
     * @param height height in pixels, at least 1
     * @return new screen
     * @throws IllegalArgumentException      if a size is lower than 1
     * @throws UnsupportedOperationException if emuStudio runs without a graphical interface
     */
    PixelScreen pixelScreen(Area area, int width, int height);

    /**
     * State of a button or a toggle in the picture.
     */
    enum State {
        /**
         * The mouse is over it.
         */
        HOVERED,
        /**
         * It is pressed, or it is on.
         */
        PRESSED
    }
}
