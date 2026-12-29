package net.nostalgica.reveritas.vulkan.gl;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.HashMap;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkStencilOpState;
import org.lwjgl.vulkan.VkViewport;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Clears with a partial color or stencil write mask, which vkCmdClearAttachments cannot do, drawn as a rectangle. */
final class PixelDraw {
    private static final String VERTEX = """
            #version 450
            void main() {
                gl_Position = vec4(vec2(gl_VertexIndex << 1 & 2, gl_VertexIndex & 2) * 2.0 - 1.0, 0.0, 1.0);
            }
            """;

    private static long layout, vertex;
    private static final HashMap<Integer, Long> PIPELINES = new HashMap<>();

    private PixelDraw() {
    }

    // shortcut: integer color buffers ignore the write mask here, add an ivec4 shader when a mod masks one
    static void clear(int formatId, int outputs, int colorMask, int[] color, int stencilMask, int stencil, int x, int y, int width, int height) {
        int key = formatId << 13 | outputs << 5 | (outputs == 0 ? 0 : colorMask) << 1 | (stencilMask != 0 ? 1 : 0);
        Long pipeline = PIPELINES.get(key);
        if (pipeline == null) PIPELINES.put(key, pipeline = create(formatId, outputs, colorMask, stencilMask != 0));
        VkCommandBuffer cmd = Frames.cmd;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VK12.vkCmdBindPipeline(cmd, VK12.VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
            VK12.vkCmdSetViewport(cmd, 0, VkViewport.calloc(1, stack).x(x).y(y).width(width).height(height).maxDepth(1f));
            VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
            scissor.offset().set(x, y);
            scissor.extent().set(width, height);
            VK12.vkCmdSetScissor(cmd, 0, scissor);
            VK12.vkCmdSetStencilWriteMask(cmd, VK12.VK_STENCIL_FACE_FRONT_AND_BACK, stencilMask);
            VK12.vkCmdSetStencilReference(cmd, VK12.VK_STENCIL_FACE_FRONT_AND_BACK, stencil & 255);
            VK12.vkCmdPushConstants(cmd, layout, VK12.VK_SHADER_STAGE_FRAGMENT_BIT, 0, stack.ints(color[0], color[1], color[2], color[3]));
        }
        VK12.vkCmdDraw(cmd, 3, 1, 0, 0);
        GlState.invalidate();
    }

    private static long create(int formatId, int outputs, int colorMask, boolean stencil) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            if (layout == 0) {
                VkPushConstantRange.Buffer range = VkPushConstantRange.calloc(1, stack).stageFlags(VK12.VK_SHADER_STAGE_FRAGMENT_BIT).size(16);
                Vk.check(VK12.vkCreatePipelineLayout(Vk.device, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pPushConstantRanges(range), null, out), "create a pipeline layout");
                layout = out.get(0);
                vertex = module(VERTEX, Shaderc.shaderc_glsl_vertex_shader);
            }
            long fragment = module(fragment(outputs), Shaderc.shaderc_glsl_fragment_shader);
            VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(2, stack);
            stages.get(0).sType$Default().stage(VK12.VK_SHADER_STAGE_VERTEX_BIT).module(vertex).pName(stack.UTF8("main"));
            stages.get(1).sType$Default().stage(VK12.VK_SHADER_STAGE_FRAGMENT_BIT).module(fragment).pName(stack.UTF8("main"));
            int colors = GlFramebuffers.formats(formatId).color().length;
            VkPipelineColorBlendAttachmentState.Buffer blends = VkPipelineColorBlendAttachmentState.calloc(colors, stack);
            for (int i = 0; i < colors; i++) if ((outputs >> i & 1) != 0) blends.get(i).colorWriteMask(colorMask);
            VkPipelineDepthStencilStateCreateInfo depthStencil = VkPipelineDepthStencilStateCreateInfo.calloc(stack).sType$Default().stencilTestEnable(stencil).maxDepthBounds(1f);
            for (VkStencilOpState side : new VkStencilOpState[]{depthStencil.front(), depthStencil.back()}) {
                side.failOp(VK12.VK_STENCIL_OP_REPLACE).passOp(VK12.VK_STENCIL_OP_REPLACE).depthFailOp(VK12.VK_STENCIL_OP_REPLACE)
                        .compareOp(VK12.VK_COMPARE_OP_ALWAYS).compareMask(255);
            }
            VkGraphicsPipelineCreateInfo.Buffer info = VkGraphicsPipelineCreateInfo.calloc(1, stack).sType$Default()
                    .pStages(stages)
                    .pVertexInputState(VkPipelineVertexInputStateCreateInfo.calloc(stack).sType$Default())
                    .pInputAssemblyState(VkPipelineInputAssemblyStateCreateInfo.calloc(stack).sType$Default().topology(VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST))
                    .pViewportState(VkPipelineViewportStateCreateInfo.calloc(stack).sType$Default().viewportCount(1).scissorCount(1))
                    .pRasterizationState(VkPipelineRasterizationStateCreateInfo.calloc(stack).sType$Default().lineWidth(1f))
                    .pMultisampleState(VkPipelineMultisampleStateCreateInfo.calloc(stack).sType$Default().rasterizationSamples(1))
                    .pDepthStencilState(depthStencil)
                    .pColorBlendState(VkPipelineColorBlendStateCreateInfo.calloc(stack).sType$Default().attachmentCount(colors).pAttachments(blends))
                    .pDynamicState(VkPipelineDynamicStateCreateInfo.calloc(stack).sType$Default().pDynamicStates(stack.ints(
                            VK12.VK_DYNAMIC_STATE_VIEWPORT, VK12.VK_DYNAMIC_STATE_SCISSOR, VK12.VK_DYNAMIC_STATE_STENCIL_WRITE_MASK, VK12.VK_DYNAMIC_STATE_STENCIL_REFERENCE)))
                    .layout(layout);
            RenderPasses.describe(stack, info, formatId, GlFramebuffers.formats(formatId));
            Vk.check(VK12.vkCreateGraphicsPipelines(Vk.device, 0, info, null, out), "create a clear pipeline");
            VK12.vkDestroyShaderModule(Vk.device, fragment, null);
            return out.get(0);
        }
    }

    /** One variable per written output: MoltenVK cannot compile an output array with attachments missing. */
    private static String fragment(int outputs) {
        StringBuilder declarations = new StringBuilder("#version 450\nlayout(push_constant) uniform Color { vec4 color; };\n"), body = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if ((outputs >> i & 1) == 0) continue;
            declarations.append("layout(location = ").append(i).append(") out vec4 output").append(i).append(";\n");
            body.append("output").append(i).append(" = color; ");
        }
        return declarations.append("void main() { ").append(body).append("}\n").toString();
    }

    private static long module(String source, int kind) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        long result = Shaderc.shaderc_compile_into_spv(compiler, source, kind, "clear", "main", 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (Shaderc.shaderc_result_get_compilation_status(result) != 0) throw new IllegalStateException(Shaderc.shaderc_result_get_error_message(result));
            ByteBuffer code = Shaderc.shaderc_result_get_bytes(result);
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateShaderModule(Vk.device, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(code), null, out), "create a shader module");
            return out.get(0);
        } finally {
            Shaderc.shaderc_result_release(result);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }
}
