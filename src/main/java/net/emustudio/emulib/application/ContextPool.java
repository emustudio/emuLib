/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.application;

import net.emustudio.emulib.plugin.Context;
import net.emustudio.emulib.plugin.Plugin;
import net.emustudio.emulib.plugin.compiler.CompilerContext;
import net.emustudio.emulib.plugin.device.DeviceContext;
import net.emustudio.emulib.plugin.memory.MemoryContext;

import javax.annotation.concurrent.NotThreadSafe;
import java.util.regex.Pattern;

/**
 * Context pool manages contexts of all plugins.
 * Serialize pool access with plugin lifecycle operations.
 * <p>
 * A plugin registers its contexts in its constructor and obtains contexts of other (connected) plugins in
 * {@link Plugin#initialize()}.
 */
@NotThreadSafe
public interface ContextPool {
    String DEFAULT_PORT = "default";

    /** Validates and returns a context port ID. */
    static String requirePortId(String portId) {
        if (portId == null || !Pattern.matches("[a-z][a-z0-9-]{0,31}", portId)) {
            throw new IllegalArgumentException("Invalid context port ID: " + portId);
        }
        return portId;
    }

    /**
     * Register plugin context.
     * <p>
     * Context interface is the "key" under which the context object is registered. Lookup is by exact interface, so
     * register memory under {@link MemoryContext} for {@link #getMemory}, and devices under {@link DeviceContext}
     * for lookup by their declared value types.
     * Registers on {@link #DEFAULT_PORT}.
     *
     * @param pluginID         owner plugin ID
     * @param context          the context object
     * @param contextInterface context interface implemented by the context object
     * @throws IllegalArgumentException if contextInterface is not an interface or context does not implement it
     * @throws IllegalStateException if the owner already registered a context on the default port and exact interface
     */
    default void register(long pluginID, Context context, Class<? extends Context> contextInterface) {
        register(pluginID, DEFAULT_PORT, context, contextInterface);
    }

    /**
     * Registers a context on an explicit port. The same context may be registered on distinct ports.
     *
     * @throws IllegalArgumentException if the port ID or context interface is invalid
     * @throws IllegalStateException if the owner already registered a context on this port and exact interface
     */
    void register(long pluginID, String portID, Context context, Class<? extends Context> contextInterface);

    /**
     * Unregisters all contexts of the plugin registered under given context interface.
     *
     * @param pluginID         owner plugin ID
     * @param contextInterface context interface
     * @return true if contexts were unregistered, false if there was nothing to unregister
     */
    boolean unregister(long pluginID, Class<? extends Context> contextInterface);

    /**
     * Resolves a context through the requesting plugin's explicitly selected local port.
     *
     * @throws IllegalArgumentException if the port ID or context interface is invalid
     * @throws ContextNotFoundException if no connected registration matches
     * @throws AmbiguousContextException if more than one connected registration matches
     */
    <T extends Context> T get(long pluginID, Class<T> contextInterface, String localPortID)
            throws ContextNotFoundException;

    /**
     * Gets the first accessible default-port context through an ordinary connection, with the requesting
     * plugin's own default-port context as a fallback.
     *
     * @param <T>              context type
     * @param pluginID         requesting plugin ID
     * @param contextInterface context interface
     * @return plugin context
     * @throws ContextNotFoundException if the context does not exist or the plugin is not allowed to get it
     */
    <T extends Context> T get(long pluginID, Class<T> contextInterface) throws ContextNotFoundException;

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
     * Looks up the first accessible device registered under {@link DeviceContext} and checks its declared read and write types.
     * Use the device-specific interface to look up endpoints with parameterized value types.
     *
     * @param pluginID requesting plugin ID
     * @param readType expected read value class
     * @param writeType expected write value class
     * @param <R> read value type
     * @param <W> write value type
     * @return the accessible device with the specified value types
     * @throws ContextNotFoundException if the device is unavailable or either declared value type differs
     */
    <R, W> DeviceContext<R, W> getDevice(long pluginID, Class<R> readType, Class<W> writeType)
            throws ContextNotFoundException;
}
