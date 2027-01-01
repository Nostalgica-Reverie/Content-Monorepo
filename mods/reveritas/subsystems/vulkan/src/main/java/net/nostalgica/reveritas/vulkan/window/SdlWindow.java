package net.nostalgica.reveritas.vulkan.window;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.LinkedHashSet;
import java.util.Set;
import org.lwjgl.PointerBuffer;
import org.lwjgl.sdl.SDLClipboard;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDLVulkan;
import org.lwjgl.sdl.SDL_DisplayMode;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_Surface;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkInstance;
import net.nostalgica.reveritas.vulkan.vk.Vk;
import net.nostalgica.reveritas.vulkan.vk.WindowSurface;

public final class SdlWindow implements WindowSurface {
    private static final String NAME = "Minecraft 1.12.2";
    private static final long UNSEEN = SDLVideo.SDL_WINDOW_HIDDEN | SDLVideo.SDL_WINDOW_MINIMIZED | SDLVideo.SDL_WINDOW_OCCLUDED;
    private static final int CENTERED = 0x2FFF0000;

    private static SdlWindow current;

    public final SdlKeyboard keyboard = new SdlKeyboard();
    public final SdlMouse mouse = new SdlMouse(keyboard);

    private final SDL_Event event = SDL_Event.calloc();
    private final int primary;
    private long window;
    private int width, height;
    private int x = CENTERED, y = CENTERED;
    private int display;
    private boolean fullscreen, resizable, visible, focused, closing, resized;

    private SdlWindow() {
        primary = SDLVideo.SDL_GetPrimaryDisplay();
        display = primary;
    }

    public static SdlWindow open() {
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_NO_SIGNAL_HANDLERS, "1");
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_QUIT_ON_LAST_WINDOW_CLOSE, "0");
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_MOUSE_FOCUS_CLICKTHROUGH, "1");
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_MOUSE_RELATIVE_SYSTEM_SCALE, "1");
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_APP_ID, NAME);
        check(SDLInit.SDL_Init(SDLInit.SDL_INIT_VIDEO), "start");
        if (!SDLVulkan.SDL_Vulkan_LoadLibrary((CharSequence) null)) {
            String problem = SDLError.SDL_GetError();
            SDLInit.SDL_QuitSubSystem(SDLInit.SDL_INIT_VIDEO);
            throw new IllegalStateException("SDL could not load Vulkan: " + problem);
        }
        current = new SdlWindow();
        Vk.LOGGER.info("The window uses SDL 3 on {}", SDLVideo.SDL_GetCurrentVideoDriver());
        return current;
    }

    public static boolean active() {
        return current != null;
    }

    public static String clipboard() {
        String text = SDLClipboard.SDL_GetClipboardText();
        return text == null ? "" : text;
    }

    public static void setClipboard(String text) {
        SDLClipboard.SDL_SetClipboardText(text);
    }

    static void check(boolean worked, String action) {
        if (!worked) throw new IllegalStateException("SDL could not " + action + ": " + SDLError.SDL_GetError());
    }

    public int[] desktopMode() {
        return pixels(SDLVideo.SDL_GetDesktopDisplayMode(primary));
    }

    public int[][] modes() {
        Set<String> seen = new LinkedHashSet<>();
        PointerBuffer list = SDLVideo.SDL_GetFullscreenDisplayModes(primary);
        int count = list == null ? 0 : list.remaining();
        int[][] modes = new int[count][];
        int used = 0;
        for (int i = 0; i < count; i++) {
            int[] mode = pixels(SDL_DisplayMode.create(list.get(i)));
            if (seen.add(mode[0] + "x" + mode[1] + "@" + mode[2])) modes[used++] = mode;
        }
        if (list != null) SDLStdinc.nSDL_free(list.address());
        int[][] result = new int[used][];
        System.arraycopy(modes, 0, result, 0, used);
        return result;
    }

    private static int[] pixels(SDL_DisplayMode mode) {
        if (mode == null) throw new IllegalStateException("SDL found no display mode: " + SDLError.SDL_GetError());
        return new int[]{Math.round(mode.w() * mode.pixel_density()), Math.round(mode.h() * mode.pixel_density()), Math.round(mode.refresh_rate())};
    }

    public void create(int width, int height, int refreshRate, boolean fullscreen) {
        this.fullscreen = fullscreen;
        long flags = SDLVideo.SDL_WINDOW_VULKAN | SDLVideo.SDL_WINDOW_HIGH_PIXEL_DENSITY | SDLVideo.SDL_WINDOW_HIDDEN;
        if (resizable) flags |= SDLVideo.SDL_WINDOW_RESIZABLE;
        window = SDLVideo.SDL_CreateWindow(NAME, width, height, flags);
        check(window != 0, "create the window");
        if (fullscreen) enterFullscreen(width, height, refreshRate);
        else SDLVideo.SDL_SetWindowPosition(window, x, y);
        SDLVideo.SDL_ShowWindow(window);
        SDLVideo.SDL_SyncWindow(window);
        measure();
        resized = true;
        mouse.attach(window);
        keyboard.attach(window);
    }

    private void enterFullscreen(int width, int height, int refreshRate) {
        int target = fits(display, width, height) ? display : primary;
        SDLVideo.SDL_SetWindowPosition(window, CENTERED | target, CENTERED | target);
        if (!fits(target, width, height)) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                SDL_DisplayMode mode = SDL_DisplayMode.malloc(stack);
                check(SDLVideo.SDL_GetClosestFullscreenDisplayMode(target, width, height, refreshRate, true, mode), "find a fullscreen mode");
                check(SDLVideo.SDL_SetWindowFullscreenMode(window, mode), "set the fullscreen mode");
            }
        }
        check(SDLVideo.SDL_SetWindowFullscreen(window, true), "go fullscreen");
    }

    private static boolean fits(int display, int width, int height) {
        int[] mode = pixels(SDLVideo.SDL_GetDesktopDisplayMode(display));
        return mode[0] == width && mode[1] == height;
    }

    public void destroy() {
        if (window == 0) return;
        display = SDLVideo.SDL_GetDisplayForWindow(window);
        if (display == 0) display = primary;
        if (!fullscreen) rememberPosition();
        mouse.detach();
        keyboard.detach();
        SDLVideo.SDL_DestroyWindow(window);
        window = 0;
        visible = focused = false;
    }

    private void rememberPosition() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer left = stack.mallocInt(1), top = stack.mallocInt(1);
            if (!SDLVideo.SDL_GetWindowPosition(window, left, top)) return;
            x = left.get(0);
            y = top.get(0);
        }
    }

    public void update() {
        while (SDLEvents.SDL_PollEvent(event)) handle(event.type());
        keyboard.flush();
    }

    private void handle(int type) {
        if (type >= SDLEvents.SDL_EVENT_WINDOW_FIRST && type <= SDLEvents.SDL_EVENT_WINDOW_LAST) {
            if (window != 0) handleWindow(type);
            return;
        }
        switch (type) {
            case SDLEvents.SDL_EVENT_QUIT:
                closing = true;
                break;
            case SDLEvents.SDL_EVENT_KEY_DOWN:
            case SDLEvents.SDL_EVENT_KEY_UP:
                keyboard.key(event.key());
                break;
            case SDLEvents.SDL_EVENT_TEXT_INPUT:
                keyboard.text(event.text());
                break;
            case SDLEvents.SDL_EVENT_MOUSE_MOTION:
                mouse.motion(event.motion());
                break;
            case SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN:
            case SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP:
                mouse.button(event.button());
                break;
            case SDLEvents.SDL_EVENT_MOUSE_WHEEL:
                mouse.wheel(event.wheel());
                break;
            default:
        }
    }

    private void handleWindow(int type) {
        switch (type) {
            case SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED:
                closing = true;
                break;
            case SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER:
                mouse.inside = true;
                break;
            case SDLEvents.SDL_EVENT_WINDOW_MOUSE_LEAVE:
                mouse.inside = false;
                break;
            case SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST:
                mouse.releaseAll();
                keyboard.releaseAll();
                break;
            case SDLEvents.SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED:
                resized = true;
                break;
            default:
        }
        measure();
    }

    private void measure() {
        long flags = SDLVideo.SDL_GetWindowFlags(window);
        visible = (flags & UNSEEN) == 0;
        focused = (flags & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer wide = stack.mallocInt(1), high = stack.mallocInt(1);
            if (!SDLVideo.SDL_GetWindowSizeInPixels(window, wide, high)) return;
            width = wide.get(0);
            height = high.get(0);
        }
        mouse.resize(height, SDLVideo.SDL_GetWindowPixelDensity(window));
    }

    public void setTitle(String title) {
        if (window != 0) SDLVideo.SDL_SetWindowTitle(window, title);
    }

    public void setResizable(boolean resizable) {
        this.resizable = resizable;
        if (window != 0) SDLVideo.SDL_SetWindowResizable(window, resizable);
    }

    public int setIcon(ByteBuffer[] images) {
        if (window == 0) return 0;
        SDL_Surface largest = null;
        SDL_Surface[] surfaces = new SDL_Surface[images.length];
        for (int i = 0; i < images.length; i++) {
            int size = (int) Math.sqrt(images[i].remaining() / 4);
            surfaces[i] = SDLSurface.SDL_CreateSurfaceFrom(size, size, SDLPixels.SDL_PIXELFORMAT_RGBA32, images[i], size * 4);
            if (surfaces[i] != null && (largest == null || size > largest.w())) largest = surfaces[i];
        }
        if (largest == null) return 0;
        for (SDL_Surface surface : surfaces) if (surface != null && surface != largest) SDLSurface.SDL_AddSurfaceAlternateImage(largest, surface);
        boolean set = SDLVideo.SDL_SetWindowIcon(window, largest);
        for (SDL_Surface surface : surfaces) if (surface != null) SDLSurface.SDL_DestroySurface(surface);
        return set ? images.length : 0;
    }

    public boolean takeClosing() {
        boolean result = closing;
        closing = false;
        return result;
    }

    public boolean takeResized() {
        boolean result = resized;
        resized = false;
        return result;
    }

    public boolean visible() {
        return visible;
    }

    public boolean focused() {
        return focused;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    @Override
    public String[] instanceExtensions() {
        PointerBuffer names = SDLVulkan.SDL_Vulkan_GetInstanceExtensions();
        if (names == null) throw new IllegalStateException("SDL could not list the Vulkan extensions: " + SDLError.SDL_GetError());
        String[] result = new String[names.remaining()];
        for (int i = 0; i < result.length; i++) result[i] = MemoryUtil.memUTF8(names.get(i));
        return result;
    }

    @Override
    public void create(VkInstance instance, LongBuffer surface) {
        check(SDLVulkan.SDL_Vulkan_CreateSurface(window, instance, null, surface), "create the window surface");
    }
}
