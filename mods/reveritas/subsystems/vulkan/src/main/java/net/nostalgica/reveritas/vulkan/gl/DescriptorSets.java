package net.nostalgica.reveritas.vulkan.gl;

import java.nio.LongBuffer;
import java.util.ArrayDeque;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Transient descriptor sets for drivers without push descriptors. */
final class DescriptorSets {
    private static final int SETS = 1024;
    private static final ArrayDeque<Long> FREE = new ArrayDeque<>();
    private static long pool;
    private static long poolSerial;

    private DescriptorSets() {
    }

    static void bind(VkCommandBuffer cmd, GlProgram program, long data) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (poolSerial != Frames.serial) nextPool(stack);
            LongBuffer set = stack.mallocLong(1);
            VkDescriptorSetAllocateInfo info = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool).pSetLayouts(stack.longs(program.setLayout));
            if (VK12.vkAllocateDescriptorSets(Vk.device, info, set) < 0) {
                nextPool(stack);
                Vk.check(VK12.vkAllocateDescriptorSets(Vk.device, info.descriptorPool(pool), set), "allocate a descriptor set");
            }
            VK12.vkUpdateDescriptorSetWithTemplate(Vk.device, set.get(0), program.updateTemplate, data);
            VK12.vkCmdBindDescriptorSets(cmd, VK12.VK_PIPELINE_BIND_POINT_GRAPHICS, program.pipelineLayout, 0, set, null);
        }
    }

    private static void nextPool(MemoryStack stack) {
        Long next = FREE.poll();
        if (next == null) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(4, stack);
            sizes.get(0).type(VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER).descriptorCount(SETS * 4);
            sizes.get(1).type(VK12.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(SETS * 4);
            sizes.get(2).type(VK12.VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER).descriptorCount(SETS);
            sizes.get(3).type(VK12.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(SETS);
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateDescriptorPool(Vk.device, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(SETS).pPoolSizes(sizes), null, out), "create a descriptor pool");
            next = out.get(0);
        }
        long created = next;
        pool = created;
        poolSerial = Frames.serial;
        Frames.defer(() -> {
            VK12.vkResetDescriptorPool(Vk.device, created, 0);
            FREE.add(created);
        });
    }
}
