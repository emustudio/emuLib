/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.annotations;

/**
 * Listener of changes of {@link Annotations}. The thread which makes the change calls it after the change, so it must return
 * quickly. If an annotation was edited, the old one is removed and then a new one is added.
 */
public interface AnnotationListener {

    /**
     * Called when an annotation was added.
     *
     * @param annotation added annotation
     */
    void added(Annotation annotation);

    /**
     * Called when an annotation was removed.
     *
     * @param annotation removed annotation
     */
    void removed(Annotation annotation);
}
