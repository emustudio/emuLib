/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import net.emustudio.emulib.application.ui.Dialogs;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.io.recording.RecordingSession;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeListener;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.easymock.EasyMock.createStrictMock;
import static org.easymock.EasyMock.expect;
import static org.easymock.EasyMock.replay;
import static org.easymock.EasyMock.verify;
import static org.junit.Assert.*;

public class RecordingControlsTest {
    private static final Path INITIAL_DIRECTORY = Path.of(System.getProperty("user.dir"));
    private static final List<FileType> MP4_FILES = List.of(new FileType("MP4 video", "mp4"));

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private final Dialogs dialogs = createStrictMock(Dialogs.class);

    @Test
    public void successfulSaveRemembersDirectoryForThatWindow() throws Exception {
        Path target = folder.newFolder().toPath().resolve("capture.mp4");
        expect(chooseFile(INITIAL_DIRECTORY)).andReturn(Optional.of(target));
        expect(chooseFile(target.getParent())).andReturn(Optional.empty());
        expect(chooseFile(INITIAL_DIRECTORY)).andReturn(Optional.empty());
        replay(dialogs);

        WindowControls window = new WindowControls();
        window.finish(true, true);
        assertTrue(Files.size(target) > 0);
        window.finish(true, true);
        new WindowControls().finish(true, true);

        verify(dialogs);
    }

    @Test
    public void canceledChooserDiscardsAndKeepsSaveDirectory() throws Exception {
        expect(chooseFile(INITIAL_DIRECTORY)).andReturn(Optional.empty()).times(2);
        replay(dialogs);

        WindowControls window = new WindowControls();
        window.finish(true, true);
        window.finish(true, true);

        verify(dialogs);
    }

    @Test
    public void windowCloseDiscardsWithoutOpeningChooser() throws Exception {
        replay(dialogs);

        new WindowControls().finish(false, true);

        verify(dialogs);
    }

    @Test
    public void windowCloseWhileStartingDiscardsTheSessionWithoutAttaching() throws Exception {
        replay(dialogs);
        WindowControls window = new WindowControls();
        AtomicReference<RecordingSession> created = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            window.button.addPropertyChangeListener("enabled", event -> {
                if (window.button.isEnabled()) {
                    finished.countDown();
                }
            });
            window.controls.start(() -> {
                RecordingSession session = new RecordingSession(32, 32, 1, 60, 48000);
                created.set(session);
                return session;
            }, session -> fail("Closed window attached a recording"));
            window.controls.discardPendingStart();
        });

        assertTrue("Recording worker did not finish", finished.await(10, TimeUnit.SECONDS));
        try (RecordingSession session = created.get()) {
            assertFalse(session.captureVideo(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)));
        }
        verify(dialogs);
    }

    @Test
    public void failedAttachmentDiscardsTheSessionAndRestoresTheRecordButton() throws Exception {
        dialogs.showError("Could not start recording. See the log file for details.", "Recording");
        replay(dialogs);

        WindowControls window = new WindowControls();
        CountDownLatch finished = new CountDownLatch(1);
        try (RecordingSession session = new RecordingSession(32, 32, 1, 60, 48000)) {
            SwingUtilities.invokeAndWait(() -> {
                window.button.addPropertyChangeListener("enabled", event -> {
                    if (window.button.isEnabled()) {
                        finished.countDown();
                    }
                });
                window.controls.start(() -> session, recording -> {
                    throw new IllegalStateException("Could not attach capture");
                });
            });

            assertTrue("Recording worker did not finish", finished.await(10, TimeUnit.SECONDS));
            assertFalse(session.captureVideo(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)));
            SwingUtilities.invokeAndWait(() -> {
                assertSame(window.recordIcon, window.button.getIcon());
                assertEquals("Start video recording", window.button.getToolTipText());
            });
        }
        verify(dialogs);
    }

    @Test
    public void failedSaveReportsErrorAndKeepsSaveDirectory() throws Exception {
        Path target = folder.newFolder().toPath().resolve("capture.mp4");
        expect(chooseFile(INITIAL_DIRECTORY)).andReturn(Optional.of(target));
        dialogs.showError("Could not save recording. Please see log file for details.", "Recording");
        expect(chooseFile(INITIAL_DIRECTORY)).andReturn(Optional.empty());
        replay(dialogs);

        WindowControls window = new WindowControls();
        window.finish(true, false);
        assertFalse(Files.exists(target));
        window.finish(true, true);

        verify(dialogs);
    }

    private Optional<Path> chooseFile(Path directory) {
        return dialogs.chooseFile("Save recording", "Save", directory, true, MP4_FILES);
    }

    private final class WindowControls {
        private final Icon recordIcon = new ImageIcon();
        private final Icon stopIcon = new ImageIcon();
        private final JButton button = new JButton(recordIcon);
        private final RecordingControls controls = new RecordingControls(dialogs, button, recordIcon, stopIcon);

        private void finish(boolean saveToFile, boolean captureFrame) throws Exception {
            CountDownLatch started = new CountDownLatch(1);
            AtomicReference<RecordingSession> recording = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> controls.start(() -> {
                assertFalse(SwingUtilities.isEventDispatchThread());
                return new RecordingSession(32, 32, 1, 60, 48000);
            }, session -> {
                assertTrue(SwingUtilities.isEventDispatchThread());
                recording.set(session);
                started.countDown();
            }));
            assertTrue("Recording did not start", started.await(10, TimeUnit.SECONDS));
            BufferedImage frame = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
            try (RecordingSession session = recording.get()) {
                if (captureFrame) {
                    assertTrue(session.captureVideo(frame));
                }
                CountDownLatch finished = new CountDownLatch(1);
                PropertyChangeListener onEnabled = event -> {
                    if (button.isEnabled()) {
                        finished.countDown();
                    }
                };
                SwingUtilities.invokeAndWait(() -> {
                    button.addPropertyChangeListener("enabled", onEnabled);
                    assertSame(stopIcon, button.getIcon());
                    assertEquals("Stop recording and save video", button.getToolTipText());
                    controls.stop(session, saveToFile);
                    assertFalse(button.isEnabled());
                    assertEquals("Saving video...", button.getToolTipText());
                });
                assertTrue("Recording worker did not finish", finished.await(10, TimeUnit.SECONDS));
                SwingUtilities.invokeAndWait(() -> {
                    button.removePropertyChangeListener("enabled", onEnabled);
                    assertTrue(button.isEnabled());
                    assertSame(recordIcon, button.getIcon());
                    assertEquals("Start video recording", button.getToolTipText());
                });
                assertFalse(session.captureVideo(frame));
            }
        }
    }
}
