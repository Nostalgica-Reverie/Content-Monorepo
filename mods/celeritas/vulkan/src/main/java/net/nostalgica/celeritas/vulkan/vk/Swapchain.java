package net.nostalgica.celeritas.vulkan.vk;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSurface;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkImageBlit;
import org.lwjgl.vulkan.VkImageMemoryBarrier2;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreSubmitInfo;
import org.lwjgl.vulkan.VkSubmitInfo2;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;
import net.nostalgica.celeritas.vulkan.gl.GlState;
import net.nostalgica.celeritas.vulkan.gl.GlTexture;
import net.nostalgica.celeritas.vulkan.gl.Passes;

/** Presents the default framebuffer. */
public final class Swapchain {
    private static final int ACQUIRE_SEMAPHORES = 4;
    private static final long ACQUIRE_NANOS = 5_000_000_000L;

    /** Set by the window: false selects the lowest-latency mode without a frame cap. */
    public static boolean vsync;
    /** Set by the window: gets the next image right after a frame instead of before its present commands. */
    public static boolean earlyAcquire = true;
    /** Set by the window: nothing is presented while it is minimised. */
    public static boolean minimized;
    /** Set by the main loop: the next frame comes right away, so this one may be left out when presents are slow. */
    public static boolean anotherFrameFollows;
    /** Set by the window: of its display in Hz, or 0. */
    public static int refreshRate;

    private static long swapchain;
    private static int format;
    private static int width, height;
    private static boolean createdVsync;
    /** Whether the present mode does not wait for the display. */
    private static boolean uncapped;
    private static boolean stale = true;
    private static long[] images = {};
    private static long[] presentSemaphores = {};
    /** Each frame in flight can hold one, and an acquire follows the wait that ended the oldest frame. */
    private static final long[] acquireSemaphores = new long[ACQUIRE_SEMAPHORES];
    private static int acquireIndex;
    /** Image that was acquired for the next frame, or -1. */
    private static int early = -1;
    /** Image of the frame being submitted. */
    private static int presenting;

    private Swapchain() {
    }

    static void present() {
        GlTexture source = GlState.defaultFramebuffer.color[0];
        if (minimized) stale = true;
        boolean visible = !minimized && source != null && source.width > 0 && source.height > 0;
        if (visible && !vsync && MacPresenter.attached()) {
            FramePath.beginFrame(false);
            presentSurface(source);
            return;
        }
        int image = -1;
        if (visible && !leaveOut()) {
            MacPresenter.hide();
            image = nextImage(source);
        }
        FramePath.beginFrame(uncapped && VulkanHooks.allowPresentThread());
        if (image < 0) {
            Frames.submit();
            return;
        }
        Passes.finishWindow();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            blit(stack, Frames.presentCmd(), source, images[image], width, height, KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
        }
        presenting = image;
        Frames.submit(takeSemaphore(), presentSemaphores[image]);
    }

    private static boolean leaveOut() {
        if (!anotherFrameFollows || !uncapped || swapchain == 0 || createdVsync != vsync) return false;
        PresentThread.drain();
        return !stale && !PresentPace.due(System.nanoTime());
    }

    /** Presents the image of the frame that was just submitted, on the thread that submitted it. */
    static void queuePresent() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPresentInfoKHR info = VkPresentInfoKHR.calloc(stack).sType$Default().pWaitSemaphores(stack.longs(presentSemaphores[presenting]))
                    .swapchainCount(1).pSwapchains(stack.longs(swapchain)).pImageIndices(stack.ints(presenting));
            VulkanHooks.beforePresent(Vk.queue, info, stack);
            long start = System.nanoTime();
            int result = KHRSwapchain.vkQueuePresentKHR(Vk.queue, info);
            PresentPace.presented(start, System.nanoTime(), refreshRate);
            VulkanHooks.afterPresent(Vk.queue, info, result, stack);
            if (result == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR || result == KHRSwapchain.VK_SUBOPTIMAL_KHR) stale = true;
            else Vk.check(result, "present");
        }
    }

    private static void presentSurface(GlTexture source) {
        long image = MacPresenter.acquire(source.width, source.height);
        if (image != 0) {
            Passes.finishWindow();
            try (MemoryStack stack = MemoryStack.stackPush()) {
                blit(stack, Frames.cmd, source, image, source.width, source.height, VK12.VK_IMAGE_LAYOUT_GENERAL);
            }
        }
        Frames.submit();
    }

    /** Image to draw the frame into, or -1 when there is none this time. */
    private static int nextImage(GlTexture source) {
        PresentThread.drain();
        if (stale || createdVsync != vsync) create(source);
        if (swapchain == 0) return -1;
        int image = early;
        early = -1;
        if (image >= 0) return image;
        long start = System.nanoTime();
        image = acquire();
        if (FramePath.frameUsesWorker()) FramePath.recordAcquire(System.nanoTime() - start);
        return image;
    }

    /** Gets the image of the next frame now, unless that frame goes to the present thread. */
    static void acquireEarly() {
        if (!earlyAcquire || early >= 0 || swapchain == 0 || minimized || createdVsync != vsync || !FramePath.nextFrameAcquiresEarly(uncapped)) return;
        PresentThread.drain();
        if (!stale) early = acquire();
    }

    private static int acquire() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer index = stack.mallocInt(1);
            int result = KHRSwapchain.vkAcquireNextImageKHR(Vk.device, swapchain, ACQUIRE_NANOS, acquireSemaphores[acquireIndex], 0, index);
            if (result == VK12.VK_TIMEOUT) {
                Frames.hung = true;
                throw new IllegalStateException("GPU timeout attempting to acquire next frame");
            }
            if (result == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR || result == KHRSwapchain.VK_SUBOPTIMAL_KHR) stale = true;
            else Vk.check(result, "acquire a swapchain image");
            return result == KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR ? -1 : index.get(0);
        }
    }

    /** The semaphore of the image acquired last. Whoever takes it has to wait on it. */
    private static long takeSemaphore() {
        long semaphore = acquireSemaphores[acquireIndex];
        acquireIndex = (acquireIndex + 1) % ACQUIRE_SEMAPHORES;
        return semaphore;
    }

    /** Drops the early image. Only a wait makes its semaphore usable again. */
    private static void discardEarly() {
        early = -1;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSubmitInfo2.Buffer info = VkSubmitInfo2.calloc(1, stack).sType$Default()
                    .pWaitSemaphoreInfos(VkSemaphoreSubmitInfo.calloc(1, stack).sType$Default().semaphore(takeSemaphore())
                            .stageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR));
            VulkanHooks.beforeQueueSubmit(Vk.queue, info, stack);
            Vk.check(VulkanSync.queueSubmit(Vk.queue, info, 0), "discard a swapchain image");
        }
    }

    private static void blit(MemoryStack stack, VkCommandBuffer cmd, GlTexture source, long image, int width, int height, int layout) {
        Frames.fullBarrier(cmd);
        barrier(stack, cmd, image, 0, VK12.VK_ACCESS_TRANSFER_WRITE_BIT, VK12.VK_IMAGE_LAYOUT_UNDEFINED, VK12.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        VkImageBlit.Buffer region = VkImageBlit.calloc(1, stack);
        region.srcSubresource().aspectMask(VK12.VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        region.dstSubresource().aspectMask(VK12.VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
        int copyWidth = Math.min(width, source.width), copyHeight = Math.min(height, source.height);
        // GL's first row is the bottom one.
        region.srcOffsets(1).set(copyWidth, copyHeight, 1);
        region.dstOffsets(0).set(0, copyHeight, 0);
        region.dstOffsets(1).set(copyWidth, 0, 1);
        VK12.vkCmdBlitImage(cmd, source.image, VK12.VK_IMAGE_LAYOUT_GENERAL, image, VK12.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, region, VK12.VK_FILTER_NEAREST);
        source.lastUsed = Frames.serial;
        barrier(stack, cmd, image, VK12.VK_ACCESS_TRANSFER_WRITE_BIT, 0,
                VK12.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, layout);
    }

    private static void barrier(MemoryStack stack, VkCommandBuffer cmd, long image, long from, long to, int oldLayout, int newLayout) {
        VkImageMemoryBarrier2.Buffer barrier = VkImageMemoryBarrier2.calloc(1, stack).sType$Default()
                .srcStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_TRANSFER_BIT_KHR).srcAccessMask(from)
                .dstStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_TRANSFER_BIT_KHR).dstAccessMask(to)
                .oldLayout(oldLayout).newLayout(newLayout)
                .srcQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).image(image);
        barrier.subresourceRange().set(VK12.VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1);
        VulkanSync.pipelineBarrier(cmd, VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(barrier));
    }

    private static void create(GlTexture source) {
        release();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (acquireSemaphores[0] == 0) for (int i = 0; i < ACQUIRE_SEMAPHORES; i++) acquireSemaphores[i] = semaphore(stack);
            if (format == 0) format = pickFormat(stack);
            try {
                configure(stack, source);
            } catch (IllegalStateException e) {
                // A window that changes modes can refuse a swapchain for a moment.
                Vk.LOGGER.warn("No swapchain for this frame: {}", e.getMessage());
                release();
            }
        }
    }

    private static void configure(MemoryStack stack, GlTexture source) {
        VkSurfaceCapabilitiesKHR capabilities = VkSurfaceCapabilitiesKHR.malloc(stack);
        Vk.check(KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(Vk.physicalDevice, Vk.surface, capabilities), "read the surface size");
        int fixed = capabilities.currentExtent().width();
        width = fixed != -1 ? fixed : Math.clamp(source.width, capabilities.minImageExtent().width(), capabilities.maxImageExtent().width());
        height = fixed != -1 ? capabilities.currentExtent().height() : Math.clamp(source.height, capabilities.minImageExtent().height(), capabilities.maxImageExtent().height());
        // A minimised window has no size; keep rendering without presenting.
        if (width == 0 || height == 0) return;
        int mode = presentMode(stack);
        uncapped = mode == KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR || mode == KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR;
        int count = Math.max(3, capabilities.minImageCount()) + (uncapped ? 1 : 0);
        if (capabilities.maxImageCount() != 0) count = Math.min(count, capabilities.maxImageCount());
        VkSwapchainCreateInfoKHR info = VkSwapchainCreateInfoKHR.calloc(stack).sType$Default().surface(Vk.surface).minImageCount(count)
                .imageFormat(format).imageColorSpace(KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR).imageArrayLayers(1)
                .imageUsage(VK12.VK_IMAGE_USAGE_TRANSFER_DST_BIT).preTransform(capabilities.currentTransform())
                .compositeAlpha(KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR).presentMode(mode).clipped(true);
        info.imageExtent().set(width, height);
        LongBuffer handle = stack.mallocLong(1);
        VulkanHooks.beforeCreateSwapchain(Vk.device, info, stack);
        Vk.check(KHRSwapchain.vkCreateSwapchainKHR(Vk.device, info, null, handle), "create the swapchain");
        swapchain = handle.get(0);
        VulkanHooks.afterCreateSwapchain(Vk.device, swapchain, stack);
        IntBuffer imageCount = stack.mallocInt(1);
        Vk.check(KHRSwapchain.vkGetSwapchainImagesKHR(Vk.device, swapchain, imageCount, null), "list swapchain images");
        LongBuffer list = stack.mallocLong(imageCount.get(0));
        Vk.check(KHRSwapchain.vkGetSwapchainImagesKHR(Vk.device, swapchain, imageCount, list), "list swapchain images");
        images = new long[imageCount.get(0)];
        presentSemaphores = new long[images.length];
        for (int i = 0; i < images.length; i++) {
            images[i] = list.get(i);
            presentSemaphores[i] = semaphore(stack);
        }
        createdVsync = vsync;
        stale = false;
        PresentPace.reset();
    }

    private static long semaphore(MemoryStack stack) {
        LongBuffer out = stack.mallocLong(1);
        Vk.check(VK12.vkCreateSemaphore(Vk.device, VkSemaphoreCreateInfo.calloc(stack).sType$Default(), null, out), "create a semaphore");
        return out.get(0);
    }

    private static int pickFormat(MemoryStack stack) {
        IntBuffer count = stack.mallocInt(1);
        Vk.check(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(Vk.physicalDevice, Vk.surface, count, null), "list surface formats");
        try (VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(count.get(0))) {
            Vk.check(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(Vk.physicalDevice, Vk.surface, count, formats), "list surface formats");
            for (int i = 0; i < count.get(0); i++) {
                int candidate = formats.get(i).format();
                if (formats.get(i).colorSpace() == KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
                        && (candidate == VK12.VK_FORMAT_B8G8R8A8_UNORM || candidate == VK12.VK_FORMAT_R8G8B8A8_UNORM))
                    return candidate;
            }
        }
        throw new IllegalStateException("The window has no 8-bit sRGB swapchain format");
    }

    private static int presentMode(MemoryStack stack) {
        IntBuffer count = stack.mallocInt(1);
        Vk.check(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(Vk.physicalDevice, Vk.surface, count, null), "list present modes");
        IntBuffer modes = stack.mallocInt(count.get(0));
        Vk.check(KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR(Vk.physicalDevice, Vk.surface, count, modes), "list present modes");
        int best = KHRSurface.VK_PRESENT_MODE_FIFO_KHR;
        for (int i = 0; i < count.get(0); i++) {
            if (modes.get(i) == (vsync ? KHRSurface.VK_PRESENT_MODE_FIFO_RELAXED_KHR : KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR)) return modes.get(i);
            if (!vsync && modes.get(i) == KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR) best = modes.get(i);
        }
        return best;
    }

    /** The window changed size, so the next present recreates the swapchain. */
    public static void resized() {
        stale = true;
    }

    /** Lets go of the window until the next present. In exclusive fullscreen Windows shows the desktop only after that. */
    public static void release() {
        if (swapchain == 0) return;
        PresentThread.drain();
        if (early >= 0) discardEarly();
        Frames.waitIdle();
        VulkanHooks.beforeDestroySwapchain(Vk.device, swapchain);
        KHRSwapchain.vkDestroySwapchainKHR(Vk.device, swapchain, null);
        for (long semaphore : presentSemaphores) VK12.vkDestroySemaphore(Vk.device, semaphore, null);
        presentSemaphores = new long[0];
        swapchain = 0;
        stale = true;
    }

    /** Waits until no other thread uses the queue. */
    static void drain() {
        PresentThread.drain();
    }

    static void destroy() {
        PresentThread.stop();
        MacPresenter.release();
        release();
        FramePath.reset();
        for (int i = 0; i < ACQUIRE_SEMAPHORES; i++) {
            if (acquireSemaphores[i] != 0) VK12.vkDestroySemaphore(Vk.device, acquireSemaphores[i], null);
            acquireSemaphores[i] = 0;
        }
        format = 0;
    }
}
