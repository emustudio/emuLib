/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import net.emustudio.emulib.application.ui.Dialogs;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.io.recording.RecordingSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.concurrent.NotThreadSafe;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/**
 * Manages the recording button and save dialog for one display window.
 */
@NotThreadSafe
public final class RecordingControls {
    private static final Logger LOGGER = LoggerFactory.getLogger(RecordingControls.class);
    private static final FileType MP4_FILE = new FileType("MP4 video", "mp4");

    private final Dialogs dialogs;
    private final AbstractButton button;
    private final Icon recordIcon;
    private final Icon stopIcon;
    private Path lastRecordingDirectory = Path.of(System.getProperty("user.dir"));
    private boolean discardPendingStart;

    public RecordingControls(Dialogs dialogs, AbstractButton button, Icon recordIcon, Icon stopIcon) {
        this.dialogs = dialogs;
        this.button = button;
        this.recordIcon = recordIcon;
        this.stopIcon = stopIcon;
    }

    @FunctionalInterface
    public interface SessionFactory {
        RecordingSession create() throws IOException;
    }

    /**
     * Starts creating a recording in the background. Call on the Swing event dispatch thread.
     * The factory runs on a worker and the callback attaches capture on the event dispatch thread.
     * If the callback throws, the session is discarded in the background.
     */
    public void start(SessionFactory createSession, Consumer<RecordingSession> attach) {
        discardPendingStart = false;
        button.setEnabled(false);
        button.setToolTipText("Starting video recording...");
        new SwingWorker<RecordingSession, Void>() {
            @Override
            protected RecordingSession doInBackground() throws IOException {
                return createSession.create();
            }

            @Override
            protected void done() {
                try {
                    RecordingSession session = get();
                    if (discardPendingStart) {
                        stop(session, false);
                        return;
                    }
                    attachRecording(session, attach);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    resetButton();
                } catch (ExecutionException e) {
                    resetButton();
                    reportStartFailure(e.getCause());
                }
            }
        }.execute();
    }

    private void attachRecording(RecordingSession session, Consumer<RecordingSession> attach) {
        try {
            attach.accept(session);
        } catch (RuntimeException | Error failure) {
            stop(session, false);
            if (failure instanceof Error) {
                throw (Error) failure;
            }
            reportStartFailure(failure);
            return;
        }
        recordingStarted();
        button.setEnabled(true);
    }

    private void reportStartFailure(Throwable failure) {
        LOGGER.error("Could not start recording", failure);
        if (!discardPendingStart) {
            dialogs.showError("Could not start recording. See the log file for details.", "Recording");
        }
    }

    /**
     * Updates the button after capture starts on the Swing event dispatch thread.
     */
    public void recordingStarted() {
        button.setIcon(stopIcon);
        button.setToolTipText("Stop recording and save video");
    }

    /**
     * Discards a session still being created when the window closes. Call on the event dispatch thread.
     */
    public void discardPendingStart() {
        discardPendingStart = true;
    }

    /**
     * Finishes a recording after the caller has detached capture. When requested, prompts for an MP4 destination.
     * Closing without a prompt or canceling the chooser discards the recording.
     */
    public void stop(RecordingSession session, boolean saveToFile) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> stop(session, saveToFile));
            return;
        }

        button.setEnabled(false);
        Optional<Path> target = saveToFile ? dialogs.chooseFile(
                "Save recording", "Save", lastRecordingDirectory, true, List.of(MP4_FILE)
        ) : Optional.empty();
        button.setToolTipText("Saving video...");

        // Draining and muxing can take time, so keep the event dispatch thread free.
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                session.stop(target.orElse(null));
                return null;
            }

            @Override
            protected void done() {
                resetButton();
                try {
                    get();
                    target.map(Path::getParent).ifPresent(parent -> lastRecordingDirectory = parent);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    LOGGER.error("Could not finish recording", e.getCause());
                    if (saveToFile) {
                        dialogs.showError("Could not save recording. Please see log file for details.", "Recording");
                    }
                }
            }
        }.execute();
    }

    private void resetButton() {
        button.setIcon(recordIcon);
        button.setToolTipText("Start video recording");
        button.setEnabled(true);
    }
}
