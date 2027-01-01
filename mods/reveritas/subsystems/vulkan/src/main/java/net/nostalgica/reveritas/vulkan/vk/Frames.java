package net.nostalgica.reveritas.vulkan.vk;

import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandBufferSubmitInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkMemoryBarrier2;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreSubmitInfo;
import org.lwjgl.vulkan.VkSemaphoreTypeCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreWaitInfo;
import org.lwjgl.vulkan.VkSubmitInfo2;
import net.nostalgica.reveritas.vulkan.gl.GlQueries;
import net.nostalgica.reveritas.vulkan.gl.GlState;
import net.nostalgica.reveritas.vulkan.gl.Passes;

public final class Frames {
    public static int inFlight = 2;
    static final long HANG_NANOS = 5_000_000_000L;

    private static final class Slot {
        long pool;
        VkCommandBuffer main;
        VkCommandBuffer upload;
        VkCommandBuffer present;
        long serial;
        boolean uploads;
        long wait, signal;
        final ArrayList<Runnable> deferred = new ArrayList<>();
    }

    public static long serial = 1;
    public static VkCommandBuffer cmd;

    public static boolean hung;

    private static final ArrayDeque<Slot> PENDING = new ArrayDeque<>();
    private static final ArrayDeque<Slot> FREE = new ArrayDeque<>();
    private static final long[] FRAME_SERIALS = new long[4];
    private static int frameIndex;
    private static Slot slot;
    private static Slot handedOff;
    private static final Runnable SUBMIT_AND_PRESENT = Frames::submitAndPresent;
    private static boolean uploadOpen;
    private static long timeline;
    private static long completed;

    private Frames() {
    }

    static void init() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            VkSemaphoreTypeCreateInfo type = VkSemaphoreTypeCreateInfo.calloc(stack).sType$Default().semaphoreType(VK12.VK_SEMAPHORE_TYPE_TIMELINE);
            Vk.check(VK12.vkCreateSemaphore(Vk.device, VkSemaphoreCreateInfo.calloc(stack).sType$Default().pNext(type.address()), null, out), "create the timeline");
            timeline = out.get(0);
        }
        begin();
    }

    private static Slot newSlot() {
        Slot created = new Slot();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer pool = stack.mallocLong(1);
            Vk.check(VK12.vkCreateCommandPool(Vk.device, VkCommandPoolCreateInfo.calloc(stack).sType$Default()
                    .flags(VK12.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT).queueFamilyIndex(Vk.queueFamily), null, pool), "create a command pool");
            created.pool = pool.get(0);
            PointerBuffer buffers = stack.mallocPointer(3);
            Vk.check(VK12.vkAllocateCommandBuffers(Vk.device, VkCommandBufferAllocateInfo.calloc(stack).sType$Default()
                    .commandPool(created.pool).commandBufferCount(3), buffers), "allocate command buffers");
            created.main = new VkCommandBuffer(buffers.get(0), Vk.device);
            created.upload = new VkCommandBuffer(buffers.get(1), Vk.device);
            created.present = new VkCommandBuffer(buffers.get(2), Vk.device);
        }
        return created;
    }

    private static void begin() {
        slot = FREE.poll();
        if (slot == null) slot = newSlot();
        slot.serial = serial;
        cmd = slot.main;
        start(cmd);
        uploadOpen = false;
        GlState.invalidate();
    }

    private static void start(VkCommandBuffer buffer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Vk.check(VK12.vkBeginCommandBuffer(buffer, VkCommandBufferBeginInfo.calloc(stack).sType$Default()
                    .flags(VK12.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)), "begin a command buffer");
        }
    }

    public static VkCommandBuffer uploadCmd() {
        if (!uploadOpen) {
            start(slot.upload);
            uploadOpen = true;
            fullBarrier(slot.upload);
        }
        return slot.upload;
    }

    static VkCommandBuffer presentCmd() {
        start(slot.present);
        return slot.present;
    }

    public static void fullBarrier(VkCommandBuffer buffer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkMemoryBarrier2.Buffer barrier = VkMemoryBarrier2.calloc(1, stack).sType$Default()
                    .srcStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR)
                    .srcAccessMask(KHRSynchronization2.VK_ACCESS_2_MEMORY_WRITE_BIT_KHR)
                    .dstStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR)
                    .dstAccessMask(KHRSynchronization2.VK_ACCESS_2_MEMORY_READ_BIT_KHR | KHRSynchronization2.VK_ACCESS_2_MEMORY_WRITE_BIT_KHR);
            VulkanSync.pipelineBarrier(buffer, VkDependencyInfo.calloc(stack).sType$Default().pMemoryBarriers(barrier));
        }
    }

    public static void submit() {
        submit(0, 0);
    }

    static void submit(long wait, long signal) {
        Passes.end();
        GlQueries.suspend();
        if (uploadOpen) {
            fullBarrier(slot.upload);
            Vk.check(VK12.vkEndCommandBuffer(slot.upload), "end the upload commands");
        }
        Vk.check(VK12.vkEndCommandBuffer(cmd), "end the commands");
        slot.uploads = uploadOpen;
        slot.wait = wait;
        slot.signal = signal;
        if (wait == 0) {
            PresentThread.drain();
            queue(slot);
        } else {
            Vk.check(VK12.vkEndCommandBuffer(slot.present), "end the present commands");
            handedOff = slot;
            PresentThread.handOff(SUBMIT_AND_PRESENT);
        }
        PENDING.add(slot);
        serial++;
        reclaim();
        begin();
        GlQueries.resume();
    }

    private static void submitAndPresent() {
        queue(handedOff);
        Swapchain.queuePresent();
    }

    /** Runs on the present thread for frames it got, so it reads nothing that the render thread changes meanwhile. */
    private static void queue(Slot slot) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferSubmitInfo.Buffer buffers = VkCommandBufferSubmitInfo.calloc(slot.uploads ? 2 : 1, stack);
            if (slot.uploads) buffers.get(0).sType$Default().commandBuffer(slot.upload);
            buffers.get(slot.uploads ? 1 : 0).sType$Default().commandBuffer(slot.main);
            VkSemaphoreSubmitInfo.Buffer signals = VkSemaphoreSubmitInfo.calloc(slot.signal == 0 ? 1 : 2, stack);
            signals.get(0).sType$Default().semaphore(timeline).value(slot.serial).stageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR);
            if (slot.signal != 0) signals.get(1).sType$Default().semaphore(slot.signal).stageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR);
            VkSubmitInfo2.Buffer info = VkSubmitInfo2.calloc(slot.wait == 0 ? 1 : 2, stack);
            info.get(0).sType$Default().pCommandBufferInfos(buffers);
            VkSubmitInfo2 last = info.get(info.capacity() - 1).sType$Default().pSignalSemaphoreInfos(signals);
            if (slot.wait != 0) {
                last.pCommandBufferInfos(VkCommandBufferSubmitInfo.calloc(1, stack).sType$Default().commandBuffer(slot.present));
                last.pWaitSemaphoreInfos(VkSemaphoreSubmitInfo.calloc(1, stack).sType$Default().semaphore(slot.wait)
                        .stageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_TRANSFER_BIT_KHR));
            }
            VulkanHooks.beforeQueueSubmit(Vk.queue, info, stack);
            Vk.check(VulkanSync.queueSubmit(Vk.queue, info, 0), "submit");
        }
    }

    private static void reclaim() {
        long done = completed();
        while (!PENDING.isEmpty() && PENDING.peek().serial <= done) {
            Slot finished = PENDING.poll();
            for (int i = 0; i < finished.deferred.size(); i++) finished.deferred.get(i).run();
            finished.deferred.clear();
            Vk.check(VK12.vkResetCommandPool(Vk.device, finished.pool, 0), "reset a command pool");
            FREE.add(finished);
        }
        BackgroundDestroyer.flush();
    }

    public static long completed() {
        if (completed < serial - 1) {
            long done = finished();
            completed = PresentThread.busy() ? Math.min(done, serial - 2) : done;
        }
        return completed;
    }

    public static boolean reached(long target) {
        return finished() >= target;
    }

    static long finished() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer value = stack.mallocLong(1);
            Vk.check(VK12.vkGetSemaphoreCounterValue(Vk.device, timeline, value), "read the timeline");
            return value.get(0);
        }
    }

    public static boolean waitFor(long target, long timeoutNanos) {
        if (target >= serial) submit();
        if (completed >= target) return true;
        // The newest submission may not have reached the queue yet, and never does when the present thread failed.
        if (target == serial - 1) PresentThread.drain();
        if (!await(target, timeoutNanos)) return false;
        completed = Math.max(completed, target);
        return true;
    }

    public static void finish(long target) {
        if (waitFor(target, HANG_NANOS)) return;
        hung = true;
        throw new IllegalStateException("The GPU did not finish its work within " + HANG_NANOS / 1_000_000_000 + " seconds");
    }

    static boolean await(long target, long timeoutNanos) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int result = VK12.vkWaitSemaphores(Vk.device, VkSemaphoreWaitInfo.calloc(stack).sType$Default().semaphoreCount(1)
                    .pSemaphores(stack.longs(timeline)).pValues(stack.longs(target)), timeoutNanos);
            Vk.check(result, "wait for the GPU");
            return result != VK12.VK_TIMEOUT;
        }
    }

    static void waitIdle() {
        PresentThread.drain();
        if (hung) throw new IllegalStateException("The GPU stopped answering");
        VK12.vkQueueWaitIdle(Vk.queue);
    }

    public static void defer(Runnable action) {
        slot.deferred.add(action);
    }

    public static void present() {
        if (Vk.surface == 0) submit();
        else Swapchain.present();
        FRAME_SERIALS[frameIndex] = serial - 1;
        frameIndex = (frameIndex + 1) % inFlight;
        long start = System.nanoTime();
        finish(FRAME_SERIALS[frameIndex]);
        long now = System.nanoTime();
        FramePath.recordGpuWait(now - start);
        reclaim();
        FramePath.frameSubmitted(now);
        Swapchain.acquireEarly();
    }

    static void destroy() {
        completed = serial;
        PENDING.add(slot);
        for (Slot pending : PENDING) for (Runnable action : new ArrayList<>(pending.deferred)) action.run();
        BackgroundDestroyer.drain();
        FREE.addAll(PENDING);
        for (Slot free : FREE) VK12.vkDestroyCommandPool(Vk.device, free.pool, null);
        VK12.vkDestroySemaphore(Vk.device, timeline, null);
        PENDING.clear();
        FREE.clear();
        slot = null;
        cmd = null;
        serial = 1;
        completed = 0;
    }
}
