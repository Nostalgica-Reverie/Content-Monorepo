package net.nostalgica.reveritas.vulkan.window;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDLScancode;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.lwjgl.sdl.SDL_TextInputEvent;

public final class SdlKeyboard {
    private static final int KEYS = 256;
    private static final int EVENT_BYTES = 18;
    private static final byte[] LETTERS = {30, 48, 46, 32, 18, 33, 34, 35, 23, 36, 37, 38, 50, 49, 24, 25, 16, 19, 31, 20, 22, 47, 17, 45, 21, 44};
    private static final String SYMBOLS = "-=[];'`\\,./";
    private static final byte[] SYMBOL_KEYS = {12, 13, 26, 27, 39, 40, 41, 43, 51, 52, 53};
    private static final int[] PLACES = places();

    private final byte[] down = new byte[KEYS];
    private final int[] pressed = new int[SDLScancode.SDL_SCANCODE_COUNT];
    private final EventBytes events = new EventBytes(EVENT_BYTES);
    private long window;
    private boolean typing = true;
    private boolean waiting;
    private int waitingKey;
    private char waitingCharacter;
    private long waitingTime;
    private boolean waitingRepeat;

    private static int[] places() {
        int[] keys = new int[SDLScancode.SDL_SCANCODE_COUNT];
        for (int i = 0; i < 26; i++) keys[SDLScancode.SDL_SCANCODE_A + i] = LETTERS[i];
        for (int i = 0; i < 10; i++) {
            keys[SDLScancode.SDL_SCANCODE_1 + i] = 2 + i;
            keys[SDLScancode.SDL_SCANCODE_F1 + i] = 59 + i;
        }
        for (int i = 0; i < 6; i++) keys[SDLScancode.SDL_SCANCODE_F13 + i] = 100 + i;
        int[] rest = {
            SDLScancode.SDL_SCANCODE_RETURN, 28, SDLScancode.SDL_SCANCODE_ESCAPE, 1, SDLScancode.SDL_SCANCODE_BACKSPACE, 14,
            SDLScancode.SDL_SCANCODE_TAB, 15, SDLScancode.SDL_SCANCODE_SPACE, 57, SDLScancode.SDL_SCANCODE_MINUS, 12,
            SDLScancode.SDL_SCANCODE_EQUALS, 13, SDLScancode.SDL_SCANCODE_LEFTBRACKET, 26, SDLScancode.SDL_SCANCODE_RIGHTBRACKET, 27,
            SDLScancode.SDL_SCANCODE_BACKSLASH, 43, SDLScancode.SDL_SCANCODE_NONUSHASH, 43, SDLScancode.SDL_SCANCODE_SEMICOLON, 39,
            SDLScancode.SDL_SCANCODE_APOSTROPHE, 40, SDLScancode.SDL_SCANCODE_GRAVE, 41, SDLScancode.SDL_SCANCODE_COMMA, 51,
            SDLScancode.SDL_SCANCODE_PERIOD, 52, SDLScancode.SDL_SCANCODE_SLASH, 53, SDLScancode.SDL_SCANCODE_CAPSLOCK, 58,
            SDLScancode.SDL_SCANCODE_F11, 87, SDLScancode.SDL_SCANCODE_F12, 88, SDLScancode.SDL_SCANCODE_F19, 113,
            SDLScancode.SDL_SCANCODE_PRINTSCREEN, 183, SDLScancode.SDL_SCANCODE_SCROLLLOCK, 70, SDLScancode.SDL_SCANCODE_PAUSE, 197,
            SDLScancode.SDL_SCANCODE_INSERT, 210, SDLScancode.SDL_SCANCODE_HOME, 199, SDLScancode.SDL_SCANCODE_PAGEUP, 201,
            SDLScancode.SDL_SCANCODE_DELETE, 211, SDLScancode.SDL_SCANCODE_END, 207, SDLScancode.SDL_SCANCODE_PAGEDOWN, 209,
            SDLScancode.SDL_SCANCODE_RIGHT, 205, SDLScancode.SDL_SCANCODE_LEFT, 203, SDLScancode.SDL_SCANCODE_DOWN, 208,
            SDLScancode.SDL_SCANCODE_UP, 200, SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR, 69, SDLScancode.SDL_SCANCODE_KP_DIVIDE, 181,
            SDLScancode.SDL_SCANCODE_KP_MULTIPLY, 55, SDLScancode.SDL_SCANCODE_KP_MINUS, 74, SDLScancode.SDL_SCANCODE_KP_PLUS, 78,
            SDLScancode.SDL_SCANCODE_KP_ENTER, 156, SDLScancode.SDL_SCANCODE_KP_1, 79, SDLScancode.SDL_SCANCODE_KP_2, 80,
            SDLScancode.SDL_SCANCODE_KP_3, 81, SDLScancode.SDL_SCANCODE_KP_4, 75, SDLScancode.SDL_SCANCODE_KP_5, 76,
            SDLScancode.SDL_SCANCODE_KP_6, 77, SDLScancode.SDL_SCANCODE_KP_7, 71, SDLScancode.SDL_SCANCODE_KP_8, 72,
            SDLScancode.SDL_SCANCODE_KP_9, 73, SDLScancode.SDL_SCANCODE_KP_0, 82, SDLScancode.SDL_SCANCODE_KP_PERIOD, 83,
            SDLScancode.SDL_SCANCODE_KP_EQUALS, 141, SDLScancode.SDL_SCANCODE_KP_COMMA, 179, SDLScancode.SDL_SCANCODE_NONUSBACKSLASH, 43,
            SDLScancode.SDL_SCANCODE_APPLICATION, 221, SDLScancode.SDL_SCANCODE_POWER, 222, SDLScancode.SDL_SCANCODE_SLEEP, 223,
            SDLScancode.SDL_SCANCODE_INTERNATIONAL2, 112, SDLScancode.SDL_SCANCODE_INTERNATIONAL3, 125,
            SDLScancode.SDL_SCANCODE_INTERNATIONAL4, 121, SDLScancode.SDL_SCANCODE_INTERNATIONAL5, 123,
            SDLScancode.SDL_SCANCODE_LCTRL, 29, SDLScancode.SDL_SCANCODE_LSHIFT, 42, SDLScancode.SDL_SCANCODE_LALT, 56,
            SDLScancode.SDL_SCANCODE_LGUI, 219, SDLScancode.SDL_SCANCODE_RCTRL, 157, SDLScancode.SDL_SCANCODE_RSHIFT, 54,
            SDLScancode.SDL_SCANCODE_RALT, 184, SDLScancode.SDL_SCANCODE_RGUI, 220
        };
        for (int i = 0; i < rest.length; i += 2) keys[rest[i]] = rest[i + 1];
        return keys;
    }

    private static int key(int scancode, int keycode) {
        if (keycode >= 'a' && keycode <= 'z') return LETTERS[keycode - 'a'];
        boolean keypad = scancode >= SDLScancode.SDL_SCANCODE_KP_DIVIDE && scancode <= SDLScancode.SDL_SCANCODE_KP_PERIOD;
        int symbol = keypad || keycode == 0 || keycode > 127 ? -1 : SYMBOLS.indexOf(keycode);
        return symbol >= 0 ? SYMBOL_KEYS[symbol] : PLACES[scancode];
    }

    private static char character(int key, int keycode, int modifiers) {
        if ((modifiers & SDLKeycode.SDL_KMOD_CTRL) != 0 && keycode >= 'a' && keycode <= 'z') return (char) (keycode & 0x1F);
        switch (key) {
            case 1:
                return 27;
            case 14:
                return '\b';
            case 15:
                return '\t';
            case 28:
            case 156:
                return '\r';
            case 211:
                return 127;
            default:
                return 0;
        }
    }

    void attach(long window) {
        this.window = window;
        applyTyping();
    }

    void detach() {
        window = 0;
        reset();
    }

    void typing(boolean typing) {
        this.typing = typing;
        applyTyping();
    }

    private void applyTyping() {
        if (window == 0) return;
        if (typing) SDLKeyboard.SDL_StartTextInput(window);
        else SDLKeyboard.SDL_StopTextInput(window);
    }

    void key(SDL_KeyboardEvent event) {
        flush();
        int scancode = event.scancode();
        if (scancode < 0 || scancode >= pressed.length) return;
        if (!event.down()) {
            release(scancode, event.timestamp());
            return;
        }
        int key = key(scancode, event.key());
        if (key == 0) return;
        pressed[scancode] = key;
        down[key] = 1;
        waiting = true;
        waitingKey = key;
        waitingCharacter = character(key, event.key(), event.mod());
        waitingTime = event.timestamp();
        waitingRepeat = event.repeat();
    }

    private void release(int scancode, long time) {
        int key = pressed[scancode];
        if (key == 0) return;
        pressed[scancode] = 0;
        down[key] = 0;
        put(key, false, (char) 0, time, false);
    }

    void text(SDL_TextInputEvent event) {
        String text = event.textString();
        if (text == null) return;
        for (int i = 0; i < text.length(); i++) {
            if (waiting) {
                waitingCharacter = text.charAt(i);
                flush();
            } else {
                put(0, true, text.charAt(i), event.timestamp(), false);
            }
        }
    }

    void flush() {
        if (!waiting) return;
        waiting = false;
        put(waitingKey, true, waitingCharacter, waitingTime, waitingRepeat);
    }

    private void put(int key, boolean state, char character, long time, boolean repeat) {
        ByteBuffer next = events.next();
        if (next != null) next.putInt(key).put((byte) (state ? 1 : 0)).putInt(character).putLong(time).put((byte) (repeat ? 1 : 0));
    }

    void releaseAll() {
        flush();
        for (int scancode = 0; scancode < pressed.length; scancode++) release(scancode, 0);
    }

    public void reset() {
        waiting = false;
        events.clear();
        Arrays.fill(down, (byte) 0);
        Arrays.fill(pressed, 0);
    }

    public void poll(ByteBuffer keys) {
        int position = keys.position();
        keys.put(down);
        keys.position(position);
    }

    public void read(ByteBuffer target) {
        events.copyTo(target);
    }
}
