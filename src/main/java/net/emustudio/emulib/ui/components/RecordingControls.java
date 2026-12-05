/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.ui.components;

import net.emustudio.emulib.application.ui.Dialogs;
import net.emustudio.emulib.io.FileType;
import net.emustudio.emulib.recording.RecordingSession;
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

    public RecordingControls(Dialogs dialogs, AbstractButton button, Icon recordIcon, Icon stopIcon) {
        this.dialogs = dialogs;
        this.button = button;
        this.recordIcon = recordIcon;
        this.stopIcon = stopIcon;
    }

    /**
     * Updates the button after capture starts on the Swing event dispatch thread.
     */
    public void recordingStarted() {
        button.setIcon(stopIcon);
        button.setToolTipText("Stop recording and save video");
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
                button.setIcon(recordIcon);
                button.setToolTipText("Start video recording");
                button.setEnabled(true);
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
}
