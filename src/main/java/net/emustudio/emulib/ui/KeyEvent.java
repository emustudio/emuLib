/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

import java.util.Objects;

/**
 * A key was pressed or released.
 * <p>
 * If the user holds a key, it is reported as pressed repeatedly and then released once. A terminal does not know when a
 * key is released, so the release is generated shortly after the last press. It cannot report Shift, Ctrl and Alt
 * alone.
 */
@Immutable
public final class KeyEvent {
    /**
     * Value of {@link #getCharacter()} for keys which do not write anything.
     */
    public static final char NO_CHARACTER = 0;

    private final Key key;
    private final char character;
    private final boolean pressed;
    private final boolean right;

    /**
     * Creates an event.
     *
     * @param key       key
     * @param character character written by the key, or {@link #NO_CHARACTER}
     * @param pressed   true if the key was pressed, false if it was released
     */
    public KeyEvent(Key key, char character, boolean pressed) {
        this(key, character, pressed, false);
    }

    /**
     * Creates an event.
     *
     * @param key       key
     * @param character character written by the key, or {@link #NO_CHARACTER}
     * @param pressed   true if the key was pressed, false if it was released
     * @param right     true if it is the right one of two keys, see {@link #isRight()}
     */
    public KeyEvent(Key key, char character, boolean pressed, boolean right) {
        this.key = Objects.requireNonNull(key);
        this.character = character;
        this.pressed = pressed;
        this.right = right;
    }

    /**
     * Returns the key. Use it if the place on the keyboard matters, e.g. for a joystick or a keyboard matrix.
     *
     * @return key, including Ctrl, Alt and Shift held at the same time
     */
    public Key getKey() {
        return key;
    }

    /**
     * Returns the character written by the key. It depends on the keyboard layout. Use it if the text matters, e.g. in a
     * terminal.
     * <p>
     * Ctrl does not change it: {@code Ctrl+C} has the character {@code c}.
     *
     * @return character, or {@link #NO_CHARACTER}. Enter, Tab, Backspace and Escape have no character.
     */
    public char getCharacter() {
        return character;
    }

    /**
     * Tells whether the key was pressed.
     *
     * @return true if it was pressed, false if it was released
     */
    public boolean isPressed() {
        return pressed;
    }

    /**
     * Tells whether it is the right Shift, Ctrl, Alt or Meta. They have the same {@link Key.Code} as the left ones.
     *
     * @return true for the right key; false for the left one, for all other keys, and if the system does not tell it
     */
    public boolean isRight() {
        return right;
    }

    @Override
    public String toString() {
        return (right ? "Right " : "") + key + (pressed ? " pressed" : " released");
    }
}
