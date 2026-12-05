/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Supplier;

/** Owns one modeless dialog and brings it forward when opened again. */
public final class ModelessDialog {
    private JDialog dialog;

    /** Opens the dialog on the Swing event dispatch thread. Creates a fresh dialog after disposal. */
    public void show(Supplier<? extends JDialog> createDialog) {
        if (dialog != null && dialog.isDisplayable()) {
            dialog.setVisible(true);
            dialog.toFront();
            return;
        }

        JDialog opened = createDialog.get();
        dialog = opened;
        opened.setModal(false);
        opened.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                if (dialog == opened) dialog = null;
            }
        });
        opened.setVisible(true);
    }

    /** Disposes the dialog on the Swing event dispatch thread. Can be called from any thread. */
    public void close() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::close);
            return;
        }
        JDialog closing = dialog;
        dialog = null;
        if (closing != null) closing.dispose();
    }

    /** Creates an OK/Cancel dialog for use with {@link #show}. Runs {@code accept} only on OK. */
    public static JDialog confirmation(Component parent, String title, Object content, int messageType,
                                       Runnable accept) {
        JOptionPane options = new JOptionPane(content, messageType, JOptionPane.OK_CANCEL_OPTION);
        JDialog dialog = options.createDialog(parent, title);
        options.addPropertyChangeListener(JOptionPane.VALUE_PROPERTY, event -> {
            Object value = event.getNewValue();
            if (value == JOptionPane.UNINITIALIZED_VALUE) return;
            dialog.dispose();
            if (Integer.valueOf(JOptionPane.OK_OPTION).equals(value)) accept.run();
        });
        return dialog;
    }
}
