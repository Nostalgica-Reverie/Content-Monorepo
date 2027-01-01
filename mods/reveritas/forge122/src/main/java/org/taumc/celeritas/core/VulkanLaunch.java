package org.taumc.celeritas.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.taumc.celeritas.lwjgl.NativeMultiDraw;

public final class VulkanLaunch {
    private static final Logger LOGGER = LogManager.getLogger("Reveritas Vulkan");
    private static final String[] JARS = {"lwjgl3.jar", "renderer.jar"};
    private static final String[] PARTS = {"sdl", "thread"};

    private static Path game = Paths.get(".");
    private static boolean active;
    private static Class<?> renderer;
    private static String problem;

    private VulkanLaunch() {
    }

    public static boolean isActive() {
        return active;
    }

    static void start(File gameDirectory) {
        if (gameDirectory != null) game = gameDirectory.toPath();
        active = tryStart();
    }

    public static void connect() {
        if (!active) return;
        NativeMultiDraw.provide(find("multiDraw", MethodType.methodType(void.class, int.class, long.class, int.class, long.class, int.class, long.class)));
    }

    public static MethodHandle find(String name, MethodType type) {
        try {
            return MethodHandles.publicLookup().findStatic(renderer, name, type);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean isWanted() {
        try {
            return Boolean.parseBoolean(read().getProperty("vulkan"));
        } catch (IOException e) {
            LOGGER.warn("Could not read the Vulkan setting", e);
            return false;
        }
    }

    public static void setWanted(boolean wanted) {
        try {
            Properties properties = read();
            properties.setProperty("vulkan", Boolean.toString(wanted));
            write(properties);
        } catch (IOException e) {
            LOGGER.warn("Could not save the Vulkan setting", e);
        }
    }

    public static boolean isSupported() {
        if (active) return true;
        if (problem == null) {
            try {
                String found = (String) call("check");
                problem = found == null ? "" : found;
            } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOGGER.warn("Could not check for Vulkan", e);
                problem = e.toString();
            }
        }
        return problem.isEmpty();
    }

    private static Path files() {
        return game.resolve(".reveritas-vulkan");
    }

    private static boolean tryStart() {
        Path marker = files().resolve("starting");
        try {
            Properties properties = read();
            boolean wanted = Boolean.parseBoolean(System.getProperty("reveritas.vulkan", properties.getProperty("vulkan")));
            if (!wanted) return false;
            if (Files.exists(marker)) {
                Files.delete(marker);
                boolean window = wants(properties, "sdl");
                properties.setProperty(window ? "sdl" : "vulkan", "false");
                write(properties);
                if (!window) {
                    LOGGER.warn("The last start on Vulkan failed, so Vulkan is off again. The game uses OpenGL");
                    return false;
                }
                LOGGER.warn("The last start on Vulkan failed, so the window uses LWJGL 2 again instead of SDL 3");
            }
            for (String part : PARTS) System.setProperty("reveritas.vulkan." + part, Boolean.toString(wants(properties, part)));
            long begin = System.nanoTime();
            if (!isSupported()) {
                LOGGER.warn("Vulkan is not available here, the game uses OpenGL: {}", problem);
                return false;
            }
            Files.createFile(marker);
            call("start", files());
            LOGGER.info("The game uses Vulkan, prepared in {} ms", (System.nanoTime() - begin) / 1_000_000);
            return true;
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.error("Could not switch to Vulkan, the game uses OpenGL", e);
            return false;
        }
    }

    private static boolean wants(Properties properties, String part) {
        return Boolean.parseBoolean(System.getProperty("reveritas.vulkan." + part, properties.getProperty(part, "true")));
    }

    private static Object call(String method, Object... arguments) throws IOException, ReflectiveOperationException {
        if (renderer == null) renderer = load(files());
        for (Method candidate : renderer.getMethods()) {
            if (!candidate.getName().equals(method)) continue;
            try {
                return candidate.invoke(null, arguments);
            } catch (InvocationTargetException e) {
                throw new IllegalStateException(e.getCause());
            }
        }
        throw new NoSuchMethodException(method);
    }

    private static Class<?> load(Path files) throws IOException, ReflectiveOperationException {
        // Essential can start the game in a loader of its own, so this asks for the one LWJGL is really in.
        ClassLoader loader = Class.forName("org.lwjgl.LWJGLUtil", false, VulkanLaunch.class.getClassLoader()).getClassLoader();
        if (!(loader instanceof URLClassLoader)) throw new IllegalStateException("Unknown class loader " + loader);
        Files.createDirectories(files);
        System.setProperty("org.lwjgl.system.SharedLibraryExtractPath", files.resolve("natives").toString());
        System.setProperty("reveritas.vulkan.cache", files.resolve("shaders").toString());
        Method add = URLClassLoader.class.getDeclaredMethod("addURL", URL.class);
        add.setAccessible(true);
        for (String jar : JARS) add.invoke(loader, unpack(files, jar).toUri().toURL());
        return Class.forName("net.nostalgica.reveritas.vulkan.VulkanInstaller", true, loader);
    }

    private static Path unpack(Path files, String name) throws IOException {
        Path target = files.resolve(name);
        try (InputStream in = VulkanLaunch.class.getResourceAsStream("/vulkan/" + name)) {
            if (in == null) throw new IOException("Missing " + name);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    private static Path settings() {
        return game.resolve("config").resolve("reveritas-vulkan.properties");
    }

    private static Properties read() throws IOException {
        Path file = settings();
        Properties properties = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                properties.load(in);
            }
        }
        if (properties.getProperty("vulkan") == null) {
            properties.setProperty("vulkan", "false");
            write(properties);
        }
        return properties;
    }

    private static void write(Properties properties) throws IOException {
        Path file = settings();
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, "vulkan=true draws the game with Vulkan (experimental), sdl=false keeps the LWJGL 2 window there, thread=false keeps Vulkan on the game thread");
        }
    }
}
