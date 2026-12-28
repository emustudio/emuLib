/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.annotations;

import net.emustudio.emulib.plugin.compiler.SourceCodePosition;

import java.util.List;
import java.util.OptionalInt;

/**
 * Notes attached to memory addresses: labels, comments, source code and breakpoints.
 * <p>
 * Addresses are those which the CPU sees. If the memory has banks, an annotation belongs to its address in all of them.
 *
 * <h2>Who can change annotations</h2>
 * Everybody can see all annotations. A plugin can add annotations of any kind and remove its own. The user can add, edit and
 * remove his own annotations of the kinds {@link Kind#COMMENT} and {@link Kind#BREAKPOINT}. emuStudio can remove any.
 * An {@link Annotation} is immutable; an edited one is replaced.
 * <p>
 * Any thread can call all methods.
 */
public interface Annotations {

    /**
     * What an annotation means.
     */
    enum Kind {
        /**
         * Name of an address in the source code. Compilers add it.
         */
        LABEL,
        /**
         * Note for the user.
         */
        COMMENT,
        /**
         * Source code of an instruction or of data. Compilers add it, with the position in the source file.
         */
        SOURCE,
        /**
         * The CPU stops before it executes the instruction at the address.
         */
        BREAKPOINT
    }

    /**
     * Adds an annotation without a position in a source file.
     *
     * @param start first address
     * @param end   address after the last one
     * @param kind  kind
     * @param text  text, which can be empty
     * @return new annotation, owned by the calling plugin
     * @throws IllegalArgumentException if {@code start} is negative, or {@code end} is not greater than {@code start}
     */
    Annotation add(int start, int end, Kind kind, String text);

    /**
     * Adds an annotation.
     *
     * @param start  first address
     * @param end    address after the last one
     * @param kind   kind
     * @param text   text, which can be empty
     * @param source position in a source file
     * @return new annotation, owned by the calling plugin
     * @throws IllegalArgumentException if {@code start} is negative, or {@code end} is not greater than {@code start}
     */
    Annotation add(int start, int end, Kind kind, String text, SourceCodePosition source);

    /**
     * Removes an annotation of the calling plugin.
     *
     * @param annotation annotation; nothing happens if it was already removed
     * @throws IllegalStateException if the annotation belongs to somebody else
     */
    void remove(Annotation annotation);

    /**
     * Removes all annotations of the calling plugin. Listeners are called after all of them are removed, so a listener which
     * fails cannot keep any of them.
     */
    void removeAll();

    /**
     * Tells whether an address has an annotation of the given kind, from any owner.
     * <p>
     * The CPU asks for a breakpoint before every instruction, so an implementation must keep this contract:
     * <ul>
     *     <li>It takes constant time, regardless of the number of annotations.</li>
     *     <li>It does not lock and does not allocate memory.</li>
     *     <li>It sees every finished change at once, also if another thread made it.</li>
     *     <li>It returns false for an address out of the memory, and never throws.</li>
     * </ul>
     *
     * @param address address
     * @param kind    kind
     * @return true if there is at least one such annotation
     */
    boolean contains(int address, Kind kind);

    /**
     * Returns all annotations of an address. It is not fast enough to be called for every instruction.
     *
     * @param address address
     * @return annotations which contain the address, ordered by their start
     */
    List<Annotation> get(int address);

    /**
     * Returns all annotations of a range. It is not fast enough to be called for every instruction.
     *
     * @param start first address
     * @param end   address after the last one
     * @return annotations which contain any address of the range, ordered by their start
     */
    List<Annotation> get(int start, int end);

    /**
     * Returns the color with which emuStudio marks an annotation: the user chose it, or it is derived from addresses of the
     * annotation. A window of a plugin can use it to mark the same addresses, see
     * {@link net.emustudio.emulib.ui.TableModel#getMarks(int, int)}.
     *
     * @param annotation annotation
     * @return color {@code 0xRRGGBB}; empty if annotations have no colors, e.g. in a compiler run from the command line
     */
    default OptionalInt getColor(Annotation annotation) {
        return OptionalInt.empty();
    }

    /**
     * Adds a listener of changes made by anybody.
     *
     * @param listener listener
     */
    void addListener(AnnotationListener listener);

    /**
     * Removes a listener of changes.
     *
     * @param listener listener; nothing happens if it is not registered
     */
    void removeListener(AnnotationListener listener);
}
