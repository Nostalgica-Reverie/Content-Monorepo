package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import org.lwjgl.opengl.GL12C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;
import org.lwjgl.vulkan.KHRDynamicRendering;
import org.lwjgl.vulkan.KHRSynchronization2;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkClearAttachment;
import org.lwjgl.vulkan.VkClearColorValue;
import org.lwjgl.vulkan.VkClearDepthStencilValue;
import org.lwjgl.vulkan.VkClearRect;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkImageMemoryBarrier2;
import org.lwjgl.vulkan.VkImageSubresourceRange;
import org.lwjgl.vulkan.VkRenderingAttachmentInfo;
import org.lwjgl.vulkan.VkRenderingAttachmentInfoKHR;
import org.lwjgl.vulkan.VkRenderingInfoKHR;
import net.nostalgica.celeritas.vulkan.vk.Frames;
import net.nostalgica.celeritas.vulkan.vk.Vk;
import net.nostalgica.celeritas.vulkan.vk.VulkanSync;

/**
 * Rendering passes on the draw framebuffer.
 *
 * <p>Clears are kept in the texture ({@link GlTexture#pendingClear}) until something touches it, so the usual
 * bind-clear-draw sequence becomes the load operation of one pass. An attachment of the active pass never has a
 * pending clear for the planes that pass uses.
 */
public final class Passes {
    private static final int ALPHA = 8;
    private static final int[] OPAQUE = {0, 0, 0, Float.floatToRawIntBits(1f)};

    public static boolean active;
    /** Number of the active or last pass, see {@link GlTexture#pass}. */
    static int id;

    private static GlFramebuffer target;
    private static int targetVersion, targetStorage;
    private static int targetFormats = -1, targetWidth, targetHeight;
    /** Whether the main command buffer (or an earlier submission) wrote something no barrier has covered yet. */
    private static boolean written = true;
    /** Texture that already caused a restart because it was sampled while attached. */
    private static GlTexture feedback;

    private static final VkRenderingInfoKHR INFO = VkRenderingInfoKHR.calloc().sType$Default().layerCount(1);
    private static final VkRenderingAttachmentInfoKHR.Buffer COLORS = VkRenderingAttachmentInfoKHR.calloc(GlFramebuffer.MAX_COLOR);
    private static final VkRenderingAttachmentInfoKHR DEPTH = VkRenderingAttachmentInfoKHR.calloc();
    private static final VkRenderingAttachmentInfoKHR STENCIL = VkRenderingAttachmentInfoKHR.calloc();
    private static final VkClearAttachment.Buffer CLEARS = VkClearAttachment.calloc(GlFramebuffer.MAX_COLOR + 1);
    private static final VkClearRect.Buffer RECT = VkClearRect.calloc(1).layerCount(1);

    static {
        for (int i = 0; i < GlFramebuffer.MAX_COLOR; i++) prepare(COLORS.get(i));
        prepare(DEPTH);
        prepare(STENCIL);
    }

    private static void prepare(VkRenderingAttachmentInfo info) {
        info.sType$Default().storeOp(VK12.VK_ATTACHMENT_STORE_OP_STORE);
    }

    private Passes() {
    }

    /** Whether the next draw lands in the active pass. */
    static boolean current() {
        return active && GlState.drawFramebuffer == target && target.version == targetVersion && targetStorage == GlFramebuffers.storageVersion;
    }

    /** Starts or restarts rendering so that the next draw lands in GlState.drawFramebuffer. Applies pending clears. */
    public static void ensure() {
        GlDraw.flushHeld();
        GlFramebuffer framebuffer = GlState.drawFramebuffer;
        if (active) {
            if (framebuffer == target && framebuffer.version == targetVersion && targetStorage == GlFramebuffers.storageVersion) return;
            end();
        }
        begin(framebuffer);
    }

    /** Ends rendering if active. Needed before any transfer, barrier or submission on the main command buffer. */
    public static void end() {
        if (active) {
            GlDraw.flushHeld();
            active = false;
            written = true;
            if (Vk.dynamicRendering) KHRDynamicRendering.vkCmdEndRenderingKHR(Frames.cmd);
            else VK12.vkCmdEndRenderPass(Frames.cmd);
        }
        PixelTransfer.flush();
    }

    /** Main command buffer outside a pass, with every earlier write visible. The caller records one transfer. */
    static VkCommandBuffer transfer() {
        end();
        if (written) Frames.fullBarrier(Frames.cmd);
        written = true;
        return Frames.cmd;
    }

    /** As {@link #transfer()}, for a command that reads or writes {@code texture}. */
    static VkCommandBuffer transfer(GlTexture texture) {
        VkCommandBuffer cmd = transfer();
        transition(cmd, texture, VK12.VK_IMAGE_LAYOUT_GENERAL);
        texture.lastUsed = Frames.serial;
        return cmd;
    }

    /**
     * Changes the layout of the whole image. Depth attachments leave the general layout because Intel's driver turns
     * hierarchical depth off in it.
     */
    static void transition(VkCommandBuffer cmd, GlTexture texture, int layout) {
        if (texture.layout == layout) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageMemoryBarrier2.Buffer barrier = VkImageMemoryBarrier2.calloc(1, stack).sType$Default()
                    .srcStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR)
                    .srcAccessMask(KHRSynchronization2.VK_ACCESS_2_MEMORY_WRITE_BIT_KHR)
                    .dstStageMask(KHRSynchronization2.VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT_KHR)
                    .dstAccessMask(KHRSynchronization2.VK_ACCESS_2_MEMORY_READ_BIT_KHR | KHRSynchronization2.VK_ACCESS_2_MEMORY_WRITE_BIT_KHR)
                    .oldLayout(texture.layout).newLayout(layout)
                    .srcQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK12.VK_QUEUE_FAMILY_IGNORED).image(texture.image);
            barrier.subresourceRange().set(texture.format.planes(), 0, texture.levels, 0, texture.layers);
            VulkanSync.pipelineBarrier(cmd, VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(barrier));
        }
        texture.layout = layout;
    }

    /** Completes the default framebuffer for presenting. */
    public static void finishWindow() {
        if (Platform.get() == Platform.MACOSX) {
            // The macOS compositor blends by the alpha that the game leaves behind, even for layers marked opaque.
            GlFramebuffer window = GlState.defaultFramebuffer, bound = GlState.drawFramebuffer;
            GlState.drawFramebuffer = window;
            ensure();
            PixelDraw.clear(window.formatId, 1, ALPHA, OPAQUE, 0, 0, 0, 0, window.width, window.height);
            GlState.drawFramebuffer = bound;
        }
        end();
        flushClear(GlState.defaultFramebuffer.color[0]);
    }

    /** Whether the active pass renders to the texture. */
    static boolean renders(GlTexture texture) {
        return active && texture.pass == id;
    }

    /** Must be called when a texture gets bound to descriptors, before {@link #ensure}. */
    public static void beforeSample(GlTexture texture) {
        if (texture.pendingClear != 0) flushClear(texture);
        // Sampling an attachment is undefined in GL, but reading depth with depth writes off works everywhere. One restart
        // shows what was drawn before; repeating it for every draw would cost a pass break each.
        if (active && texture.pass == id && texture != feedback && target == GlState.drawFramebuffer) {
            end();
            feedback = texture;
        }
        if (texture.format == null || texture.format.planes() == PixelFormats.COLOR) return;
        GlFramebuffer framebuffer = GlState.drawFramebuffer;
        if (texture == GlFramebuffers.depthAttachment(framebuffer) || texture == GlFramebuffers.stencilAttachment(framebuffer)) texture.feedback = true;
        general(texture);
    }

    /** Puts a former depth attachment back into the general layout. */
    static void general(GlTexture texture) {
        if (texture.image == 0 || texture.layout == VK12.VK_IMAGE_LAYOUT_GENERAL) return;
        if (texture.lastUsed < Frames.serial) PixelTransfer.uploadCmd(texture);
        else transfer(texture);
    }

    /** glTextureBarrier: later draws may sample what the current pass rendered. */
    static void textureBarrier() {
        end();
        feedback = null;
    }

    private static void begin(GlFramebuffer framebuffer) {
        GlFramebuffers.update(framebuffer);
        int count = GlFramebuffers.formats(framebuffer.formatId).color().length;
        for (int i = 0; i < count; i++) {
            GlTexture texture = GlFramebuffers.colorAttachment(framebuffer, i);
            if (texture != null) settle(texture, PixelFormats.COLOR, framebuffer.colorLevel[framebuffer.drawBuffers[i]], framebuffer.colorLayer[framebuffer.drawBuffers[i]]);
        }
        GlTexture depth = GlFramebuffers.depthAttachment(framebuffer);
        GlTexture stencil = GlFramebuffers.stencilAttachment(framebuffer);
        if (depth != null) settle(depth, PixelFormats.DEPTH, framebuffer.depthLevel, framebuffer.depthLayer);
        if (stencil != null) settle(stencil, PixelFormats.STENCIL, framebuffer.depthLevel, framebuffer.depthLayer);

        PixelTransfer.flush();
        if (written) Frames.fullBarrier(Frames.cmd);
        written = false;
        if (depth != null && !depth.feedback) transition(Frames.cmd, depth, VK12.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
        if (stencil != null && !stencil.feedback) transition(Frames.cmd, stencil, VK12.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
        id++;
        if (framebuffer != target) feedback = null;

        for (int i = 0; i < count; i++) {
            GlTexture texture = GlFramebuffers.colorAttachment(framebuffer, i);
            attach(COLORS.get(i), texture, PixelFormats.COLOR, texture == null ? 0 : framebuffer.colorLevel[framebuffer.drawBuffers[i]],
                    texture == null ? 0 : framebuffer.colorLayer[framebuffer.drawBuffers[i]]);
        }
        attach(DEPTH, depth, PixelFormats.DEPTH, framebuffer.depthLevel, framebuffer.depthLayer);
        attach(STENCIL, stencil, PixelFormats.STENCIL, framebuffer.depthLevel, framebuffer.depthLayer);
        INFO.renderArea().extent().set(framebuffer.width, framebuffer.height);
        VkRenderingInfoKHR.npColorAttachments(INFO.address(), COLORS);
        VkRenderingInfoKHR.ncolorAttachmentCount(INFO.address(), count);
        INFO.pDepthAttachment(depth == null ? null : DEPTH).pStencilAttachment(stencil == null ? null : STENCIL);
        if (Vk.dynamicRendering) KHRDynamicRendering.vkCmdBeginRenderingKHR(Frames.cmd, INFO);
        else RenderPasses.begin(Frames.cmd, framebuffer.formatId, INFO);

        active = true;
        target = framebuffer;
        targetVersion = framebuffer.version;
        targetStorage = GlFramebuffers.storageVersion;
        if (framebuffer.formatId != targetFormats || framebuffer.width != targetWidth || framebuffer.height != targetHeight) {
            targetFormats = framebuffer.formatId;
            targetWidth = framebuffer.width;
            targetHeight = framebuffer.height;
            GlState.dirty |= Dirty.FRAMEBUFFER | Dirty.VIEWPORT | Dirty.SCISSOR;
            if (!Vk.dynamicRendering) GlState.dirty |= Dirty.RASTER;
        }
    }

    /** Applies pending clears that cannot become the load operation of this attachment. */
    private static void settle(GlTexture texture, int plane, int level, int layer) {
        if ((texture.pendingClear & plane) != 0 && !clearCovers(texture, level, layer)) flushClear(texture);
    }

    private static boolean clearCovers(GlTexture texture, int level, int layer) {
        return texture.clearLevel < 0 ? texture.levels == 1 && texture.layers == 1 && texture.depth == 1 : texture.clearLevel == level && texture.clearLayer == layer;
    }

    private static void attach(VkRenderingAttachmentInfo info, GlTexture texture, int plane, int level, int layer) {
        if (texture == null) {
            info.imageView(0);
            return;
        }
        info.imageView(GlTextures.attachmentView(texture, level, layer)).imageLayout(texture.layout);
        if ((texture.pendingClear & plane) != 0) {
            info.loadOp(VK12.VK_ATTACHMENT_LOAD_OP_CLEAR);
            long value = info.clearValue().address();
            if (plane == PixelFormats.COLOR) {
                for (int i = 0; i < 4; i++) memPutInt(value + i * 4L, texture.clearColor[i]);
            } else {
                memPutFloat(value, texture.clearDepth);
                memPutInt(value + 4, texture.clearStencil);
            }
            texture.pendingClear &= ~plane;
        } else {
            info.loadOp(VK12.VK_ATTACHMENT_LOAD_OP_LOAD);
        }
        texture.pass = id;
        texture.lastUsed = Frames.serial;
    }

    /** Records the pending clear of a texture that is about to be read or partly overwritten outside a pass. */
    public static void flushClear(GlTexture texture) {
        int planes = texture.pendingClear;
        if (planes == 0) return;
        VkCommandBuffer cmd = texture.lastUsed < Frames.serial ? PixelTransfer.uploadCmd(texture) : transfer(texture);
        texture.pendingClear = 0;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageSubresourceRange range = VkImageSubresourceRange.calloc(stack).aspectMask(planes);
            if (texture.clearLevel < 0) range.levelCount(texture.levels).layerCount(texture.layers);
            else range.baseMipLevel(texture.clearLevel).levelCount(1).baseArrayLayer(texture.clearLayer).layerCount(1);
            if (planes == PixelFormats.COLOR) {
                VkClearColorValue value = VkClearColorValue.malloc(stack);
                for (int i = 0; i < 4; i++) value.int32(i, texture.clearColor[i]);
                VK12.vkCmdClearColorImage(cmd, texture.image, VK12.VK_IMAGE_LAYOUT_GENERAL, value, range);
            } else {
                VkClearDepthStencilValue value = VkClearDepthStencilValue.malloc(stack).depth(texture.clearDepth).stencil(texture.clearStencil);
                VK12.vkCmdClearDepthStencilImage(cmd, texture.image, VK12.VK_IMAGE_LAYOUT_GENERAL, value, range);
            }
        }
    }

    /**
     * Clears attachments of the draw framebuffer, honouring scissor and write masks.
     *
     * @param outputs bit per draw buffer
     * @param color   four raw 32-bit values
     */
    static void clear(int outputs, boolean depth, boolean stencil, int[] color, float depthValue, int stencilValue) {
        GlFramebuffer framebuffer = GlState.drawFramebuffer;
        GlFramebuffers.update(framebuffer);
        int left = 0, bottom = 0, right = framebuffer.width, top = framebuffer.height;
        if (GlState.scissorTest) {
            left = Math.clamp(GlState.scissorX, 0, right);
            bottom = Math.clamp(GlState.scissorY, 0, top);
            right = Math.clamp((long) GlState.scissorX + GlState.scissorWidth, left, right);
            top = Math.clamp((long) GlState.scissorY + GlState.scissorHeight, bottom, top);
        }
        if (left >= right || bottom >= top) return;
        int outputCount = GlFramebuffers.formats(framebuffer.formatId).color().length;
        outputs &= (1 << outputCount) - 1;
        for (int i = 0; i < outputCount; i++) if (GlFramebuffers.colorAttachment(framebuffer, i) == null) outputs &= ~(1 << i);
        if (GlState.colorMask == 0) outputs = 0;
        GlTexture depthTexture = depth && GlState.depthMask ? GlFramebuffers.depthAttachment(framebuffer) : null;
        int stencilMask = GlState.stencilWriteMask & 255;
        GlTexture stencilTexture = stencil && stencilMask != 0 ? GlFramebuffers.stencilAttachment(framebuffer) : null;

        int maskedOutputs = GlState.colorMask != 15 ? outputs : 0;
        boolean maskedStencil = stencilTexture != null && stencilMask != 255;
        if (maskedOutputs != 0 || maskedStencil) {
            ensure();
            PixelDraw.clear(framebuffer.formatId, maskedOutputs, GlState.colorMask, color, maskedStencil ? stencilMask : 0, stencilValue, left, bottom, right - left, top - bottom);
            outputs &= ~maskedOutputs;
            if (maskedStencil) stencilTexture = null;
        }
        if (outputs == 0 && depthTexture == null && stencilTexture == null) return;

        boolean whole = right - left == framebuffer.width && top - bottom == framebuffer.height
                && !(active && target == framebuffer && targetVersion == framebuffer.version && targetStorage == GlFramebuffers.storageVersion);
        for (int i = 0; whole && i < outputCount; i++) {
            if ((outputs >> i & 1) == 0) continue;
            whole = covers(framebuffer, GlFramebuffers.colorAttachment(framebuffer, i), framebuffer.colorLevel[framebuffer.drawBuffers[i]]);
        }
        if (whole && depthTexture != null) whole = covers(framebuffer, depthTexture, framebuffer.depthLevel);
        if (whole && stencilTexture != null) whole = covers(framebuffer, stencilTexture, framebuffer.depthLevel);
        if (whole) {
            for (int i = 0; i < outputCount; i++) {
                if ((outputs >> i & 1) == 0) continue;
                GlTexture texture = GlFramebuffers.colorAttachment(framebuffer, i);
                int at = framebuffer.drawBuffers[i];
                defer(texture, PixelFormats.COLOR, framebuffer.colorLevel[at], framebuffer.colorLayer[at]);
                System.arraycopy(color, 0, texture.clearColor, 0, 4);
            }
            if (depthTexture != null) {
                defer(depthTexture, PixelFormats.DEPTH, framebuffer.depthLevel, framebuffer.depthLayer);
                depthTexture.clearDepth = depthValue;
            }
            if (stencilTexture != null) {
                defer(stencilTexture, PixelFormats.STENCIL, framebuffer.depthLevel, framebuffer.depthLayer);
                stencilTexture.clearStencil = stencilValue & 255;
            }
            return;
        }

        ensure();
        int count = 0;
        for (int i = 0; i < outputCount; i++) {
            if ((outputs >> i & 1) == 0) continue;
            VkClearAttachment clear = CLEARS.get(count++).aspectMask(PixelFormats.COLOR).colorAttachment(i);
            for (int c = 0; c < 4; c++) clear.clearValue().color().int32(c, color[c]);
        }
        int planes = (depthTexture != null ? PixelFormats.DEPTH : 0) | (stencilTexture != null ? PixelFormats.STENCIL : 0);
        if (planes != 0) CLEARS.get(count++).aspectMask(planes).clearValue().depthStencil().depth(depthValue).stencil(stencilValue & 255);
        RECT.rect().offset().set(left, bottom);
        RECT.rect().extent().set(right - left, top - bottom);
        VK12.nvkCmdClearAttachments(Frames.cmd, count, CLEARS.address(), 1, RECT.address());
    }

    /** Fills a rectangle of the first color buffer, ignoring scissor and blending. */
    static void fill(int x, int y, int width, int[] color) {
        ensure();
        int left = Math.max(x, 0), right = Math.min(x + width, target.width);
        if (left >= right || y < 0 || y >= target.height || GlFramebuffers.colorAttachment(target, 0) == null) return;
        VkClearAttachment clear = CLEARS.get(0).aspectMask(PixelFormats.COLOR).colorAttachment(0);
        for (int c = 0; c < 4; c++) clear.clearValue().color().int32(c, color[c]);
        RECT.rect().offset().set(left, y);
        RECT.rect().extent().set(right - left, 1);
        VK12.nvkCmdClearAttachments(Frames.cmd, 1, CLEARS.address(), 1, RECT.address());
    }

    private static boolean covers(GlFramebuffer framebuffer, GlTexture texture, int level) {
        // Vulkan cannot clear one slice of a 3D image outside a pass, so such a clear is never deferred.
        return texture.target != GL12C.GL_TEXTURE_3D && Math.max(1, texture.width >> level) == framebuffer.width && Math.max(1, texture.height >> level) == framebuffer.height;
    }

    /** Notes a clear of one level and layer. The caller fills in the value. */
    static void defer(GlTexture texture, int plane, int level, int layer) {
        if (renders(texture)) end();
        if (texture.pendingClear != 0 && !clearCovers(texture, level, layer)) flushClear(texture);
        texture.pendingClear |= plane;
        texture.clearLevel = level;
        texture.clearLayer = layer;
        // A texture that is bound already has to pass through beforeSample again.
        GlState.dirty |= Dirty.DESCRIPTORS;
    }
}
