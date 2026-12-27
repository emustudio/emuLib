/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.plugin;

/**
 * Marker of a plugin context. Contexts are the only way plugins communicate with each other.
 * <p>
 * A plugin registers its contexts in the {@link net.emustudio.emulib.application.plugins.ContextPool context pool} in its
 * constructor, and gets contexts of other plugins in {@link Plugin#initialize()}. It can get only contexts of plugins to
 * which it is connected in the computer schema.
 * <p>
 * A context should allow what the real device allowed on its wires, not access to everything in the plugin. A plugin can
 * use the contexts of emuLib, or define its own interface which extends this one or any other context.
 * <p>
 * Any thread can call a context, so implementations must be thread-safe.
 */
public interface Context {
}
