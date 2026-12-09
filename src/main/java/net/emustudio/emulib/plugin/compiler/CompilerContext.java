/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import net.emustudio.emulib.plugin.Context;

import java.util.Optional;

/** Provides the most recent successful build from a connected compiler. */
public interface CompilerContext extends Context {
    /** Empty until a build succeeds and while a new build is running or has failed. */
    Optional<CompiledProgram> getLatestProgram();
}
