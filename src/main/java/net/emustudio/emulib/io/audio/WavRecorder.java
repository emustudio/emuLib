/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.audio;

import net.jcip.annotations.GuardedBy;
import net.jcip.annotations.ThreadSafe;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Records audio to a WAV file, as signed 16-bit little-endian PCM.
 * <p>
 * It is an {@link AudioSink}, so a producer can record the same samples it plays. {@link #accept(byte[], int)} writes
 * through a memory buffer and never throws an I/O error: the first error ends the recording, and {@link #getFailure()}
 * and {@link #close()} report it.
 * <p>
 * The file is complete only after {@link #close()}, which stores the final length in its header.
 */
@ThreadSafe
public final class WavRecorder implements AudioSink {
    private static final int HEADER_SIZE = 44;
    private static final int BUFFER_SIZE = 64 * 1024;
    private static final long MAX_DATA_SIZE = 0xFFFFFFFFL - HEADER_SIZE; // sizes in the header have 32 bits
    private static final int MAX_FRAME_SIZE = 0xFFFF;
    private static final long MAX_BYTE_RATE = 0xFFFFFFFFL;

    private final Path file;
    private final int sampleRate;
    private final int channels;
    private final int frameSize;
    private final OutputStream output;
    @GuardedBy("this")
    private long dataSize;
    @GuardedBy("this")
    private boolean closed;
    private volatile IOException failure;

    /**
     * Creates the file, replacing an existing one, and starts recording.
     *
     * @param file       WAV file to write
     * @param sampleRate frames per second
     * @param channels   number of interleaved channels
     * @throws IOException              if the file cannot be created
     * @throws IllegalArgumentException if the sample rate is not positive, the number of channels is not 1 to 32767, or
     *                                  the bytes per second do not fit in the 32-bit field of the header
     */
    public WavRecorder(Path file, int sampleRate, int channels) throws IOException {
        long frameSize = (long) channels * Short.BYTES;
        if (sampleRate <= 0 || channels <= 0 || frameSize > MAX_FRAME_SIZE || sampleRate * frameSize > MAX_BYTE_RATE) {
            throw new IllegalArgumentException("Invalid audio format: " + sampleRate + " Hz, " + channels + " channels");
        }
        this.file = Objects.requireNonNull(file);
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.frameSize = (int) frameSize;
        this.output = new BufferedOutputStream(Files.newOutputStream(file), BUFFER_SIZE);
        try {
            output.write(header(0));
        } catch (IOException e) {
            closeQuietly();
            throw e;
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException if the length is outside the buffer, or the last frame is not complete
     */
    @Override
    public synchronized void accept(byte[] pcmSamples, int length) {
        if (length < 0 || length > pcmSamples.length || length % frameSize != 0) {
            throw new IllegalArgumentException("Audio batch must contain complete PCM frames");
        }
        if (closed || failure != null) {
            return;
        }
        if (dataSize + length > MAX_DATA_SIZE) {
            failure = new IOException("WAV file cannot be larger than 4 GB: " + file);
            return;
        }
        try {
            output.write(pcmSamples, 0, length);
            dataSize += length;
        } catch (IOException e) {
            failure = e;
        }
    }

    /**
     * Returns the error which ended the recording.
     *
     * @return the error, or null if there is none
     */
    public IOException getFailure() {
        return failure;
    }

    /**
     * Completes and closes the file. Samples recorded before a failure are kept. Closing repeatedly has no effect.
     *
     * @throws UncheckedIOException if the recording failed, now or before
     */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            output.close();
        } catch (IOException e) {
            recordFailure(e);
        }
        try (RandomAccessFile header = new RandomAccessFile(file.toFile(), "rw")) {
            header.write(header(writtenDataSize(header.length())));
        } catch (IOException e) {
            recordFailure(e);
        }
        if (failure != null) {
            throw new UncheckedIOException("Could not record audio to " + file, failure);
        }
    }

    // After a failure, e.g. on a full disk, the file can have less data than was accepted, or an incomplete frame
    @GuardedBy("this")
    private long writtenDataSize(long fileSize) {
        long size = Math.max(0, Math.min(dataSize, fileSize - HEADER_SIZE));
        return size - size % frameSize;
    }

    private synchronized void recordFailure(IOException e) {
        if (failure == null) {
            failure = e;
        }
    }

    private byte[] header(long dataSize) {
        return ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII))
                .putInt((int) (dataSize + HEADER_SIZE - 8))
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII))
                .putInt(16)              // size of the format chunk
                .putShort((short) 1)     // PCM
                .putShort((short) channels)
                .putInt(sampleRate)
                .putInt((int) ((long) sampleRate * frameSize))
                .putShort((short) frameSize)
                .putShort((short) Short.SIZE)
                .put("data".getBytes(StandardCharsets.US_ASCII))
                .putInt((int) dataSize)
                .array();
    }

    private void closeQuietly() {
        try {
            output.close();
        } catch (IOException ignored) {
            // the original error is more important
        }
    }
}
