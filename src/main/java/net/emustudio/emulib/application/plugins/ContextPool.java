/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application.plugins;

import net.emustudio.emulib.plugin.Context;

import java.util.Optional;

/**
 * Contexts of the plugins which are connected to the calling plugin. It is the only way plugins get access to each other.
 * <p>
 * A plugin registers its contexts in its constructor, and gets contexts of other plugins in
 * {@link net.emustudio.emulib.plugin.Plugin#initialize()}:
 * <pre>{@code
 * MemoryContext<Byte> memory = applicationApi.getContextPool().getOrThrow(MemoryContext.class);
 * }</pre>
 *
 * <h2>Connections</h2>
 * The user connects plugins in the schema editor. Each connection has an ID at both ends, which is
 * {@value net.emustudio.emulib.plugin.ContextDescriptor#DEFAULT_ID} unless the user chooses another one. A lookup of a
 * type and an ID proceeds in this order:
 * <ol>
 *     <li>If some connections have the ID at the end of the caller, only these are followed. Each leads to the context
 *     which the plugin at the other end registered with the type and with the ID at that end.</li>
 *     <li>Otherwise, contexts registered with the type and the ID are searched in all connected plugins.</li>
 * </ol>
 * For example, a CPU with two tapes calls {@code getOrThrow(TapeContext.class, "input")}. The connection has the ID
 * {@code input} at the CPU and {@code default} at the tape, so the tape does not have to know what it is used for.
 * <p>
 * The type must be the one used in the registration, not its super-interface. A plugin which is a member of several
 * connections, or implements several contexts, is found by the same rules.
 *
 * <h2>What is checked</h2>
 * Registered contexts must agree with {@code provides} in the plugin descriptor. A lookup is not compared with
 * {@code requires}; the schema editor checks that all required plugins are connected and have the right cell type.
 */
public interface ContextPool {

    /**
     * Registers a context with the ID {@value net.emustudio.emulib.plugin.ContextDescriptor#DEFAULT_ID}.
     *
     * @param type    interface which other plugins use to get the context
     * @param context context
     * @param <T>     type of the context
     * @throws IllegalArgumentException see {@link #register(Class, String, Context)}
     * @throws IllegalStateException    see {@link #register(Class, String, Context)}
     */
    <T extends Context> void register(Class<T> type, T context);

    /**
     * Registers a context. A plugin can register the same context with more types and IDs.
     *
     * @param type    interface which other plugins use to get the context
     * @param id      ID which distinguishes contexts of the same type
     * @param context context
     * @param <T>     type of the context
     * @throws IllegalArgumentException if the type is not an interface, if the plugin descriptor does not provide a context
     *                                  of this type and ID, or if the context returns another cell or data type than the
     *                                  {@code cellType} in the descriptor
     * @throws IllegalStateException    if it is called after the constructor of the plugin has ended, or if the plugin has
     *                                  already registered a context with this type and ID
     */
    <T extends Context> void register(Class<T> type, String id, T context);

    /**
     * Finds a context with the ID {@value net.emustudio.emulib.plugin.ContextDescriptor#DEFAULT_ID}.
     *
     * @param type type of the context
     * @param <T>  type of the context
     * @return context, or empty if no connected plugin has it
     * @throws AmbiguousContextException if more contexts match
     */
    <T extends Context> Optional<T> get(Class<T> type) throws AmbiguousContextException;

    /**
     * Finds a context.
     *
     * @param type type of the context
     * @param id   ID of the context, or the ID which the caller has at its end of the connection
     * @param <T>  type of the context
     * @return context, or empty if no connected plugin has it
     * @throws AmbiguousContextException if more contexts match
     */
    <T extends Context> Optional<T> get(Class<T> type, String id) throws AmbiguousContextException;

    /**
     * Finds a context with the ID {@value net.emustudio.emulib.plugin.ContextDescriptor#DEFAULT_ID}, without which the
     * plugin cannot work.
     *
     * @param type type of the context
     * @param <T>  type of the context
     * @return context
     * @throws ContextNotFoundException  if no connected plugin has it
     * @throws AmbiguousContextException if more contexts match
     */
    <T extends Context> T getOrThrow(Class<T> type) throws ContextNotFoundException, AmbiguousContextException;

    /**
     * Finds a context without which the plugin cannot work.
     *
     * @param type type of the context
     * @param id   ID of the context, or the ID which the caller has at its end of the connection
     * @param <T>  type of the context
     * @return context
     * @throws ContextNotFoundException  if no connected plugin has it
     * @throws AmbiguousContextException if more contexts match
     */
    <T extends Context> T getOrThrow(Class<T> type, String id)
            throws ContextNotFoundException, AmbiguousContextException;
}
