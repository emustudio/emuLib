/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io;

import net.jcip.annotations.Immutable;

import java.util.Map;

/**
 * Timing of a TZX tape made by {@link SpectrumTape}. Pulses are in T-states of a 3.5 MHz clock.
 */
@Immutable
public final class TzxTiming {
    private final boolean turbo;
    private final Map<Field, Integer> values;

    /**
     * Creates a timing.
     *
     * @param turbo  true if data have the pulses from {@code values}; otherwise only {@link Field#PAUSE} is used and the
     *               pulses are standard
     * @param values values of fields; missing fields have default values
     * @throws IllegalArgumentException if any value is not valid
     */
    public TzxTiming(boolean turbo, Map<Field, Integer> values) {
        values.forEach((field, value) -> {
            if (!field.isValid(value)) {
                throw new IllegalArgumentException("Invalid value of " + field + ": " + value);
            }
        });
        this.turbo = turbo;
        this.values = Map.copyOf(values);
    }

    /**
     * @return true if data have custom pulses
     */
    public boolean isTurbo() {
        return turbo;
    }

    /**
     * Returns the value of a field.
     *
     * @param field field
     * @return value or the default value
     */
    public int get(Field field) {
        return values.getOrDefault(field, field.defaultValue);
    }

    /**
     * Fields of a timing. The default values are standard, with the pilot of a data block.
     */
    public enum Field {
        /** Pause after each block in milliseconds. */
        PAUSE(1000, 0),
        /** Length of a pilot pulse. */
        PILOT_LENGTH(2168, 1),
        /** Number of pilot pulses. */
        PILOT_COUNT(3223, 0),
        /** Length of the first sync pulse. */
        SYNC1_LENGTH(667, 1),
        /** Length of the second sync pulse. */
        SYNC2_LENGTH(735, 1),
        /** Length of both pulses of bit 0. */
        ZERO_LENGTH(855, 1),
        /** Length of both pulses of bit 1. */
        ONE_LENGTH(1710, 1),
        /** Length of a pulse of the pure tone before data. */
        TONE_LENGTH(2168, 1),
        /** Number of pulses of the pure tone before data; 0 if there is no tone. */
        TONE_COUNT(0, 0);

        /**
         * The highest value of all fields.
         */
        public static final int MAXIMUM = 0xFFFF;

        private final int defaultValue;
        private final int minimum;

        Field(int defaultValue, int minimum) {
            this.defaultValue = defaultValue;
            this.minimum = minimum;
        }

        /**
         * @return the lowest value
         */
        public int getMinimum() {
            return minimum;
        }

        /**
         * Checks a value.
         *
         * @param value value
         * @return true if the field can have the value
         */
        public boolean isValid(int value) {
            return value >= minimum && value <= MAXIMUM;
        }
    }
}
