/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Base class of a memory context. It implements listeners.
 *
 * @param <C> type of a cell
 */
public abstract class AbstractMemoryContext<C> implements MemoryContext<C> {
    private static final Logger LOGGER = LoggerFactory.getLogger(AbstractMemoryContext.class);

    private final List<MemoryListener> listeners = new CopyOnWriteArrayList<>();

    /**
     * Creates the context.
     */
    protected AbstractMemoryContext() {
    }

    @Override
    public final void addMemoryListener(MemoryListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    @Override
    public final void removeMemoryListener(MemoryListener listener) {
        listeners.remove(listener);
    }

    /**
     * Calls listeners. The memory must call it after every write and after every switch of a bank. It must not hold a lock
     * which a listener could wait for.
     *
     * @param from address of the first changed cell
     * @param to   address of the last changed cell
     */
    protected final void notifyMemoryChanged(int from, int to) {
        for (MemoryListener listener : listeners) {
            try {
                listener.memoryChanged(from, to);
            } catch (Throwable e) { // other listeners must learn about the change
                LOGGER.error("Memory listener failed", e);
            }
        }
    }
}
