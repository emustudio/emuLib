/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.audio;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class WavRecorderTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void recordedSamplesCanBeReadBack() throws Exception {
        Path file = folder.getRoot().toPath().resolve("recorded.wav");
        byte[] samples = new byte[200_000];
        new Random(1).nextBytes(samples);

        try (WavRecorder recorder = new WavRecorder(file, 44100, 2)) {
            byte[] batch = new byte[4096];
            for (int offset = 0; offset < samples.length; offset += batch.length) {
                int length = Math.min(batch.length, samples.length - offset);
                System.arraycopy(samples, offset, batch, 0, length);
                recorder.accept(batch, length);
                Arrays.fill(batch, (byte) 0);
            }
            assertNull(recorder.getFailure());
        }

        try (AudioInputStream input = AudioSystem.getAudioInputStream(file.toFile())) {
            AudioFormat format = input.getFormat();
            assertEquals(AudioFormat.Encoding.PCM_SIGNED, format.getEncoding());
            assertEquals(44100, format.getSampleRate(), 0);
            assertEquals(16, format.getSampleSizeInBits());
            assertEquals(2, format.getChannels());
            assertFalse(format.isBigEndian());
            assertEquals(samples.length / 4, input.getFrameLength());
            assertArrayEquals(samples, input.readAllBytes());
        }
    }

    @Test
    public void emptyRecordingIsValid() throws Exception {
        Path file = folder.getRoot().toPath().resolve("empty.wav");
        new WavRecorder(file, 8000, 1).close();
        try (AudioInputStream input = AudioSystem.getAudioInputStream(file.toFile())) {
            assertEquals(0, input.getFrameLength());
        }
    }

    @Test
    public void samplesAfterCloseAreDiscarded() throws Exception {
        Path file = folder.getRoot().toPath().resolve("closed.wav");
        WavRecorder recorder = new WavRecorder(file, 8000, 1);
        recorder.accept(new byte[4], 4);
        recorder.close();
        recorder.accept(new byte[4], 4);
        recorder.close();
        try (AudioInputStream input = AudioSystem.getAudioInputStream(file.toFile())) {
            assertEquals(2, input.getFrameLength());
        }
    }

    @Test
    public void rejectsInvalidArguments() throws Exception {
        Path file = folder.getRoot().toPath().resolve("invalid.wav");
        assertThrows(IllegalArgumentException.class, () -> new WavRecorder(file, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WavRecorder(file, 8000, 0));
        assertThrows(IllegalArgumentException.class, () -> new WavRecorder(file, 8000, 32768));
        assertThrows(IllegalArgumentException.class, () -> new WavRecorder(file, 1 << 30, 2));
        assertFalse(java.nio.file.Files.exists(file));
        assertThrows(IOException.class, () -> new WavRecorder(folder.getRoot().toPath(), 8000, 1));
        try (WavRecorder recorder = new WavRecorder(file, 8000, 2)) {
            assertThrows(IllegalArgumentException.class, () -> recorder.accept(new byte[8], 6));
            assertThrows(IllegalArgumentException.class, () -> recorder.accept(new byte[4], 8));
            assertThrows(IllegalArgumentException.class, () -> recorder.accept(new byte[4], -4));
        }
    }

    @Test
    public void headerDeclaresOnlyWrittenFrames() throws Exception {
        Path file = folder.getRoot().toPath().resolve("incomplete.wav");
        byte[] samples = new byte[128 * 1024];
        WavRecorder recorder = new WavRecorder(file, 8000, 2);
        recorder.accept(samples, samples.length);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
            channel.truncate(44 + 1003); // as if the disk was full
        }
        recorder.close();
        try (AudioInputStream input = AudioSystem.getAudioInputStream(file.toFile())) {
            assertEquals(250, input.getFrameLength());
        }
    }

    @Test
    public void failureIsReportedOnClose() throws Exception {
        Path file = folder.newFolder("removed").toPath().resolve("recorded.wav");
        WavRecorder recorder = new WavRecorder(file, 8000, 1);
        java.nio.file.Files.delete(file);
        java.nio.file.Files.delete(file.getParent());
        assertThrows(UncheckedIOException.class, recorder::close);
        assertNotNull(recorder.getFailure());
        recorder.close();
    }
}
