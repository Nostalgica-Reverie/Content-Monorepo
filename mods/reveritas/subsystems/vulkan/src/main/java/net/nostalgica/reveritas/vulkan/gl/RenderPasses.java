package net.nostalgica.reveritas.vulkan.gl;

import java.nio.LongBuffer;
import java.util.HashMap;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkAttachmentDescription;
import org.lwjgl.vulkan.VkAttachmentReference;
import org.lwjgl.vulkan.VkClearDepthStencilValue;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineRenderingCreateInfoKHR;
import org.lwjgl.vulkan.VkRenderPassBeginInfo;
import org.lwjgl.vulkan.VkRenderPassCreateInfo;
import org.lwjgl.vulkan.VkRenderingAttachmentInfo;
import org.lwjgl.vulkan.VkRenderingInfo;
import org.lwjgl.vulkan.VkSubpassDescription;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Render pass and framebuffer objects for drivers without dynamic rendering. */
public final class RenderPasses {
    // A key is the format id above these bits. The lowest eight tell which colors start with a clear.
    private static final int DEPTH_CLEAR = 1 << 8, STENCIL_CLEAR = 1 << 9, DEPTH_GENERAL = 1 << 10, FORMAT_SHIFT = 11;

    private static final HashMap<Integer, Long> CACHE = new HashMap<>();

    private RenderPasses() {
    }

    public static void destroy() {
        for (long renderPass : CACHE.values()) VK12.vkDestroyRenderPass(Vk.device, renderPass, null);
        CACHE.clear();
    }

    /** Tells a pipeline which attachments it draws to. */
    static void describe(MemoryStack stack, VkGraphicsPipelineCreateInfo.Buffer info, int formatId, GlFramebuffers.Formats formats) {
        if (!Vk.dynamicRendering) {
            // Load operations and layouts do not matter for compatibility, so this fits every pass with these formats.
            info.renderPass(get(formatId << FORMAT_SHIFT, formats));
            return;
        }
        info.pNext(VkPipelineRenderingCreateInfoKHR.calloc(stack).sType$Default()
                .colorAttachmentCount(formats.color().length).pColorAttachmentFormats(stack.ints(formats.color()))
                .depthAttachmentFormat(formats.depth()).stencilAttachmentFormat(formats.stencil()));
    }

    /** Does what vkCmdBeginRendering does with {@code info}. */
    static void begin(VkCommandBuffer cmd, int formatId, VkRenderingInfo info) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int key = formatId << FORMAT_SHIFT, count = info.colorAttachmentCount();
            LongBuffer views = stack.mallocLong(count + 1);
            VkClearValue.Buffer clears = VkClearValue.calloc(count + 1, stack);
            VkRenderingAttachmentInfo.Buffer colors = info.pColorAttachments();
            for (int i = 0; i < count; i++) {
                VkRenderingAttachmentInfo color = colors.get(i);
                if (color.imageView() == 0) continue;
                if (clears(color)) key |= 1 << i;
                clears.get(views.position()).set(color.clearValue());
                views.put(color.imageView());
            }
            VkRenderingAttachmentInfo depth = info.pDepthAttachment(), stencil = info.pStencilAttachment(), either = depth != null ? depth : stencil;
            if (either != null) {
                VkClearDepthStencilValue clear = clears.get(views.position()).depthStencil();
                if (depth != null && clears(depth)) {
                    key |= DEPTH_CLEAR;
                    clear.depth(depth.clearValue().depthStencil().depth());
                }
                if (stencil != null && clears(stencil)) {
                    key |= STENCIL_CLEAR;
                    clear.stencil(stencil.clearValue().depthStencil().stencil());
                }
                if (either.imageLayout() == VK12.VK_IMAGE_LAYOUT_GENERAL) key |= DEPTH_GENERAL;
                views.put(either.imageView());
            }
            clears.limit(views.position());
            long renderPass = get(key, GlFramebuffers.formats(formatId));
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateFramebuffer(Vk.device, VkFramebufferCreateInfo.calloc(stack).sType$Default().renderPass(renderPass).pAttachments(views.flip())
                    .width(info.renderArea().extent().width()).height(info.renderArea().extent().height()).layers(1), null, out), "create a framebuffer");
            long framebuffer = out.get(0);
            Frames.defer(() -> VK12.vkDestroyFramebuffer(Vk.device, framebuffer, null));
            VK12.vkCmdBeginRenderPass(cmd, VkRenderPassBeginInfo.calloc(stack).sType$Default().renderPass(renderPass).framebuffer(framebuffer)
                    .renderArea(info.renderArea()).pClearValues(clears), VK12.VK_SUBPASS_CONTENTS_INLINE);
        }
    }

    private static boolean clears(VkRenderingAttachmentInfo info) {
        return info.loadOp() == VK12.VK_ATTACHMENT_LOAD_OP_CLEAR;
    }

    private static synchronized long get(int key, GlFramebuffers.Formats formats) {
        Long known = CACHE.get(key);
        if (known == null) CACHE.put(key, known = create(key, formats));
        return known;
    }

    private static long create(int key, GlFramebuffers.Formats formats) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int count = formats.color().length, used = 0;
            VkAttachmentDescription.Buffer attachments = VkAttachmentDescription.calloc(count + 1, stack);
            VkAttachmentReference.Buffer colors = VkAttachmentReference.calloc(count, stack);
            for (int i = 0; i < count; i++) {
                if (formats.color()[i] == 0) {
                    colors.get(i).attachment(VK12.VK_ATTACHMENT_UNUSED);
                    continue;
                }
                colors.get(i).attachment(used).layout(VK12.VK_IMAGE_LAYOUT_GENERAL);
                attachment(attachments.get(used++), formats.color()[i], VK12.VK_IMAGE_LAYOUT_GENERAL, (key >> i & 1) != 0, false);
            }
            VkSubpassDescription.Buffer subpass = VkSubpassDescription.calloc(1, stack).pipelineBindPoint(VK12.VK_PIPELINE_BIND_POINT_GRAPHICS)
                    .colorAttachmentCount(count).pColorAttachments(colors);
            int depth = Math.max(formats.depth(), formats.stencil());
            if (depth != 0) {
                int layout = (key & DEPTH_GENERAL) != 0 ? VK12.VK_IMAGE_LAYOUT_GENERAL : VK12.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
                subpass.pDepthStencilAttachment(VkAttachmentReference.calloc(stack).attachment(used).layout(layout));
                attachment(attachments.get(used++), depth, layout, (key & DEPTH_CLEAR) != 0, (key & STENCIL_CLEAR) != 0);
            }
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateRenderPass(Vk.device, VkRenderPassCreateInfo.calloc(stack).sType$Default().pAttachments(attachments.limit(used)).pSubpasses(subpass), null, out),
                    "create a render pass");
            return out.get(0);
        }
    }

    /** Keeps the layout, because {@link Passes} records every transition itself. */
    private static void attachment(VkAttachmentDescription info, int format, int layout, boolean clear, boolean clearStencil) {
        info.format(format).samples(VK12.VK_SAMPLE_COUNT_1_BIT).initialLayout(layout).finalLayout(layout)
                .loadOp(clear ? VK12.VK_ATTACHMENT_LOAD_OP_CLEAR : VK12.VK_ATTACHMENT_LOAD_OP_LOAD).storeOp(VK12.VK_ATTACHMENT_STORE_OP_STORE)
                .stencilLoadOp(clearStencil ? VK12.VK_ATTACHMENT_LOAD_OP_CLEAR : VK12.VK_ATTACHMENT_LOAD_OP_LOAD).stencilStoreOp(VK12.VK_ATTACHMENT_STORE_OP_STORE);
    }
}
