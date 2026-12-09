/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runners.model.Statement;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class DialogBaseTest {
    @Rule
    public TestRule onEdt = (test, description) -> new Statement() {
        @Override
        public void evaluate() throws Throwable {
            AtomicReference<Throwable> failure = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                try {
                    test.evaluate();
                } catch (Throwable error) {
                    failure.set(error);
                }
            });
            if (failure.get() != null) {
                throw failure.get();
            }
        }
    };

    private TestDialog dialog;

    private static class TestDialog extends DialogBase {
        private final JComponent content;
        private final boolean closeOnEscape;

        TestDialog(Window parent, boolean modal, JComponent content, boolean closeOnEscape) {
            super(parent, "Test Dialog", modal);
            this.content = content;
            this.closeOnEscape = closeOnEscape;
            buildContent();
        }

        @Override
        protected JComponent initializeComponents() {
            return content;
        }

        @Override
        protected boolean shouldCloseOnEscape() {
            return closeOnEscape;
        }

    }

    @Before
    public void setUp() {
        Assume.assumeFalse("Skipping: headless environment", GraphicsEnvironment.isHeadless());
    }

    @After
    public void tearDown() {
        if (dialog != null) {
            dialog.dispose();
        }
    }

    private TestDialog createDialog(JComponent content) {
        return dialog = new TestDialog(null, false, content, true);
    }

    @Test
    public void testNullParentUsesSharedOwnerFrame() {
        createDialog(new JPanel());

        assertSame(JOptionPane.getRootFrame(), dialog.getOwner());
        assertEquals("Test Dialog", dialog.getTitle());
        assertEquals(JDialog.DISPOSE_ON_CLOSE, dialog.getDefaultCloseOperation());
    }

    @Test
    public void testDialogParentIsOwner() {
        JDialog parent = new JDialog();
        dialog = new TestDialog(parent, false, new JPanel(), true);

        assertSame(parent, dialog.getOwner());
        parent.dispose();
    }

    @Test
    public void testModality() {
        assertTrue(new TestDialog(null, true, null, true).isModal());
        assertFalse(createDialog(null).isModal());
    }

    @Test
    public void testBuildContentAddsFocusableContentAndPacks() {
        JPanel content = new JPanel();
        content.setFocusable(false);
        content.setPreferredSize(new Dimension(300, 200));
        createDialog(content);

        Container contentPane = dialog.getContentPane();
        assertTrue(contentPane.getLayout() instanceof BorderLayout);
        assertEquals(1, contentPane.getComponentCount());
        assertSame(content, contentPane.getComponent(0));
        assertTrue(content.isFocusable());
        assertTrue(dialog.getWidth() >= 300 && dialog.getHeight() >= 200);
    }

    @Test
    public void testNullContentAddsNothing() {
        createDialog(null);

        assertEquals(0, dialog.getContentPane().getComponentCount());
    }

    @Test
    public void testEscapeRootPaneBindingClosesDialogAfterEachShow() {
        createDialog(new JPanel());

        for (int show = 0; show < 2; show++) {
            dialog.setVisible(true);
            assertTrue(escapeAction(dialog).isEnabled());
            escapeAction(dialog).actionPerformed(null);
            assertFalse(dialog.isDisplayable());
        }
    }

    @Test
    public void testEscapeDoesNotCloseWhenDisabled() {
        dialog = new TestDialog(null, false, new JPanel(), false);
        dialog.setVisible(true);

        assertFalse(escapeAction(dialog).isEnabled());
        assertTrue(dialog.isShowing());
    }

    @Test
    public void testFocusedEscapeBindingTakesPrecedence() {
        JTextField field = new JTextField();
        AtomicBoolean handled = new AtomicBoolean();
        field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "reset");
        field.getActionMap().put("reset", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                handled.set(true);
            }
        });
        createDialog(field).setVisible(true);

        assertTrue(SwingUtilities.processKeyBindings(new KeyEvent(field, KeyEvent.KEY_PRESSED, 0, 0,
                KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED)));
        assertTrue(handled.get());
        assertTrue(dialog.isShowing());
    }

    private static Action escapeAction(JDialog dialog) {
        Object binding = dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
        return dialog.getRootPane().getActionMap().get(binding);
    }
}
