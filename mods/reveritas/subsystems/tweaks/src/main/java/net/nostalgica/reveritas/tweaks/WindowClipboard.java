package net.nostalgica.reveritas.tweaks;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import org.taumc.celeritas.core.VulkanLaunch;

public final class WindowClipboard {
    private static final MethodHandle GET, SET;

    static {
        boolean used = ownsWindow();
        GET = used ? VulkanLaunch.find("clipboard", MethodType.methodType(String.class)) : null;
        SET = used ? VulkanLaunch.find("setClipboard", MethodType.methodType(void.class, String.class)) : null;
    }

    private WindowClipboard() {
    }

    private static boolean ownsWindow() {
        if (!VulkanLaunch.isActive()) return false;
        try {
            return (boolean) VulkanLaunch.find("ownsWindow", MethodType.methodType(boolean.class)).invokeExact();
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean isActive() {
        return GET != null;
    }

    public static String get() {
        try {
            return (String) GET.invokeExact();
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static void set(String text) {
        try {
            SET.invokeExact(text);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
