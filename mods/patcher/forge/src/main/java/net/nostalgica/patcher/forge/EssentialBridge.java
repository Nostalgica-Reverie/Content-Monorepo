package net.nostalgica.patcher.forge;

import java.lang.reflect.Method;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class EssentialBridge {
    private static final Logger LOGGER = LogManager.getLogger("patcher");

    private EssentialBridge() {
    }

    static void openWardrobe() {
        attempt("openWardrobe", () -> callPlatform("openWardrobe", 1));
    }

    static void openSocialMenu() {
        attempt("openSocialMenu", () -> callPlatform("openSocialMenu", 2));
    }

    static void openInviteMenu() {
        attempt("launchInviteOrHostModalFlow", () ->
            Class.forName("gg.essential.gui.sps.InviteOrHostModalFlowKt").getMethod("launchInviteOrHostModalFlow").invoke(null));
    }

    private static void callPlatform(String name, int parameterCount) throws ReflectiveOperationException {
        Class<?> type = Class.forName("gg.essential.util.GuiEssentialPlatform");
        Object companion = type.getField("Companion").get(null);
        Object platform = companion.getClass().getMethod("getPlatform").invoke(companion);
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == parameterCount) {
                method.invoke(platform, new Object[parameterCount]);
                return;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static void attempt(String action, EssentialAction body) {
        try {
            body.run();
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Essential action '{}' failed", action, e);
        }
    }

    private interface EssentialAction {
        void run() throws ReflectiveOperationException;
    }
}
