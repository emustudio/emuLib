/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui;

import net.emustudio.emulib.io.FileType;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Messages and simple questions for the user, shown as dialogs or in the terminal.
 * <p>
 * Any thread can call the methods. They wait for the answer, so the caller must not hold a lock which the UI thread might
 * need. If the UI thread calls them, windows still react to the user while it waits.
 *
 * <h2>Automation</h2>
 * In automation there is no user, see {@link net.emustudio.emulib.application.RunMode#isAutomation()}. Messages are only
 * logged. Questions are answered at once by {@link Answer#CANCEL} or by an empty value, and a warning is logged. No
 * method waits or throws an exception because of automation.
 */
public interface Dialogs {

    /**
     * Shows an information.
     *
     * @param message message
     * @param title   title
     */
    void showInfo(String message, String title);

    /**
     * Shows an information, with a common title.
     *
     * @param message message
     */
    default void showInfo(String message) {
        showInfo(message, "Information");
    }

    /**
     * Shows an error.
     *
     * @param message message, which tells what happened and what the user can do
     * @param title   title
     */
    void showError(String message, String title);

    /**
     * Shows an error, with a common title.
     *
     * @param message message, which tells what happened and what the user can do
     */
    default void showError(String message) {
        showError(message, "Error");
    }

    /**
     * Asks a question with the answers Yes, No and Cancel.
     *
     * @param message question
     * @param title   title
     * @return answer; {@link Answer#CANCEL} if the user closed the dialog
     */
    Answer ask(String message, String title);

    /**
     * Asks a question with the answers Yes, No and Cancel, with a common title.
     *
     * @param message question
     * @return answer; {@link Answer#CANCEL} if the user closed the dialog
     */
    default Answer ask(String message) {
        return ask(message, "Confirmation");
    }

    /**
     * Asks for a text.
     *
     * @param message what to enter
     * @param title   title
     * @param initial text offered at first; can be empty
     * @return text, which can be empty; no value if the user cancelled the dialog
     */
    Optional<String> readString(String message, String title, String initial);

    /**
     * Asks for a text. No text is offered.
     *
     * @param message what to enter
     * @param title   title
     * @return text, which can be empty; no value if the user cancelled the dialog
     */
    default Optional<String> readString(String message, String title) {
        return readString(message, title, "");
    }

    /**
     * Asks for a whole number. The user can write it in every format of
     * {@link net.emustudio.emulib.number.Numbers#parseInt(String)}. The dialog stays open until the number is valid or
     * the user cancels it.
     *
     * @param message what to enter
     * @param title   title
     * @param initial number offered at first
     * @return number; empty if the user cancelled the dialog
     */
    Optional<Integer> readInteger(String message, String title, int initial);

    /**
     * Asks for a number with a decimal point. The dialog stays open until the number is valid or the user cancels it.
     *
     * @param message what to enter
     * @param title   title
     * @param initial number offered at first
     * @return number; empty if the user cancelled the dialog
     */
    Optional<Double> readDouble(String message, String title, double initial);

    /**
     * Asks for one item of a list. Items are shown by {@link Object#toString()}.
     *
     * @param message what to choose
     * @param title   title
     * @param items   offered items, at least one
     * @param initial item selected at first
     * @param <T>     type of items
     * @return chosen item; empty if the user cancelled the dialog
     * @throws IllegalArgumentException if the initial item is not among the items
     */
    default <T> Optional<T> choose(String message, String title, List<T> items, T initial) {
        return choose(message, title, items, initial, Object::toString);
    }

    /**
     * Asks for one item of a list.
     *
     * @param message what to choose
     * @param title   title
     * @param items   offered items, at least one
     * @param initial item selected at first
     * @param format  returns the text of an item
     * @param <T>     type of items
     * @return chosen item; empty if the user cancelled the dialog
     * @throws IllegalArgumentException if the initial item is not among the items
     */
    <T> Optional<T> choose(String message, String title, List<T> items, T initial, Function<? super T, String> format);

    /**
     * Asks for an existing file.
     *
     * @param title     title
     * @param directory directory shown at first; null for the last used one
     * @param types     offered file types; if empty, all files are offered
     * @return file; empty if the user cancelled the dialog
     */
    Optional<Path> openFile(String title, Path directory, List<FileType> types);

    /**
     * Asks for existing files. In the terminal the user can choose only one.
     *
     * @param title     title
     * @param directory directory shown at first; null for the last used one
     * @param types     offered file types; if empty, all files are offered
     * @return files; empty if the user cancelled the dialog
     */
    List<Path> openFiles(String title, Path directory, List<FileType> types);

    /**
     * Asks where to save a file. If the user writes a name which does not match the selected type, its first extension is
     * added. If the file already exists, the user must confirm that it can be overwritten.
     *
     * @param title     title
     * @param directory directory shown at first; null for the last used one
     * @param types     offered file types; if empty, the name is not changed
     * @return file, which the plugin can overwrite; empty if the user cancelled the dialog
     */
    Optional<Path> saveFile(String title, Path directory, List<FileType> types);

    /**
     * Asks for an existing directory.
     *
     * @param title     title
     * @param directory directory shown at first; null for the last used one
     * @return directory; empty if the user cancelled the dialog
     */
    Optional<Path> chooseDirectory(String title, Path directory);

    /**
     * Answer to a question.
     */
    enum Answer {
        /**
         * The user agrees.
         */
        YES,
        /**
         * The user disagrees.
         */
        NO,
        /**
         * The user does not want to continue, or there is no user.
         */
        CANCEL
    }
}
