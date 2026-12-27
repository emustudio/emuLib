/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.plugins;

/** Raised when an explicit port lookup matches several context registrations. */
public class AmbiguousContextException extends ContextNotFoundException {
    public AmbiguousContextException(String message) {
        super(message);
    }
}
