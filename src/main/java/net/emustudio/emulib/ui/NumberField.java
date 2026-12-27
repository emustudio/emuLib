/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import java.util.function.LongConsumer;
import java.util.function.LongFunction;

/**
 * A field with a whole number. The user can write it in every format of {@link net.emustudio.emulib.number.Numbers}, e.g.
 * {@code 0x1F}. If the text is not a number in the allowed range, the field shows the error and keeps the last value.
 */
public interface NumberField extends Widget<NumberField> {

    /**
     * Changes the value.
     *
     * @param value new value
     * @return this
     * @throws IllegalArgumentException if the value is out of the range
     */
    NumberField value(long value);

    /**
     * Returns the last valid value.
     *
     * @return value
     */
    long getValue();

    /**
     * Changes the allowed range. A value out of the range is changed to the closest allowed one.
     *
     * @param min lowest allowed number
     * @param max highest allowed number
     * @return this
     * @throws IllegalArgumentException if {@code min} is greater than {@code max}
     */
    NumberField range(long min, long max);

    /**
     * Sets how the value is shown. It is decimal at first.
     *
     * @param format returns the text of a value, e.g. {@code v -> Numbers.formatHex(v, 16)}
     * @return this
     */
    NumberField format(LongFunction<String> format);

    /**
     * Sets a callback for a change made by the user.
     *
     * @param action called with a new valid value, when the user confirms it by Enter, by leaving the field or by arrows
     * @return this
     */
    NumberField onChange(LongConsumer action);
}
