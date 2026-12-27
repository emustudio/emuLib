/* SPDX-FileCopyrightText: 2006-2026 Peter Jakubčo
   SPDX-License-Identifier: GPL-3.0-or-later */
package net.emustudio.emulib.io.recording;

import net.jcip.annotations.ThreadSafe;
import org.jcodec.api.SequenceEncoder;
import org.jcodec.common.AudioFormat;
import org.jcodec.common.DemuxerTrackMeta;
import org.jcodec.common.io.FileChannelWrapper;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Rational;
import org.jcodec.containers.mp4.MP4Packet;
import org.jcodec.containers.mp4.demuxer.MP4Demuxer;
import org.jcodec.containers.mp4.demuxer.MP4DemuxerTrack;
import org.jcodec.containers.mp4.muxer.CodecMP4MuxerTrack;
import org.jcodec.containers.mp4.muxer.MP4Muxer;
import org.jcodec.containers.mp4.muxer.PCMMP4MuxerTrack;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Thread-safe, one-time MP4 recording of video (H.264) and audio (PCM).
 *
 * <p>Video frames and audio arrive independently. Inputs are copied before returning, so producers may reuse their
 * buffers. Video is encoded on a dedicated worker into a temporary file; audio is stored compressed in another
 * temporary file and muxed in on {@link #stop(Path)}. Capture never waits for the worker: exceeding the queue, which
 * is limited in length and in memory, fails the session instead of slowing emulation. Check {@link #getFailure()} when
 * capture returns false.
 *
 * <p>Audio is signed 16-bit little-endian stereo PCM at the configured sample rate. Producers own frame pacing,
 * synthesis and mixing.
 *
 * <p>{@link #stop(Path)} and {@link #close()} wait for the worker and file I/O. Call them off the UI thread.
 */
@ThreadSafe
public final class RecordingSession implements AutoCloseable {
    static final String TEMP_FILE_PREFIX = "emustudio-recording-";
    private static final int QUEUE_CAPACITY = 256;
    private static final int AUDIO_FRAME_SIZE = 2 * Short.BYTES;
    private static final int COMPRESSION_BUFFER_SIZE = 64 * 1024;
    private static final Task STOP = () -> { };

    interface Task {
        void run() throws IOException;
    }

    final BlockingQueue<Task> queue = new LinkedBlockingQueue<>(QUEUE_CAPACITY);
    final Path videoFile;
    final Path audioFile;
    private final FileChannelWrapper videoChannel;
    private final SequenceEncoder encoder;
    private final OutputStream audioOutput;
    private final Thread worker;
    private final Object stopLock = new Object();
    private final int width;
    private final int height;
    private final int audioSampleRate;
    private final long maxQueuedBytes;
    private final AtomicLong queuedBytes = new AtomicLong();
    private long videoFrames; // owned by worker
    private long audioBytes; // owned by worker
    private boolean stopped; // guarded by this
    private volatile IOException failure;

    /**
     * Starts a recording. Dimensions must be positive and even for H.264.
     *
     * @param width           video width in pixels
     * @param height          video height in pixels
     * @param videoScale      frame-rate denominator
     * @param videoRate       frame-rate numerator; fps = videoRate / videoScale
     * @param audioSampleRate stereo PCM frames per second
     * @throws IOException              if temporary recording files cannot be created
     * @throws IllegalArgumentException if dimensions, frame rate or sample rate are invalid
     */
    public RecordingSession(int width, int height, int videoScale, int videoRate, int audioSampleRate) throws IOException {
        this(width, height, videoScale, videoRate, audioSampleRate, Runtime.getRuntime().maxMemory() / 4);
    }

    RecordingSession(int width, int height, int videoScale, int videoRate, int audioSampleRate,
                     long maxQueuedBytes) throws IOException {
        if (width <= 0 || height <= 0 || (width & 1) != 0 || (height & 1) != 0) {
            throw new IllegalArgumentException("Recording dimensions must be positive and even");
        }
        if (videoScale <= 0 || videoRate <= 0 || audioSampleRate <= 0) {
            throw new IllegalArgumentException("Video timing and audio sample rate must be > 0");
        }
        this.width = width;
        this.height = height;
        this.audioSampleRate = audioSampleRate;
        this.maxQueuedBytes = maxQueuedBytes;
        this.videoFile = Files.createTempFile(TEMP_FILE_PREFIX, ".mp4");
        Path audio = null;
        FileChannelWrapper channel = null;
        try {
            channel = NIOUtils.writableChannel(videoFile.toFile());
            this.encoder = SequenceEncoder.createWithFps(channel, Rational.R(videoRate, videoScale));
            audio = Files.createTempFile(TEMP_FILE_PREFIX, ".pcm.gz");
            this.audioOutput = new GZIPOutputStream(new BufferedOutputStream(Files.newOutputStream(audio)), COMPRESSION_BUFFER_SIZE);
        } catch (IOException | RuntimeException e) {
            NIOUtils.closeQuietly(channel);
            Files.deleteIfExists(videoFile);
            if (audio != null) Files.deleteIfExists(audio);
            throw e;
        }
        this.audioFile = audio;
        this.videoChannel = channel;
        worker = new Thread(this::drainQueue, "emuStudio-recording");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Captures one video frame.
     *
     * @param pixels pixels of the frame, row by row from the top left corner, each as {@code 0xRRGGBB}; the highest
     *               byte is ignored. The array may be reused after this call.
     * @return false if the session is stopped or failed. A wrong number of pixels fails the session.
     * @throws NullPointerException if an active producer passes null
     */
    public synchronized boolean captureVideo(int[] pixels) {
        if (!canCapture()) return false;
        if (Objects.requireNonNull(pixels).length != width * height) {
            return fail(new IOException("Recording frame must have " + width + "x" + height + " pixels, but has "
                    + pixels.length + " in total"));
        }
        int[] copy = pixels.clone();
        return enqueue((long) copy.length * Integer.BYTES, () -> {
            encoder.encodeNativeFrame(toPicture(copy));
            videoFrames++;
        });
    }

    /**
     * Captures the first length bytes of PCM audio. Empty chunks are ignored.
     *
     * @param pcmSamples PCM buffer, which may be reused after this call
     * @param length     number of bytes, containing only whole stereo PCM frames
     * @return false if the session is stopped or failed
     * @throws NullPointerException      if an active producer passes a null buffer
     * @throws IndexOutOfBoundsException if length is outside the buffer
     */
    public synchronized boolean captureAudio(byte[] pcmSamples, int length) {
        if (!canCapture()) return false;
        Objects.checkFromIndexSize(0, length, Objects.requireNonNull(pcmSamples).length);
        if (length % AUDIO_FRAME_SIZE != 0) {
            return fail(new IOException("Recording audio contains an incomplete PCM frame"));
        }
        if (length == 0) return true;
        byte[] copy = Arrays.copyOf(pcmSamples, length);
        return enqueue(copy.length, () -> {
            audioOutput.write(copy);
            audioBytes += copy.length;
        });
    }

    /**
     * @return the capture failure, or null while healthy. Safe to poll from producer/UI threads.
     */
    public IOException getFailure() {
        return failure;
    }

    /**
     * Stops accepting capture and saves MP4 to target, or discards the recording when target is null.
     * Saving drains accepted captures; discarding drops pending captures. Repeated calls do nothing.
     * Temporary files are always deleted; an existing target is kept if export fails.
     *
     * @param target destination MP4 (parent directories are created), or null to discard
     * @throws IOException if capture or export failed, the recording has no frames, or stopping was interrupted
     */
    public void stop(Path target) throws IOException {
        synchronized (stopLock) {
            synchronized (this) {
                if (stopped) return;
                stopped = true;
                if (target == null || failure != null) queue.clear();
            }
            try {
                queue.put(STOP);
                worker.join();
            } catch (InterruptedException e) {
                queue.clear();
                worker.interrupt();
                joinUninterruptibly(worker);
                closeFiles(false);
                deleteQuietly(videoFile, audioFile);
                Thread.currentThread().interrupt();
                throw failure = new IOException("Interrupted while stopping recording", e);
            }
            try {
                closeFiles(target != null);
                if (target != null) {
                    if (failure != null) throw failure;
                    export(target);
                }
            } finally {
                deleteQuietly(videoFile, audioFile);
            }
        }
    }

    /**
     * Discards this recording and releases its files. Blocks until the worker stops.
     */
    @Override
    public void close() throws IOException {
        stop(null);
    }

    private Picture toPicture(int[] pixels) {
        Picture picture = Picture.create(width, height, ColorSpace.RGB);
        byte[] rgb = picture.getPlaneData(0);
        int i = 0;
        for (int pixel : pixels) {
            // jcodec stores components as signed bytes with zero in the middle of the range
            rgb[i++] = (byte) ((pixel >> 16 & 0xFF) - 128);
            rgb[i++] = (byte) ((pixel >> 8 & 0xFF) - 128);
            rgb[i++] = (byte) ((pixel & 0xFF) - 128);
        }
        return picture;
    }

    private boolean canCapture() {
        return !stopped && failure == null;
    }

    private boolean fail(IOException e) {
        failure = e;
        return false;
    }

    private boolean enqueue(long bytes, Task task) {
        long waiting = queuedBytes.get();
        boolean fits = waiting == 0 || waiting + bytes <= maxQueuedBytes;
        if (fits) {
            queuedBytes.addAndGet(bytes);
            fits = queue.offer(() -> {
                try {
                    task.run();
                } finally {
                    queuedBytes.addAndGet(-bytes);
                }
            });
        }
        return fits || fail(new IOException("Recording encoder could not keep up with capture"));
    }

    private void drainQueue() {
        try {
            Task task;
            while ((task = queue.take()) != STOP) {
                if (failure == null) {
                    try {
                        task.run();
                    } catch (Throwable e) { // the worker must live until STOP, even after OutOfMemoryError
                        failure = new IOException("Could not record video or audio", e);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void closeFiles(boolean finish) {
        try {
            if (finish && failure == null && videoFrames > 0) encoder.finish();
            videoChannel.close();
            audioOutput.close();
        } catch (IOException | RuntimeException e) {
            failure = new IOException("Could not finalize recording", e);
            NIOUtils.closeQuietly(videoChannel);
            NIOUtils.closeQuietly(audioOutput);
        }
    }

    private void export(Path target) throws IOException {
        if (videoFrames == 0) throw new IOException("Recording contains no video frames");
        Path directory = target.toAbsolutePath().getParent();
        if (directory == null) throw new IOException("Recording target is not a file: " + target);
        if (!Files.isDirectory(directory)) Files.createDirectories(directory);
        // The move is atomic only from the same file system. Other moves delete an existing target first, and lose it
        // if they fail.
        Path output = Files.createTempFile(directory, TEMP_FILE_PREFIX, ".mp4");
        try {
            if (audioBytes == 0) {
                Files.copy(videoFile, output, StandardCopyOption.REPLACE_EXISTING);
            } else {
                muxAudio(output);
            }
            try {
                Files.move(output, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(output, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private void muxAudio(Path output) throws IOException {
        try (FileChannelWrapper input = NIOUtils.readableChannel(videoFile.toFile());
             MP4Demuxer demuxer = MP4Demuxer.createMP4Demuxer(input);
             FileChannelWrapper outputChannel = NIOUtils.writableChannel(output.toFile());
             InputStream audio = new GZIPInputStream(new BufferedInputStream(Files.newInputStream(audioFile)), COMPRESSION_BUFFER_SIZE)) {
            MP4DemuxerTrack sourceTrack = (MP4DemuxerTrack) demuxer.getVideoTrack();
            DemuxerTrackMeta meta = (sourceTrack == null) ? null : sourceTrack.getMeta();
            if (meta == null || meta.getCodec() == null) throw new IOException("Encoded recording has no usable video track");

            MP4Muxer muxer = MP4Muxer.createMP4MuxerToChannel(outputChannel);
            CodecMP4MuxerTrack videoTrack = (CodecMP4MuxerTrack) muxer.addVideoTrack(meta.getCodec(), meta.getVideoCodecMeta());
            MP4Packet packet;
            while ((packet = sourceTrack.nextFrame()) != null) {
                videoTrack.addFrame(packet);
            }
            PCMMP4MuxerTrack audioTrack = muxer.addPCMAudioTrack(new AudioFormat(audioSampleRate, Short.SIZE, 2, true, false));
            // chunks are whole PCM frames, because the buffer size is a multiple of the frame size
            byte[] chunk = new byte[AUDIO_FRAME_SIZE * 4096];
            int read;
            while ((read = audio.readNBytes(chunk, 0, chunk.length)) > 0) {
                audioTrack.addSamples(ByteBuffer.wrap(Arrays.copyOf(chunk, read)));
            }
            muxer.finish();
        }
    }

    private static void joinUninterruptibly(Thread thread) {
        while (true) {
            try {
                thread.join();
                return;
            } catch (InterruptedException ignored) {
                // the caller's interrupt is restored after cleanup
            }
        }
    }

    private static void deleteQuietly(Path... files) {
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // best effort; temporary directory is cleaned by the system
            }
        }
    }
}
