package org.lwjgl.opengl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import org.lwjgl.LWJGLException;
import org.lwjgl.LWJGLUtil;
import net.nostalgica.reveritas.vulkan.gl.GlFramebuffers;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Swapchain;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Stands in for the OpenGL context of LWJGL 2's window. */
final class VulkanContext implements ContextImplementation {
    /** A driver that survives this many frames is not going to fail at the start. */
    private static final int PROVEN_FRAMES = 300;

    private Thread owner;
    private boolean started;
    private int width, height;
    private int frames;

    @Override
    public ByteBuffer create(PeerInfo peer, IntBuffer attributes, ByteBuffer shared) throws LWJGLException {
        if (shared != null || started) throw new LWJGLException("Only one context is available on Vulkan");
        try {
            Vk.windowSurface = LWJGLUtil.getPlatform() == LWJGLUtil.PLATFORM_WINDOWS
                    ? new WindowsSurface((WindowsDisplay) Display.getImplementation()) : new LinuxSurface(LinuxDisplay.getWindow());
            Vk.init(1);
            resize();
        } catch (RuntimeException | LinkageError e) {
            throw new LWJGLException("Vulkan could not start: " + e, e);
        }
        started = true;
        return ByteBuffer.allocateDirect(8);
    }

    private boolean resize() {
        int newWidth = Math.max(1, Display.getWidth()), newHeight = Math.max(1, Display.getHeight());
        if (newWidth == width && newHeight == height) return false;
        width = newWidth;
        height = newHeight;
        GlFramebuffers.resizeDefault(width, height);
        Swapchain.refreshRate = Display.getDesktopDisplayMode().getFrequency();
        return true;
    }

    @Override
    public void swapBuffers() {
        Swapchain.minimized = !Display.isVisible();
        Frames.present();
        if (++frames == PROVEN_FRAMES) startedWell();
        if (resize()) Swapchain.resized();
    }

    /** Removes the marker that makes the next launch go back to OpenGL. */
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
        Swapchain.vsync = interval != 0;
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

    @Override
    public void releaseDrawable(ByteBuffer handle) {
    }

    @Override
    public void update(ByteBuffer handle) {
    }

    @Override
    public void destroy(PeerInfo peer, ByteBuffer handle) {
        startedWell();
        // An endless wait here would keep a crash report from being written.
        if (!Frames.hung) Vk.closeWindow();
    }
}
