/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import net.emustudio.emulib.application.ui.GUI;

import javax.annotation.concurrent.NotThreadSafe;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

/**
 * Base class for emuStudio dialogs. Construct, show and hide dialogs on the Swing event dispatch thread.
 * <p>
 * Subclasses implement {@link #initializeComponents()} and call {@link #buildContent()} as the last statement
 * of their constructor. The dialog is packed, centered on its parent, disposed on close, and closed by ESC
 * (unless {@link #shouldCloseOnEscape()} returns {@code false}). A disposed dialog can be shown again.
 */
@NotThreadSafe
public abstract class DialogBase extends JDialog {

    /**
     * @param parent parent window; {@code null} uses the shared Swing owner frame
     * @param title  dialog title
     * @param modal  whether the dialog blocks other application windows
     */
    protected DialogBase(Window parent, String title, boolean modal) {
        super(parent == null ? JOptionPane.getRootFrame() : parent, title,
                modal ? ModalityType.APPLICATION_MODAL : ModalityType.MODELESS);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        GUI.relayoutOnShow(this);

        JRootPane root = getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        root.getActionMap().put("close", new AbstractAction() {
            @Override
            public boolean isEnabled() {
                return shouldCloseOnEscape();
            }

            @Override
            public void actionPerformed(ActionEvent event) {
                if (isEnabled()) {
                    dispose();
                }
            }
        });
    }

    /**
     * Disposes the dialog. Calls from outside the EDT queue disposal on the EDT.
     */
    @Override
    public void dispose() {
        if (SwingUtilities.isEventDispatchThread()) {
            super.dispose();
        } else {
            SwingUtilities.invokeLater(super::dispose);
        }
    }

    /**
     * Shows or hides the dialog. Showing a visible modeless dialog brings it to the front.
     *
     * @param visible whether to show the dialog
     */
    @Override
    public void setVisible(boolean visible) {
        if (visible && !isModal() && isVisible()) {
            toFront();
            return;
        }
        super.setVisible(visible);
    }

    /**
     * Checked on every ESC press; return {@code false} to let ESC propagate (e.g. to an emulated keyboard).
     *
     * @return whether ESC closes the dialog (default {@code true})
     */
    protected boolean shouldCloseOnEscape() {
        return true;
    }

    /**
     * Adds content from {@link #initializeComponents()}, packs and centers the dialog.
     * Must be the last statement of the subclass constructor.
     */
    protected void buildContent() {
        JComponent content = initializeComponents();
        if (content != null) {
            // A focusable component is needed for key events to be delivered at all.
            content.setFocusable(true);
            getContentPane().setLayout(new BorderLayout());
            getContentPane().add(content, BorderLayout.CENTER);
            pack();
        }
        setLocationRelativeTo(getParent());
    }

    /**
     * @return main content component, or {@code null} for an empty dialog
     */
    protected abstract JComponent initializeComponents();
}
