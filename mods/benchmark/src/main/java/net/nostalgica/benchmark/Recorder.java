package net.nostalgica.benchmark;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

final class Recorder {
    private static final int FPS = 60;
    private static final int BUFFERS = 3;
    private static final byte[] END = new byte[0];

    private final int width;
    private final int height;
    private final int size;
    private final int[] buffers = new int[BUFFERS];
    private final BlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(30);
    private final Process ffmpeg;
    private final Thread writer = new Thread(this::write, "Benchmark recorder");
    private int captured;
    private long start;
    private long written;

    Recorder(String file, int width, int height) {
        this.width = width;
        this.height = height;
        this.size = width * height * 4;
        for (int i = 0; i < BUFFERS; i++) {
            buffers[i] = GL15.glGenBuffers();
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[i]);
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, size, GL15.GL_STREAM_READ);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        ProcessBuilder builder = new ProcessBuilder(
            "ffmpeg", "-y", "-loglevel", "error",
            "-f", "rawvideo", "-pix_fmt", "bgra", "-s", width + "x" + height, "-r", String.valueOf(FPS), "-i", "-",
            "-vf", "vflip", "-c:v", "libx264", "-preset", "ultrafast", "-qp", "14", "-threads", "4", "-pix_fmt", "yuv420p", file
        ).redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT);
        // Prism's library path is meant for the game and can break ffmpeg.
        builder.environment().remove("LD_LIBRARY_PATH");
        try {
            ffmpeg = builder.start();
        } catch (IOException e) {
            throw new RuntimeException("ffmpeg is needed on the PATH to record", e);
        }
        writer.start();
    }

    void frame() {
        long now = System.nanoTime();
        if (start == 0) start = now;
        long due = (now - start) * FPS / 1_000_000_000L + 1;
        if (due <= written) return;
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[captured++ % BUFFERS]);
        GL11.glReadPixels(0, 0, width, height, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, 0L);
        if (captured >= BUFFERS) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[captured % BUFFERS]);
            ByteBuffer mapped = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY, size, null);
            byte[] pixels = new byte[size];
            mapped.get(pixels);
            GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
            for (; written < due; written++) enqueue(pixels);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
    }

    void close() {
        enqueue(END);
        try {
            writer.join();
            ffmpeg.waitFor();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        for (int buffer : buffers) GL15.glDeleteBuffers(buffer);
    }

    private void enqueue(byte[] pixels) {
        try {
            queue.put(pixels);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    private void write() {
        boolean open = true;
        try (OutputStream out = ffmpeg.getOutputStream()) {
            for (byte[] pixels = queue.take(); pixels != END; pixels = queue.take()) {
                if (!open) continue;
                try {
                    out.write(pixels);
                } catch (IOException e) {
                    open = false;
                    Benchmark.log("recording stopped: " + e);
                }
            }
        } catch (IOException | InterruptedException e) {
            Benchmark.log("recording stopped: " + e);
        }
    }
}
