/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Colors and effects of a character on a {@link TextScreen}.
 * <p>
 * Colors have the form {@code 0xRRGGBB}. A terminal shows the closest colors and effects it has.
 */
@Immutable
public final class TextAttributes {
    /**
     * Light gray characters on black, without effects.
     */
    public static final TextAttributes DEFAULT = new TextAttributes(
        0xAAAAAA, 0x000000, Collections.unmodifiableSet(EnumSet.noneOf(Effect.class))
    );

    private final int foreground;
    private final int background;
    private final Set<Effect> effects;

    private TextAttributes(int foreground, int background, Set<Effect> effects) {
        this.foreground = foreground;
        this.background = background;
        this.effects = effects;
    }

    /**
     * Returns a copy with another color of characters.
     *
     * @param color color {@code 0xRRGGBB}; higher bits are ignored
     * @return changed copy
     */
    public TextAttributes withForeground(int color) {
        return new TextAttributes(color & 0xFFFFFF, background, effects);
    }

    /**
     * Returns a copy with another color behind characters.
     *
     * @param color color {@code 0xRRGGBB}; higher bits are ignored
     * @return changed copy
     */
    public TextAttributes withBackground(int color) {
        return new TextAttributes(foreground, color & 0xFFFFFF, effects);
    }

    /**
     * Returns a copy with other effects.
     *
     * @param effects all effects of the copy
     * @return changed copy
     */
    public TextAttributes withEffects(Effect... effects) {
        EnumSet<Effect> set = EnumSet.noneOf(Effect.class);
        set.addAll(Arrays.asList(effects));
        return new TextAttributes(foreground, background, Collections.unmodifiableSet(set));
    }

    /**
     * Returns the color of characters.
     *
     * @return color {@code 0xRRGGBB}
     */
    public int getForeground() {
        return foreground;
    }

    /**
     * Returns the color behind characters.
     *
     * @return color {@code 0xRRGGBB}
     */
    public int getBackground() {
        return background;
    }

    /**
     * Returns the effects.
     *
     * @return unmodifiable set of effects
     */
    public Set<Effect> getEffects() {
        return effects;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TextAttributes)) return false;
        TextAttributes that = (TextAttributes) o;
        return foreground == that.foreground && background == that.background && effects.equals(that.effects);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * foreground + background) + effects.hashCode();
    }

    @Override
    public String toString() {
        return String.format("#%06X on #%06X %s", foreground, background, effects);
    }

    /**
     * Effect of a character.
     */
    public enum Effect {
        /**
         * Thick characters.
         */
        BOLD,
        /**
         * Darker characters.
         */
        DIM,
        /**
         * Slanted characters.
         */
        ITALIC,
        /**
         * Line under characters.
         */
        UNDERLINE,
        /**
         * Line over characters.
         */
        STRIKETHROUGH,
        /**
         * Characters which appear and disappear.
         */
        BLINK,
        /**
         * Exchanged colors.
         */
        INVERSE
    }
}
