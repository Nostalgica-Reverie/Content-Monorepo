package net.nostalgica.reveritas.vulkan;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.objectweb.asm.ClassReader;
import net.nostalgica.reveritas.vulkan.bridge.VulkanLauncher;
import net.nostalgica.reveritas.vulkan.gl.GlDraw;
import net.nostalgica.reveritas.vulkan.vk.Swapchain;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Defines the patched LWJGL 2 classes in the loader that would load the originals. */
public final class VulkanInstaller {
    private static final String[] ADDED = {"VulkanContext", "LinuxSurface", "WindowsSurface"};

    private static final String LIBRARY_PATH = "org.lwjgl.librarypath";

    private VulkanInstaller() {
    }

    /** Why this computer can't run the renderer, or null when it can. */
    public static String check() {
        String path = System.getProperty(LIBRARY_PATH);
        try {
            return Vk.probe();
        } finally {
            // LWJGL 3 points this at its own natives, and LWJGL 2 would then load those instead of its own.
            if (path == null) System.clearProperty(LIBRARY_PATH);
            else System.setProperty(LIBRARY_PATH, path);
        }
    }

    /** Makes the game start on Vulkan. */
    public static void start(Path directory) throws IOException, ReflectiveOperationException {
        Vk.cacheDirectory = directory;
        install(VulkanInstaller.class.getClassLoader());
        VulkanLauncher.activate();
    }

    /** glMultiDrawElementsBaseVertex, which LWJGL 2 doesn't have. */
    public static void multiDraw(int mode, long counts, int type, long indices, int drawCount, long baseVertices) {
        GlDraw.nglMultiDrawElementsBaseVertex(mode, counts, type, indices, drawCount, baseVertices);
    }

    /** Tells whether the game draws the next frame right after this one, so this one may be left out when showing every frame costs too much. */
    public static void anotherFrameFollows(boolean follows) {
        Swapchain.anotherFrameFollows = follows;
    }

    /** Has to run before the first GL class loads. Patches everything before it defines anything, so a failure leaves OpenGL intact. */
    public static void install(ClassLoader loader) throws IOException, ReflectiveOperationException {
        GlRedirect redirect = new GlRedirect(name -> loader.getResourceAsStream(name + ".class"));
        Map<String, byte[]> patched = new LinkedHashMap<>();
        for (String name : names(loader)) {
            byte[] bytes = redirect.transform(read(loader, name));
            if (bytes != null) patched.put(name, bytes);
        }
        for (String name : ADDED) patched.put("org/lwjgl/opengl/" + name, read(loader, "org/lwjgl/opengl/" + name));
        Method find = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
        find.setAccessible(true);
        for (String name : patched.keySet()) {
            if (find.invoke(loader, name.replace('/', '.')) != null) throw new IllegalStateException(name + " is already loaded");
        }
        Method define = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class);
        define.setAccessible(true);
        for (String name : patched.keySet()) define(loader, define, find, patched, name);
    }

    /** Parents first, because defining a class makes the loader look up the original of its parent. */
    private static void define(ClassLoader loader, Method define, Method find, Map<String, byte[]> patched, String name) throws ReflectiveOperationException {
        byte[] bytes = patched.get(name);
        if (bytes == null || find.invoke(loader, name.replace('/', '.')) != null) return;
        define(loader, define, find, patched, new ClassReader(bytes).getSuperName());
        try {
            define.invoke(loader, name.replace('/', '.'), bytes, 0, bytes.length);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("Could not patch " + name, e.getCause());
        }
    }

    private static List<String> names(ClassLoader loader) throws IOException {
        URL url = loader.getResource("org/lwjgl/opengl/GL11.class");
        if (url == null || !(url.openConnection() instanceof JarURLConnection)) throw new IOException("LWJGL 2 was not found");
        List<String> names = new ArrayList<>();
        try (JarFile jar = new JarFile(((JarURLConnection) url.openConnection()).getJarFile().getName())) {
            for (Enumeration<JarEntry> entries = jar.entries(); entries.hasMoreElements(); ) {
                String name = entries.nextElement().getName();
                if (name.startsWith("org/lwjgl/opengl/") && name.endsWith(".class")) names.add(name.substring(0, name.length() - 6));
            }
        }
        return names;
    }

    private static byte[] read(ClassLoader loader, String name) throws IOException {
        try (InputStream in = loader.getResourceAsStream(name + ".class")) {
            if (in == null) throw new IOException("Missing " + name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }
}
