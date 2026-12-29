package net.nostalgica.celeritas.vulkan.vk;

import static org.lwjgl.system.JNI.invokePP;
import static org.lwjgl.system.JNI.invokePPP;
import static org.lwjgl.system.JNI.invokePPPP;
import static org.lwjgl.system.JNI.invokePPPPV;
import static org.lwjgl.system.JNI.invokePPV;
import static org.lwjgl.system.JNI.invokePZ;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.system.macosx.ObjCRuntime.objc_getClass;
import static org.lwjgl.system.macosx.ObjCRuntime.sel_getUid;

import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;
import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.macosx.CoreFoundation;
import org.lwjgl.system.macosx.ObjCRuntime;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkImportMetalIOSurfaceInfoEXT;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryDedicatedAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;

/**
 * Presents without vsync on macOS. CAMetalLayer hands a windowed game one drawable per display refresh and blocks until
 * then, so frames go to IOSurfaces that a layer above the window's own shows. A thread of its own shows each frame when the
 * GPU has finished it, because a loading screen may be the last frame the render thread draws for seconds.
 */
public final class MacPresenter {
    /** One on the display, one the compositor lets go of, one the thread waits for and one to draw into. */
    private static final int SURFACES = 4;
    /** The display cannot use frames faster than this. */
    private static final long SHOW_INTERVAL = 2_000_000;
    private static final int BGRA = 0x42475241;

    private static long send, createSurface, surfaceInUse;
    /** 0 while the window is not attached. */
    private static long layer;
    private static final long[] surfaces = new long[SURFACES];
    private static final long[] images = new long[SURFACES];
    private static final long[] memory = new long[SURFACES];
    /** Guards the fields below, up to the size. */
    private static final Object LOCK = new Object();
    /** Submission that wrote each surface. */
    private static final long[] serials = new long[SURFACES];
    private static long shownSerial;
    private static int shown = -1;
    /** Surface the thread waits for, and the one it is replacing on screen. */
    private static int awaited = -1, leaving = -1;
    private static boolean showing, idle;
    private static Thread thread;
    private static int width, height;

    private MacPresenter() {
    }

    /** Adds the layer to an NSWindow. Main thread only. */
    public static void attach(long window) {
        if (window == 0 || !Vk.device.getCapabilities().VK_EXT_metal_objects) return;
        SharedLibrary library = Library.loadNative(MacPresenter.class, "net.nostalgica.celeritas.vulkan", "/System/Library/Frameworks/IOSurface.framework/IOSurface");
        send = ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
        createSurface = library.getFunctionAddress("IOSurfaceCreate");
        surfaceInUse = library.getFunctionAddress("IOSurfaceIsInUse");
        pooled(() -> {
            long view = send(window, "contentView");
            set(view, "setWantsLayer:", true);
            long parent = send(view, "layer");
            if (parent == 0) return;
            long created = send(objc_getClass("CALayer"), "new");
            set(created, "setOpaque:", true);
            set(created, "setHidden:", true);
            setValue(created, number(1), "zPosition");
            send(parent, "addSublayer:", created);
            send(objc_getClass("CATransaction"), "flush");
            layer = created;
        });
        if (layer == 0 || thread != null) return;
        thread = new Thread(MacPresenter::run, "Celeritas Vulkan presenter");
        thread.setDaemon(true);
        thread.start();
    }

    /** Removes the layer. Main thread only, after {@link #release()}. */
    public static void detach() {
        if (layer == 0) return;
        pooled(() -> {
            send(layer, "removeFromSuperlayer");
            send(layer, "release");
        });
        layer = 0;
    }

    static boolean attached() {
        return layer != 0;
    }

    /** An image to draw the next frame into, or 0 when all of them are busy. */
    static long acquire(int newWidth, int newHeight) {
        if (width != newWidth || height != newHeight) resize(newWidth, newHeight);
        long completed = Frames.completed();
        synchronized (LOCK) {
            int oldest = -1;
            for (int i = 0; i < SURFACES; i++) {
                if (i == shown || i == leaving || i == awaited || serials[i] > completed || oldest >= 0 && serials[i] >= serials[oldest]) continue;
                if (!invokePZ(surfaces[i], surfaceInUse)) oldest = i;
            }
            if (oldest < 0) return 0;
            serials[oldest] = Frames.serial;
            if (idle) LOCK.notifyAll();
            return images[oldest];
        }
    }

    private static void run() {
        while (true) {
            int index;
            long serial;
            synchronized (LOCK) {
                while ((index = next()) < 0) {
                    idle = true;
                    try {
                        LOCK.wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                idle = false;
                awaited = index;
                serial = serials[index];
            }
            boolean finished = Frames.await(serial, 100_000_000);
            synchronized (LOCK) {
                awaited = -1;
                if (!finished || serials[index] != serial) continue;
                leaving = shown;
                shown = index;
                shownSerial = serial;
                showing = true;
            }
            show(surfaces[index]);
            synchronized (LOCK) {
                leaving = -1;
                showing = false;
                LOCK.notifyAll();
            }
            LockSupport.parkNanos(SHOW_INTERVAL);
        }
    }

    /** The newest finished frame that was not shown yet, else the first one that will finish, else -1. */
    private static int next() {
        long completed = Frames.finished();
        int best = -1;
        for (int i = 0; i < SURFACES; i++) {
            if (serials[i] <= shownSerial) continue;
            if (best < 0 || (serials[i] <= completed ? serials[i] > serials[best] || serials[best] > completed : serials[i] < serials[best])) best = i;
        }
        return best;
    }

    /** Drops the frames that were not shown and waits until the thread is done with the surfaces. Needs the lock. */
    private static void forget() {
        Arrays.fill(serials, 0);
        boolean interrupted = false;
        while (showing) {
            try {
                LOCK.wait();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        shown = -1;
        shownSerial = 0;
        if (interrupted) Thread.currentThread().interrupt();
    }

    /** Lets the swapchain below show through. */
    static void hide() {
        if (width == 0) return;
        release();
        show(0);
    }

    private static void show(long surface) {
        pooled(() -> {
            long transaction = objc_getClass("CATransaction");
            send(transaction, "begin");
            set(transaction, "setDisableActions:", true);
            long bounds = send(send(layer, "superlayer"), "valueForKey:", string("bounds"));
            setValue(layer, bounds, "frame");
            send(layer, "setContents:", surface);
            set(layer, "setHidden:", surface == 0);
            send(transaction, "commit");
        });
    }

    private static void resize(int newWidth, int newHeight) {
        release();
        width = newWidth;
        height = newHeight;
        for (int i = 0; i < SURFACES; i++) create(i);
    }

    private static void create(int index) {
        pooled(() -> {
            long properties = send(objc_getClass("NSMutableDictionary"), "dictionary");
            put(properties, "IOSurfaceWidth", width);
            put(properties, "IOSurfaceHeight", height);
            put(properties, "IOSurfaceBytesPerElement", 4);
            put(properties, "IOSurfacePixelFormat", BGRA);
            surfaces[index] = invokePP(properties, createSurface);
        });
        if (surfaces[index] == 0) throw new IllegalStateException("macOS could not create a " + width + "x" + height + " surface");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            VkImageCreateInfo info = VkImageCreateInfo.calloc(stack).sType$Default()
                    .pNext(VkImportMetalIOSurfaceInfoEXT.calloc(stack).sType$Default().ioSurface(surfaces[index]))
                    .imageType(VK12.VK_IMAGE_TYPE_2D).format(VK12.VK_FORMAT_B8G8R8A8_UNORM).mipLevels(1).arrayLayers(1)
                    .samples(VK12.VK_SAMPLE_COUNT_1_BIT).tiling(VK12.VK_IMAGE_TILING_OPTIMAL).usage(VK12.VK_IMAGE_USAGE_TRANSFER_DST_BIT);
            info.extent().set(width, height, 1);
            Vk.check(VK12.vkCreateImage(Vk.device, info, null, out), "import a macOS surface");
            images[index] = out.get(0);
            VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
            VK12.vkGetImageMemoryRequirements(Vk.device, images[index], needs);
            Vk.check(VK12.vkAllocateMemory(Vk.device, VkMemoryAllocateInfo.calloc(stack).sType$Default()
                    .pNext(VkMemoryDedicatedAllocateInfo.calloc(stack).sType$Default().image(images[index]))
                    .allocationSize(needs.size()).memoryTypeIndex(Integer.numberOfTrailingZeros(needs.memoryTypeBits())), null, out), "allocate a macOS surface");
            memory[index] = out.get(0);
            Vk.check(VK12.vkBindImageMemory(Vk.device, images[index], memory[index], 0), "bind a macOS surface");
        }
    }

    static void release() {
        if (width == 0) return;
        synchronized (LOCK) {
            forget();
        }
        Frames.waitIdle();
        // The layer retains the surface it shows, so the last frame stays up until the next one.
        for (int i = 0; i < SURFACES; i++) {
            if (images[i] != 0) VK12.vkDestroyImage(Vk.device, images[i], null);
            if (memory[i] != 0) VK12.vkFreeMemory(Vk.device, memory[i], null);
            if (surfaces[i] != 0) CoreFoundation.CFRelease(surfaces[i]);
            images[i] = memory[i] = surfaces[i] = 0;
        }
        width = height = 0;
    }

    private static long send(long object, String selector) {
        return invokePPP(object, sel_getUid(selector), send);
    }

    private static long send(long object, String selector, long value) {
        return invokePPPP(object, sel_getUid(selector), value, send);
    }

    private static void set(long object, String selector, boolean value) {
        invokePPV(object, sel_getUid(selector), value, send);
    }

    private static void setValue(long object, long value, String key) {
        invokePPPPV(object, sel_getUid("setValue:forKey:"), value, string(key), send);
    }

    private static void put(long dictionary, String key, int value) {
        invokePPPPV(dictionary, sel_getUid("setObject:forKey:"), number(value), string(key), send);
    }

    private static long number(int value) {
        return invokePPP(objc_getClass("NSNumber"), sel_getUid("numberWithInt:"), value, send);
    }

    private static long string(String text) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return send(objc_getClass("NSString"), "stringWithUTF8String:", memAddress(stack.UTF8(text)));
        }
    }

    private static void pooled(Runnable action) {
        long pool = send(objc_getClass("NSAutoreleasePool"), "new");
        try {
            action.run();
        } finally {
            send(pool, "drain");
        }
    }
}
