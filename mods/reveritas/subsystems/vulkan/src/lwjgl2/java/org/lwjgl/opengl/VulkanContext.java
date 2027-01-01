package org.lwjgl.opengl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.util.concurrent.locks.LockSupport;
import org.lwjgl.LWJGLException;
import org.lwjgl.LWJGLUtil;
import net.nostalgica.reveritas.vulkan.VulkanInstaller;
import net.nostalgica.reveritas.vulkan.gl.GlFramebuffers;
import net.nostalgica.reveritas.vulkan.relay.Relay;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Swapchain;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import net.nostalgica.reveritas.vulkan.vk.WindowSurface;

final class VulkanContext implements ContextImplementation {
    private static final int PROVEN_FRAMES = 300;
    private static final long HIDDEN_FRAME_NANOS = 16_000_000;

    private Thread owner;
    private boolean started, released;
    private int width, height;
    private int frames;

    @Override
    public ByteBuffer create(PeerInfo peer, IntBuffer attributes, ByteBuffer shared) throws LWJGLException {
        if (shared != null || started) throw new LWJGLException("Only one context is available on Vulkan");
        try {
            Vk.windowSurface = surface(Display.getImplementation());
            Vk.init(1);
            resized();
            GlFramebuffers.resizeDefault(width, height);
        } catch (RuntimeException | LinkageError e) {
            throw new LWJGLException("Vulkan could not start: " + e, e);
        }
        started = true;
        VulkanInstaller.startThread();
        return ByteBuffer.allocateDirect(8);
    }

    private static WindowSurface surface(DisplayImplementation display) {
        if (display instanceof SdlDisplay) return ((SdlDisplay) display).window;
        return LWJGLUtil.getPlatform() == LWJGLUtil.PLATFORM_WINDOWS ? new WindowsSurface((WindowsDisplay) display) : new LinuxSurface();
    }

    private boolean resized() {
        int newWidth = Math.max(1, Display.getWidth()), newHeight = Math.max(1, Display.getHeight());
        if (newWidth == width && newHeight == height) return false;
        width = newWidth;
        height = newHeight;
        return true;
    }

    @Override
    public void swapBuffers() {
        if (released) {
            Relay.drain();
            Vk.attachWindow();
            released = false;
        }
        boolean hidden = !Display.isVisible(), resized = resized();
        int newWidth = width, newHeight = height;
        Relay.present(() -> present(hidden, resized, newWidth, newHeight));
        if (hidden) LockSupport.parkNanos(HIDDEN_FRAME_NANOS);
        if (++frames == PROVEN_FRAMES) startedWell();
    }

    private static void present(boolean hidden, boolean resized, int width, int height) {
        Swapchain.minimized = hidden;
        Frames.present();
        if (!resized) return;
        GlFramebuffers.resizeDefault(width, height);
        Swapchain.resized();
    }

    private static void startedWell() {
        if (Vk.cacheDirectory == null) return;
        try {
            Files.deleteIfExists(Vk.cacheDirectory.resolve("starting"));
        } catch (IOException e) {
            Vk.LOGGER.warn("Could not remove the start marker", e);
        }
    }

    @Override
    public void setSwapInterval(int interval) {
        Relay.post(() -> Swapchain.vsync = interval != 0);
    }

    @Override
    public void makeCurrent(PeerInfo peer, ByteBuffer handle) {
        owner = Thread.currentThread();
    }

    @Override
    public void releaseCurrentContext() {
        if (owner == Thread.currentThread()) owner = null;
    }

    @Override
    public boolean isCurrent(ByteBuffer handle) {
        return owner == Thread.currentThread();
    }

    /** LWJGL 2 replaces its window when fullscreen changes, and calls this before the old one goes away. */
    @Override
    public void releaseDrawable(ByteBuffer handle) {
        if (!started) return;
        Relay.drain();
        if (Frames.hung) return;
        Vk.releaseWindow();
        released = true;
    }

    @Override
    public void update(ByteBuffer handle) {
    }

    @Override
    public void destroy(PeerInfo peer, ByteBuffer handle) {
        startedWell();
        Relay.stop();
        // An endless wait here would keep a crash report from being written.
        if (!Frames.hung) Vk.closeWindow();
    }
}
