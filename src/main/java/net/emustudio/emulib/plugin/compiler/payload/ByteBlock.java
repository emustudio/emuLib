/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.compiler.payload;

import javax.annotation.concurrent.Immutable;

@Immutable
public final class ByteBlock {
    private final int address;
    private final byte[] data;

    public ByteBlock(int address, byte[] data) {
        this.address = address;
        this.data = data.clone();
    }

    public int getAddress() {
        return address;
    }

    public byte[] getData() {
        return data.clone();
    }
}
