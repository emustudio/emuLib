/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
/**
 * User interface of plugins and emuStudio. A window is described once; emuStudio draws it in a graphical window or as a
 * full-screen text interface in a terminal. No type of this package depends on Swing, AWT or another toolkit.
 * <p>
 * Everything starts with {@link net.emustudio.emulib.ui.GUI}, which makes windows, dialogs and panels. They are
 * containers and make all other widgets.
 *
 * <h2>Threads</h2>
 * Callbacks, table models and {@code showGUI()} of a plugin run on one thread, called the UI thread. They must be fast,
 * because the user interface waits for them.
 * <p>
 * All methods of windows and widgets can be called from any thread, e.g. from the emulation thread. They do not wait for
 * drawing: a widget remembers its last state and it is drawn at most 60 times a second. It is therefore fine to set a
 * lamp after every instruction.
 *
 * <h2>Callbacks</h2>
 * Methods named {@code on…} set the only callback of that kind; another call replaces it. Callbacks tell what the
 * <em>user</em> did. A change made by the plugin, such as {@link net.emustudio.emulib.ui.Toggle#on(boolean)}, does not call them. An exception
 * thrown by a callback is logged and the window goes on.
 *
 * <h2>Layout</h2>
 * There are no positions or sizes in pixels, except for parts of a picture, see {@link net.emustudio.emulib.ui.Image}.
 * A container puts widgets below each other, unless it is made by
 * {@link net.emustudio.emulib.ui.Container#row()} or {@link net.emustudio.emulib.ui.Container#grid(int)}. Labels of controls which are below each other are
 * aligned. Free space is shared by the widgets marked with {@link net.emustudio.emulib.ui.Widget#grow()}; without them it stays empty at the end.
 *
 * <h2>Example</h2>
 * <pre>{@code
 * Window window = gui.window("88-SIO");
 * Section port = window.section("Port 0x10");
 * Lamp ready = port.lamp("Ready");
 * port.button("Detach", this::detach).shortcut(Key.ctrl('D'));
 * window.show();
 * }</pre>
 */
package net.emustudio.emulib.ui;
