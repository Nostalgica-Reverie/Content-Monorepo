package net.nostalgica.reveritas.vulkan.window;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDL_MouseButtonEvent;
import org.lwjgl.sdl.SDL_MouseMotionEvent;
import org.lwjgl.sdl.SDL_MouseWheelEvent;
import org.lwjgl.sdl.SDL_Surface;
import org.lwjgl.system.MemoryUtil;

public final class SdlMouse {
    public static final int BUTTONS = 16;
    private static final int EVENT_BYTES = 22;
    private static final int WHEEL_STEP = 120;

    boolean inside;

    private final byte[] down = new byte[BUTTONS];
    private final EventBytes events = new EventBytes(EVENT_BYTES);
    private final SdlKeyboard keyboard;
    private long window;
    private int height;
    private float density = 1;
    private boolean grabbed;
    private boolean warping;
    private int x, y;
    private float restX, restY, restWheel;
    private int movedX, movedY, turned;

    SdlMouse(SdlKeyboard keyboard) {
        this.keyboard = keyboard;
    }

    void attach(long window) {
        this.window = window;
        if (grabbed) SDLMouse.SDL_SetWindowRelativeMouseMode(window, true);
    }

    void detach() {
        window = 0;
        inside = false;
        reset();
    }

    void resize(int height, float density) {
        this.height = height;
        this.density = density > 0 ? density : 1;
    }

    void motion(SDL_MouseMotionEvent event) {
        if (!grabbed) {
            x = Math.round(event.x() * density);
            y = height - 1 - Math.round(event.y() * density);
            put(-1, false, x, y, 0, event.timestamp());
            return;
        }
        restX += event.xrel();
        restY -= event.yrel();
        int stepX = (int) restX, stepY = (int) restY;
        if (stepX == 0 && stepY == 0) return;
        restX -= stepX;
        restY -= stepY;
        movedX += stepX;
        movedY += stepY;
        put(-1, false, stepX, stepY, 0, event.timestamp());
    }

    void button(SDL_MouseButtonEvent event) {
        int button = event.button() & 0xFF;
        if (button == SDLMouse.SDL_BUTTON_RIGHT) button = 1;
        else if (button == SDLMouse.SDL_BUTTON_MIDDLE) button = 2;
        else button--;
        if (button >= 0 && button < BUTTONS) press(button, event.down(), event.timestamp());
    }

    private void press(int button, boolean state, long time) {
        down[button] = (byte) (state ? 1 : 0);
        put(button, state, grabbed ? 0 : x, grabbed ? 0 : y, 0, time);
    }

    void wheel(SDL_MouseWheelEvent event) {
        restWheel += event.y() * WHEEL_STEP;
        int step = (int) restWheel;
        if (step == 0) return;
        restWheel -= step;
        turned += step;
        put(-1, false, grabbed ? 0 : x, grabbed ? 0 : y, step, event.timestamp());
    }

    private void put(int button, boolean state, int x, int y, int wheel, long time) {
        ByteBuffer next = events.next();
        if (next != null) next.put((byte) button).put((byte) (state ? 1 : 0)).putInt(x).putInt(y).putInt(wheel).putLong(time);
    }

    void releaseAll() {
        for (int button = 0; button < BUTTONS; button++) if (down[button] != 0) press(button, false, 0);
    }

    public void reset() {
        Arrays.fill(down, (byte) 0);
        clearMotion();
    }

    private void clearMotion() {
        events.clear();
        restX = restY = restWheel = 0;
        movedX = movedY = turned = 0;
    }

    public void grab(boolean grabbed) {
        if (this.grabbed == grabbed) return;
        this.grabbed = grabbed;
        clearMotion();
        keyboard.typing(!grabbed);
        if (window == 0) return;
        SDLMouse.SDL_SetWindowRelativeMouseMode(window, grabbed);
        if (!grabbed && warping) warp();
        warping = false;
    }

    public void moveTo(int x, int y) {
        this.x = x;
        this.y = y;
        warping = true;
        if (!grabbed) warp();
    }

    private void warp() {
        warping = false;
        if (window != 0) SDLMouse.SDL_WarpMouseInWindow(window, x / density, (height - 1 - y) / density);
    }

    public void poll(IntBuffer moved, ByteBuffer buttons) {
        moved.put(0, grabbed ? movedX : x).put(1, grabbed ? movedY : y).put(2, turned);
        movedX = movedY = turned = 0;
        int position = buttons.position();
        buttons.put(down, 0, Math.min(BUTTONS, buttons.remaining()));
        buttons.position(position);
    }

    public void read(ByteBuffer target) {
        events.copyTo(target);
    }

    public boolean inside() {
        return inside;
    }

    public static long createCursor(int width, int height, int hotX, int hotY, IntBuffer colors) {
        ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
        try {
            pixels.asIntBuffer().put((IntBuffer) colors.duplicate().limit(colors.position() + width * height));
            SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(width, height, SDLPixels.SDL_PIXELFORMAT_ARGB8888, pixels, width * 4);
            SdlWindow.check(surface != null, "read the cursor");
            long cursor = SDLMouse.SDL_CreateColorCursor(surface, hotX, hotY);
            SDLSurface.SDL_DestroySurface(surface);
            SdlWindow.check(cursor != 0, "create the cursor");
            return cursor;
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    public static void useCursor(long cursor) {
        SDLMouse.SDL_SetCursor(cursor != 0 ? cursor : SDLMouse.SDL_GetDefaultCursor());
    }

    public static void destroyCursor(long cursor) {
        SDLMouse.SDL_DestroyCursor(cursor);
    }
}
