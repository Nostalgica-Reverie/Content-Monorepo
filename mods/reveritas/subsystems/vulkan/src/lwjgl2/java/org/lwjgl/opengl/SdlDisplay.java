package org.lwjgl.opengl;

import java.awt.Canvas;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import org.lwjgl.LWJGLException;
import org.lwjgl.LWJGLUtil;
import org.lwjgl.input.Cursor;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import net.nostalgica.reveritas.vulkan.window.SdlMouse;
import net.nostalgica.reveritas.vulkan.window.SdlWindow;

final class SdlDisplay implements DisplayImplementation {
    private static final int BITS_PER_PIXEL = 32;
    private static final int LARGEST_CURSOR = 256;

    final SdlWindow window;
    private final DisplayMode desktop;

    private SdlDisplay(SdlWindow window) {
        this.window = window;
        desktop = mode(window.desktopMode());
    }

    static DisplayImplementation open() {
        try {
            return new SdlDisplay(SdlWindow.open());
        } catch (RuntimeException | LinkageError e) {
            Vk.LOGGER.warn("SDL 3 could not start, the window uses LWJGL 2", e);
            return LWJGLUtil.getPlatform() == LWJGLUtil.PLATFORM_WINDOWS ? new WindowsDisplay() : new LinuxDisplay();
        }
    }

    private static DisplayMode mode(int[] mode) {
        return new DisplayMode(mode[0], mode[1], BITS_PER_PIXEL, mode[2]);
    }

    @Override
    public DisplayMode init() {
        return desktop;
    }

    @Override
    public DisplayMode[] getAvailableDisplayModes() {
        int[][] modes = window.modes();
        DisplayMode[] result = new DisplayMode[modes.length];
        for (int i = 0; i < modes.length; i++) result[i] = mode(modes[i]);
        return result.length == 0 ? new DisplayMode[]{desktop} : result;
    }

    @Override
    public void createWindow(DrawableLWJGL drawable, DisplayMode mode, Canvas parent, int x, int y) throws LWJGLException {
        try {
            window.create(mode.getWidth(), mode.getHeight(), mode.getFrequency(), Display.isFullscreen());
        } catch (IllegalStateException e) {
            throw new LWJGLException(e.getMessage(), e);
        }
    }

    @Override
    public void destroyWindow() {
        window.destroy();
    }

    @Override
    public void switchDisplayMode(DisplayMode mode) {
    }

    @Override
    public void resetDisplayMode() {
    }

    @Override
    public void update() {
        window.update();
    }

    @Override
    public void reshape(int x, int y, int width, int height) {
    }

    @Override
    public void setTitle(String title) {
        window.setTitle(title);
    }

    @Override
    public int setIcon(ByteBuffer[] icons) {
        return window.setIcon(icons);
    }

    @Override
    public void setResizable(boolean resizable) {
        window.setResizable(resizable);
    }

    @Override
    public boolean wasResized() {
        return window.takeResized();
    }

    @Override
    public boolean isCloseRequested() {
        return window.takeClosing();
    }

    @Override
    public boolean isVisible() {
        return window.visible();
    }

    @Override
    public boolean isActive() {
        return window.focused();
    }

    @Override
    public boolean isDirty() {
        return true;
    }

    @Override
    public int getWidth() {
        return window.width();
    }

    @Override
    public int getHeight() {
        return window.height();
    }

    @Override
    public int getX() {
        return window.x();
    }

    @Override
    public int getY() {
        return window.y();
    }

    @Override
    public float getPixelScaleFactor() {
        return 1;
    }

    @Override
    public PeerInfo createPeerInfo(PixelFormat format, ContextAttribs attributes) {
        return new SdlPeerInfo();
    }

    @Override
    public String getAdapter() {
        return null;
    }

    @Override
    public String getVersion() {
        return null;
    }

    @Override
    public int getGammaRampLength() {
        return 0;
    }

    @Override
    public void setGammaRamp(FloatBuffer ramp) throws LWJGLException {
        throw new LWJGLException("Gamma is not available");
    }

    @Override
    public int getPbufferCapabilities() {
        return 0;
    }

    @Override
    public boolean isBufferLost(PeerInfo handle) {
        return false;
    }

    @Override
    public PeerInfo createPbuffer(int width, int height, PixelFormat format, ContextAttribs attributes, IntBuffer formatCaps, IntBuffer pbufferCaps) throws LWJGLException {
        throw new LWJGLException("Pbuffers are not available");
    }

    @Override
    public void setPbufferAttrib(PeerInfo handle, int attribute, int value) {
    }

    @Override
    public void bindTexImageToPbuffer(PeerInfo handle, int buffer) {
    }

    @Override
    public void releaseTexImageFromPbuffer(PeerInfo handle, int buffer) {
    }

    @Override
    public boolean hasWheel() {
        return true;
    }

    @Override
    public int getButtonCount() {
        return SdlMouse.BUTTONS;
    }

    @Override
    public void createMouse() {
        window.mouse.reset();
    }

    @Override
    public void destroyMouse() {
        window.mouse.reset();
    }

    @Override
    public void pollMouse(IntBuffer moved, ByteBuffer buttons) {
        window.mouse.poll(moved, buttons);
    }

    @Override
    public void readMouse(ByteBuffer events) {
        window.mouse.read(events);
    }

    @Override
    public void grabMouse(boolean grab) {
        window.mouse.grab(grab);
    }

    @Override
    public void setCursorPosition(int x, int y) {
        window.mouse.moveTo(x, y);
    }

    @Override
    public boolean isInsideWindow() {
        return window.mouse.inside();
    }

    @Override
    public int getNativeCursorCapabilities() {
        return Cursor.CURSOR_ONE_BIT_TRANSPARENCY | Cursor.CURSOR_8_BIT_ALPHA;
    }

    @Override
    public int getMinCursorSize() {
        return 1;
    }

    @Override
    public int getMaxCursorSize() {
        return LARGEST_CURSOR;
    }

    @Override
    public Object createCursor(int width, int height, int hotX, int hotY, int images, IntBuffer colors, IntBuffer delays) {
        return SdlMouse.createCursor(width, height, hotX, hotY, colors);
    }

    @Override
    public void setNativeCursor(Object cursor) {
        SdlMouse.useCursor(cursor == null ? 0 : (Long) cursor);
    }

    @Override
    public void destroyCursor(Object cursor) {
        SdlMouse.destroyCursor((Long) cursor);
    }

    @Override
    public void createKeyboard() {
        window.keyboard.reset();
    }

    @Override
    public void destroyKeyboard() {
        window.keyboard.reset();
    }

    @Override
    public void pollKeyboard(ByteBuffer keys) {
        window.keyboard.poll(keys);
    }

    @Override
    public void readKeyboard(ByteBuffer events) {
        window.keyboard.read(events);
    }
}
