/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.net.URL;
import java.util.List;

/**
 * A widget which holds other widgets. Each method adds one new widget at the end and returns it.
 * <p>
 * A label given to a control is shown next to it; an empty label shows only the control.
 *
 * @param <C> type of the container
 */
public interface Container<C extends Container<C>> extends Widget<C> {

    /**
     * Adds a panel with widgets next to each other.
     *
     * @return new panel
     */
    Panel row();

    /**
     * Adds a panel with widgets next to each other, which has a label. The label is aligned with labels of other widgets,
     * so the row looks like one control; for example a text field with a button.
     *
     * @param label label; can be empty
     * @return new panel
     */
    Panel row(String label);

    /**
     * Adds a panel with widgets below each other.
     *
     * @return new panel
     */
    Panel column();

    /**
     * Adds a panel which fills rows of the given number of widgets, from left to right. Columns are aligned.
     *
     * @param columns number of widgets in a row, at least 1
     * @return new panel
     * @throws IllegalArgumentException if the number is lower than 1
     */
    Panel grid(int columns);

    /**
     * Adds a panel which fills rows of the given number of widgets, from left to right. Unlike in a {@link #grid(int) grid},
     * all places are equally large and each widget fills its place, e.g. like keys of a keypad. A terminal shows it as a
     * grid.
     *
     * @param columns number of widgets in a row, at least 1
     * @return new panel
     * @throws IllegalArgumentException if the number is lower than 1
     */
    Panel tiles(int columns);

    /**
     * Adds a panel with widgets below each other, which scrolls if they do not fit. It should {@link Widget#grow() grow}.
     *
     * @return new panel
     */
    Panel scroll();

    /**
     * Adds a panel for widgets which share one place, e.g. pages of settings. Show one of them and hide the others by
     * {@link Widget#visible(boolean)}. The panel has room for the largest one, so the window keeps its size.
     *
     * @return new panel
     */
    Panel stack();

    /**
     * Adds a section with a title.
     *
     * @param title title
     * @return new section
     */
    Section section(String title);

    /**
     * Adds a set of tabs.
     *
     * @return new tabs, empty at first
     */
    Tabs tabs();

    /**
     * Adds two panels next to each other, with a divider which the user can move.
     *
     * @return new split
     */
    Split splitRow();

    /**
     * Adds two panels below each other, with a divider which the user can move.
     *
     * @return new split
     */
    Split splitColumn();

    /**
     * Adds a toolbar.
     *
     * @return new toolbar, empty at first
     */
    Toolbar toolbar();

    /**
     * Adds a text.
     *
     * @param text text; it can have more lines
     * @return new label
     */
    Label label(String text);

    /**
     * Adds a picture.
     *
     * @param image PNG or GIF image, usually from {@link Class#getResource(String)}. A GIF can be animated.
     * @return new picture
     */
    Image image(URL image);

    /**
     * Adds a lamp, which is off at first.
     *
     * @param label label
     * @return new lamp
     */
    Lamp lamp(String label);

    /**
     * Adds a button.
     *
     * @param text   text on the button; must not be empty
     * @param action called when the user presses the button
     * @return new button
     * @throws IllegalArgumentException if the text is empty
     */
    Button button(String text, Runnable action);

    /**
     * Adds a two-state switch, which is off at first.
     *
     * @param text text of the switch
     * @return new toggle
     */
    Toggle toggle(String text);

    /**
     * Adds a two-state button, which is off at first. It stays pressed when it is on. A terminal shows it as a
     * {@link #toggle(String) toggle}.
     *
     * @param text text on the button; must not be empty
     * @return new toggle
     * @throws IllegalArgumentException if the text is empty
     */
    Toggle toggleButton(String text);

    /**
     * Adds a choice of one item. The first item is selected at first.
     *
     * @param label label
     * @param items items; can be empty
     * @param <T>   type of items
     * @return new choice
     */
    <T> Choice<T> choice(String label, List<T> items);

    /**
     * Adds a field for one line of text. The user can edit it.
     *
     * @param label label
     * @return new text field, empty at first
     */
    TextField textField(String label);

    /**
     * Adds a field for one line of text, which also offers some texts.
     *
     * @param label label
     * @param items offered texts; can be empty
     * @return new field, empty at first
     */
    ComboField comboField(String label, List<String> items);

    /**
     * Adds a field for a whole number. Its first value is the lowest one.
     *
     * @param label label
     * @param min   lowest allowed number
     * @param max   highest allowed number
     * @return new number field
     * @throws IllegalArgumentException if {@code min} is greater than {@code max}
     */
    NumberField numberField(String label, long min, long max);

    /**
     * Adds a slider. Its first value is the lowest one.
     *
     * @param label label
     * @param min   lowest value
     * @param max   highest value
     * @return new slider
     * @throws IllegalArgumentException if {@code min} is greater than {@code max}
     */
    Slider slider(String label, int min, int max);

    /**
     * Adds a progress bar, which is empty at first.
     *
     * @param label label
     * @return new progress bar
     */
    Progress progress(String label);

    /**
     * Adds an area for more lines of text, which scrolls. The user cannot edit it, unless it is allowed by
     * {@link TextArea#editable(boolean)}.
     *
     * @return new text area, empty at first
     */
    TextArea textArea();

    /**
     * Adds a table, which scrolls.
     *
     * @param model content of the table
     * @return new table
     */
    Table table(TableModel model);

    /**
     * Adds a list, which scrolls.
     *
     * @param items items; can be empty
     * @param <T>   type of items
     * @return new list
     */
    <T> ListBox<T> listBox(List<T> items);

    /**
     * Adds a screen of characters, e.g. for a terminal.
     *
     * @param columns number of columns, at least 1
     * @param rows    number of rows, at least 1
     * @return new screen, filled with spaces
     * @throws IllegalArgumentException if a size is lower than 1
     */
    TextScreen textScreen(int columns, int rows);

    /**
     * Adds a screen of pixels. A terminal cannot show it, so check
     * {@link net.emustudio.emulib.application.RunMode#isGui()} first.
     *
     * @param width  width in pixels, at least 1
     * @param height height in pixels, at least 1
     * @return new screen, black at first
     * @throws UnsupportedOperationException if emuStudio runs without a graphical interface
     * @throws IllegalArgumentException      if a size is lower than 1
     */
    PixelScreen pixelScreen(int width, int height);

    /**
     * Removes all widgets from the container. Removed widgets cannot be used any more; changes of them are ignored.
     */
    void clear();
}
