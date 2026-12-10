/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.Context;
import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.plugin.compiler.CompilerContext;
import net.emustudio.emulib.plugin.device.DeviceContext;
import net.emustudio.emulib.plugin.memory.MemoryContext;

import javax.annotation.concurrent.NotThreadSafe;

/**
 * Context pool manages contexts of all plugins.
 * Serialize pool access with plugin lifecycle operations.
 * <p>
 * A plugin registers its contexts in its constructor and obtains contexts of other (connected) plugins in
 * {@link Plugin#initialize()}.
 */
@NotThreadSafe
public interface ContextPool {

    /**
     * Register plugin context.
     * <p>
     * Context interface is the "key" under which the context object is registered. Lookup is by exact interface, so
     * register memory under {@link MemoryContext} for {@link #getMemory}, and devices under {@link DeviceContext}
     * for lookup by their declared value types.
     * Contexts registered under the same interface (by any plugin) are indexed from 0 in registration order.
     *
     * @param pluginID         owner plugin ID
     * @param context          the context object
     * @param contextInterface context interface implemented by the context object
     * @throws IllegalArgumentException if contextInterface is not an interface or context does not implement it
     * @throws IllegalStateException    if the context is already registered
     */
    void register(long pluginID, Context context, Class<? extends Context> contextInterface);

    /**
     * Unregisters all contexts of the plugin registered under given context interface.
     *
     * @param pluginID         owner plugin ID
     * @param contextInterface context interface
     * @return true if contexts were unregistered, false if there was nothing to unregister
     */
    boolean unregister(long pluginID, Class<? extends Context> contextInterface);

    /**
     * Get registered context of a plugin connected to the requesting plugin.
     * For index -1, use the requesting plugin's own registration if no connected provider is accessible.
     *
     * @param <T>              context type
     * @param pluginID         requesting plugin ID
     * @param contextInterface context interface
     * @param index            0-based index of the context object, or -1 for the first accessible one
     * @return plugin context
     * @throws ContextNotFoundException if the context does not exist or the plugin is not allowed to get it
     */
    <T extends Context> T get(long pluginID, Class<T> contextInterface, int index) throws ContextNotFoundException;

    /**
     * Get the first accessible registered context, including the requesting plugin's own context as a fallback.
     * Same as {@code get(pluginID, contextInterface, -1)}.
     *
     * @param <T>              context type
     * @param pluginID         requesting plugin ID
     * @param contextInterface context interface
     * @return plugin context
     * @throws ContextNotFoundException if the context does not exist or the plugin is not allowed to get it
     */
    default <T extends Context> T get(long pluginID, Class<T> contextInterface) throws ContextNotFoundException {
        return get(pluginID, contextInterface, -1);
    }

    /**
     * Get first accessible memory context with given cell type.
     *
     * @param <C>      memory cell type
     * @param pluginID requesting plugin ID
     * @param cellType expected memory cell type
     * @return memory context
     * @throws ContextNotFoundException if the memory does not exist, is not accessible or has different cell type
     */
    @SuppressWarnings("unchecked")
    default <C> MemoryContext<C> getMemory(long pluginID, Class<C> cellType) throws ContextNotFoundException {
        MemoryContext<?> memory = get(pluginID, MemoryContext.class);
        if (memory.getCellTypeClass() != cellType) {
            throw new ContextNotFoundException(
                    "Unexpected memory cell type. Expected " + cellType + " but was: " + memory.getCellTypeClass());
        }
        return (MemoryContext<C>) memory;
    }

    /**
     * Gets an accessible compiler context for the given payload type.
     *
     * @param <C> payload type
     * @param pluginID requesting plugin ID
     * @param payloadClass expected payload class
     * @return compiler context for the requested payload type
     * @throws ContextNotFoundException if no accessible compiler context provides this payload type
     */
    @SuppressWarnings("unchecked")
    default <C> CompilerContext<C> getCompiler(long pluginID, Class<C> payloadClass) throws ContextNotFoundException {
        CompilerContext<?> compiler = get(pluginID, CompilerContext.class);
        if (compiler.getPayloadClass() != payloadClass) {
            throw new ContextNotFoundException(
                    "Unexpected payload type. Expected " + payloadClass + " but was: " + compiler.getPayloadClass());
        }
        return (CompilerContext<C>) compiler;
    }

    /**
     * Looks up a device registered under {@link DeviceContext} and checks its declared read and write types.
     * Use the device-specific interface to look up endpoints with parameterized value types.
     *
     * @param pluginID requesting plugin ID
     * @param readType expected read value class
     * @param writeType expected write value class
     * @param index index in device registration order, or -1 for the first accessible device
     * @param <R> read value type
     * @param <W> write value type
     * @return the accessible device with the specified value types
     * @throws ContextNotFoundException if the device is unavailable or either declared value type differs
     */
    <R, W> DeviceContext<R, W> getDevice(long pluginID, Class<R> readType, Class<W> writeType, int index)
            throws ContextNotFoundException;

    /** Looks up the first accessible device and checks its declared value types. */
    default <R, W> DeviceContext<R, W> getDevice(long pluginID, Class<R> readType, Class<W> writeType)
            throws ContextNotFoundException {
        return getDevice(pluginID, readType, writeType, -1);
    }
}
