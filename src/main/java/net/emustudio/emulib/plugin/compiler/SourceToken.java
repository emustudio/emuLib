/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler;

import javax.annotation.concurrent.Immutable;
import java.util.Objects;

/**
 * Immutable lexical token with an optional declaration name or include path.
 */
@Immutable
public final class SourceToken implements Token {
    private final int type, offset;
    private final String text, name, referencedFile;

    public SourceToken(int type, int offset, String text) {
        this(type, offset, text, null, null);
    }

    public SourceToken(int type, int offset, String text, String name, String referencedFile) {
        this.type = type;
        this.offset = offset;
        this.text = Objects.requireNonNull(text);
        this.name = name;
        this.referencedFile = referencedFile;
    }

    @Override
    public int getType() {
        return type;
    }

    @Override
    public int getOffset() {
        return offset;
    }

    @Override
    public String getText() {
        return text;
    }

    @Override
    public String getSymbolName() {
        return name;
    }

    @Override
    public String getReferencedFile() {
        return referencedFile;
    }
}
