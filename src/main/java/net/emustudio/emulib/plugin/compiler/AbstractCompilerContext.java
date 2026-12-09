/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import java.util.Objects;
import java.util.Optional;

/** Thread-safe latest-build storage for compiler contexts. */
public abstract class AbstractCompilerContext implements CompilerContext {
    private volatile CompiledProgram latestProgram;

    @Override
    public final Optional<CompiledProgram> getLatestProgram() {
        return Optional.ofNullable(latestProgram);
    }

    protected final void clearProgram() {
        latestProgram = null;
    }

    protected final void setProgram(CompiledProgram program) {
        latestProgram = Objects.requireNonNull(program);
    }
}
