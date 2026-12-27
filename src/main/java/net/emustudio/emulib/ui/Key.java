/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.jcip.annotations.Immutable;

import java.util.Objects;

/**
 * A key of the keyboard together with Ctrl, Alt and Shift held at the same time, e.g. {@code Key.ctrl('D')}.
 * <p>
 * It means a place on the keyboard, not a character: {@code 'd'} and {@code 'D'} are the same key.
 */
@Immutable
public final class Key {
    private final Code code;
    private final boolean ctrl;
    private final boolean alt;
    private final boolean shift;

    private Key(Code code, boolean ctrl, boolean alt, boolean shift) {
        this.code = Objects.requireNonNull(code);
        this.ctrl = ctrl;
        this.alt = alt;
        this.shift = shift;
    }

    /**
     * Returns a key without Ctrl, Alt and Shift.
     *
     * @param code code of the key
     * @return key
     */
    public static Key of(Code code) {
        return new Key(code, false, false, false);
    }

    /**
     * Returns a key without Ctrl, Alt and Shift.
     *
     * @param character letter without diacritics, digit, space or one of <code>` - = [ ] \ ; ' , . /</code>; the case is ignored
     * @return key
     * @throws IllegalArgumentException if there is no key for the character
     */
    public static Key of(char character) {
        return of(Code.of(character));
    }

    /**
     * Returns a key held with Ctrl.
     *
     * @param character see {@link #of(char)}
     * @return key
     * @throws IllegalArgumentException if there is no key for the character
     */
    public static Key ctrl(char character) {
        return of(character).withCtrl();
    }

    /**
     * Returns a key held with Alt.
     *
     * @param character see {@link #of(char)}
     * @return key
     * @throws IllegalArgumentException if there is no key for the character
     */
    public static Key alt(char character) {
        return of(character).withAlt();
    }

    /**
     * Adds Ctrl.
     *
     * @return the same key held with Ctrl
     */
    public Key withCtrl() {
        return new Key(code, true, alt, shift);
    }

    /**
     * Adds Alt.
     *
     * @return the same key held with Alt
     */
    public Key withAlt() {
        return new Key(code, ctrl, true, shift);
    }

    /**
     * Adds Shift.
     *
     * @return the same key held with Shift
     */
    public Key withShift() {
        return new Key(code, ctrl, alt, true);
    }

    /**
     * Returns the code of the key.
     *
     * @return code
     */
    public Code getCode() {
        return code;
    }

    /**
     * Tells whether Ctrl is held.
     *
     * @return true if it is held
     */
    public boolean isCtrl() {
        return ctrl;
    }

    /**
     * Tells whether Alt is held.
     *
     * @return true if it is held
     */
    public boolean isAlt() {
        return alt;
    }

    /**
     * Tells whether Shift is held.
     *
     * @return true if it is held
     */
    public boolean isShift() {
        return shift;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Key)) return false;
        Key that = (Key) o;
        return code == that.code && ctrl == that.ctrl && alt == that.alt && shift == that.shift;
    }

    @Override
    public int hashCode() {
        return Objects.hash(code, ctrl, alt, shift);
    }

    /**
     * Returns the text for the user.
     *
     * @return for example {@code Ctrl+Shift+D}
     */
    @Override
    public String toString() {
        return (ctrl ? "Ctrl+" : "") + (alt ? "Alt+" : "") + (shift ? "Shift+" : "") + code;
    }

    /**
     * Place on the keyboard. Punctuation is named by the US layout.
     */
    public enum Code {
        A("A"), B("B"), C("C"), D("D"), E("E"), F("F"), G("G"), H("H"), I("I"), J("J"), K("K"), L("L"), M("M"),
        N("N"), O("O"), P("P"), Q("Q"), R("R"), S("S"), T("T"), U("U"), V("V"), W("W"), X("X"), Y("Y"), Z("Z"),

        DIGIT_0("0"), DIGIT_1("1"), DIGIT_2("2"), DIGIT_3("3"), DIGIT_4("4"),
        DIGIT_5("5"), DIGIT_6("6"), DIGIT_7("7"), DIGIT_8("8"), DIGIT_9("9"),

        BACK_QUOTE("`"), MINUS("-"), EQUALS("="), OPEN_BRACKET("["), CLOSE_BRACKET("]"), BACK_SLASH("\\"),
        SEMICOLON(";"), QUOTE("'"), COMMA(","), PERIOD("."), SLASH("/"),

        SPACE("Space"), ENTER("Enter"), TAB("Tab"), BACKSPACE("Backspace"), ESCAPE("Esc"),

        F1("F1"), F2("F2"), F3("F3"), F4("F4"), F5("F5"), F6("F6"),
        F7("F7"), F8("F8"), F9("F9"), F10("F10"), F11("F11"), F12("F12"),

        UP("Up"), DOWN("Down"), LEFT("Left"), RIGHT("Right"),
        INSERT("Insert"), DELETE("Delete"), HOME("Home"), END("End"), PAGE_UP("Page Up"), PAGE_DOWN("Page Down"),

        SHIFT("Shift"), CTRL("Ctrl"), ALT("Alt"), ALT_GRAPH("AltGr"), META("Meta"),
        CAPS_LOCK("Caps Lock"), NUM_LOCK("Num Lock"), SCROLL_LOCK("Scroll Lock"),
        PRINT_SCREEN("Print Screen"), PAUSE("Pause"),

        NUMPAD_0("Numpad 0"), NUMPAD_1("Numpad 1"), NUMPAD_2("Numpad 2"), NUMPAD_3("Numpad 3"),
        NUMPAD_4("Numpad 4"), NUMPAD_5("Numpad 5"), NUMPAD_6("Numpad 6"), NUMPAD_7("Numpad 7"),
        NUMPAD_8("Numpad 8"), NUMPAD_9("Numpad 9"), NUMPAD_ADD("Numpad +"), NUMPAD_SUBTRACT("Numpad -"),
        NUMPAD_MULTIPLY("Numpad *"), NUMPAD_DIVIDE("Numpad /"), NUMPAD_DECIMAL("Numpad ."), NUMPAD_ENTER("Numpad Enter"),

        /**
         * A key which is not listed here. {@link KeyEvent#getCharacter()} tells what it writes.
         */
        OTHER("Other");

        private final String text;

        Code(String text) {
            this.text = text;
        }

        private static Code of(char character) {
            if (character == ' ') {
                return SPACE;
            }
            char upper = character >= 'a' && character <= 'z' ? (char) (character - 'a' + 'A') : character;
            for (Code code : values()) {
                if (code.text.length() == 1 && code.text.charAt(0) == upper) {
                    return code;
                }
            }
            throw new IllegalArgumentException("There is no key for character '" + character + "'");
        }

        /**
         * Returns the text for the user.
         *
         * @return text, e.g. {@code Page Up}
         */
        @Override
        public String toString() {
            return text;
        }
    }
}
