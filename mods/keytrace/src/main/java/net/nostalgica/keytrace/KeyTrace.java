package net.nostalgica.keytrace;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class KeyTrace {
    public static final Logger LOGGER = LoggerFactory.getLogger("keytrace");
    private static final int CAPACITY = 400;
    private static final long STUCK_AFTER_NANOS = 300_000_000L;
    private static final ArrayDeque<String> TRACE = new ArrayDeque<>();
    private static final int[] POLLED = new int[GLFW.GLFW_KEY_LAST + 1];
    private static final long[] POLLED_AT = new long[GLFW.GLFW_KEY_LAST + 1];
    private static final int[] DELIVERED = new int[GLFW.GLFW_KEY_LAST + 1];
    private static final long[] DELIVERED_AT = new long[GLFW.GLFW_KEY_LAST + 1];
    private static final boolean[] REPORTED = new boolean[GLFW.GLFW_KEY_LAST + 1];
    private static final long START = System.nanoTime();
    private static volatile boolean sawPolled;
    private static int incidents;
    private static final boolean SELFTEST = System.getenv("KEYTRACE_SELFTEST") != null;
    private static int selftest;

    private KeyTrace() {
    }

    public static synchronized void record(String line) {
        if (TRACE.size() == CAPACITY) {
            TRACE.removeFirst();
        }
        TRACE.addLast(String.format("%9.3f [%s] %s", (System.nanoTime() - START) / 1e9, Thread.currentThread().getName(), line));
    }

    public static String action(int action) {
        return switch (action) {
            case GLFW.GLFW_RELEASE -> "RELEASE";
            case GLFW.GLFW_PRESS -> "PRESS";
            case GLFW.GLFW_REPEAT -> "REPEAT";
            default -> "action" + action;
        };
    }

    public static String keyName(int key) {
        String name = GLFW.glfwGetKeyName(key, 0);
        return key + (name != null ? "(" + name + ")" : "");
    }

    public static void polled(int key, int action, String extra) {
        if (key >= 0 && key < POLLED.length) {
            sawPolled = true;
            POLLED[key] = action;
            POLLED_AT[key] = System.nanoTime();
        }
        if (action != GLFW.GLFW_REPEAT) {
            record("ixeris poll  key=" + key + " " + action(action) + extra);
        }
    }

    public static void delivered(int key, int action, String screen) {
        if (key >= 0 && key < DELIVERED.length) {
            DELIVERED[key] = action;
            DELIVERED_AT[key] = System.nanoTime();
        }
        if (action != GLFW.GLFW_REPEAT) {
            record("game keyPress key=" + key + " " + action(action) + " screen=" + screen);
        }
    }

    public static String caller() {
        return StackWalker.getInstance().walk(frames -> frames
            .skip(2)
            .filter(f -> !f.getClassName().startsWith("net.nostalgica.keytrace"))
            .limit(5)
            .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber())
            .collect(Collectors.joining(" < ")));
    }

    /** Called every client tick: a keyboard binding still down 300 ms after its key's last real event was a release is stuck. */
    public static void check(Minecraft minecraft) {
        long now = System.nanoTime();
        int up = ((KeyTraceMapping) minecraft.options.keyUp).keytrace$key().getValue();
        if (SELFTEST && selftest == 0 && DELIVERED_AT[up] != 0 && DELIVERED[up] == GLFW.GLFW_RELEASE) {
            selftest = 1;
            minecraft.options.keyUp.setDown(true);
        }
        for (KeyMapping mapping : minecraft.options.keyMappings) {
            InputConstants.Key key = ((KeyTraceMapping) mapping).keytrace$key();
            if (key.getType() != InputConstants.Type.KEYSYM || key.getValue() < 0 || key.getValue() >= POLLED.length) {
                continue;
            }
            int code = key.getValue();
            int last = sawPolled ? POLLED[code] : DELIVERED[code];
            long at = sawPolled ? POLLED_AT[code] : DELIVERED_AT[code];
            boolean stuck = mapping.isDown() && at != 0 && last == GLFW.GLFW_RELEASE && now - at > STUCK_AFTER_NANOS && !(mapping instanceof ToggleKeyMapping);
            if (stuck && !REPORTED[code]) {
                REPORTED[code] = true;
                dump(minecraft, mapping, code, now - at);
            } else if (!stuck) {
                REPORTED[code] = false;
            }
        }
    }

    private static synchronized void dump(Minecraft minecraft, KeyMapping mapping, int code, long sinceRelease) {
        incidents++;
        List<String> lines = new ArrayList<>(TRACE);
        int glfw = GLFW.glfwGetKey(minecraft.getWindow().handle(), code);
        LOGGER.warn("=== KEYTRACE STUCK #{}: {} (key {}) is down {} ms after the key's last event, a RELEASE. glfwGetKey says {}; last game keyPress {} {} ms ago; screen {}; trace follows ({} lines)",
            incidents, mapping.getName(), keyName(code), sinceRelease / 1_000_000, action(glfw), action(DELIVERED[code]),
            DELIVERED_AT[code] == 0 ? -1 : (System.nanoTime() - DELIVERED_AT[code]) / 1_000_000,
            minecraft.screen == null ? "none" : minecraft.screen.getClass().getName(), lines.size());
        for (String line : lines) {
            LOGGER.warn("KEYTRACE {}", line);
        }
        LOGGER.warn("=== KEYTRACE END #{}", incidents);
    }
}
