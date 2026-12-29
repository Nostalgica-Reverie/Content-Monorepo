package net.nostalgica.reveritas.vulkan.shader;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.KHRPushDescriptor;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkDescriptorUpdateTemplateCreateInfo;
import org.lwjgl.vulkan.VkDescriptorUpdateTemplateEntry;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import net.nostalgica.reveritas.vulkan.gl.GlProgram;
import net.nostalgica.reveritas.vulkan.gl.PipelineWarmup;
import net.nostalgica.reveritas.vulkan.vk.Frames;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Creates the Vulkan objects of a {@link GlProgram}. */
public final class ProgramBuilder {
    private ProgramBuilder() {
    }

    /** Checks a single stage without creating anything. */
    public static void check(GlslShader shader) throws GlslException {
        if (!shader.defines("main")) return;
        try {
            Spirv.check(GlslTranslator.standalone(shader), shader.stage);
        } catch (GlslException e) {
            // The body may be in another shader object of the same stage.
            if (!e.getMessage().contains("No function definition")) throw e;
        }
    }

    public static GlProgram build(int name, LinkedShaders shaders) throws GlslException {
        GlProgram program = new GlProgram(name);
        try {
            program.vertexModule = module(shaders.vertex, GlslShader.VERTEX);
            if (shaders.geometry != null) program.geometryModule = module(shaders.geometry, GlslShader.GEOMETRY);
            program.fragmentModule = module(shaders.fragment, GlslShader.FRAGMENT);
        } catch (GlslException e) {
            free(program);
            throw e;
        }
        program.identity = Spirv.hash(shaders.vertex + shaders.geometry + shaders.fragment);
        program.attribs = shaders.attributeSources.stream().mapToInt(Integer::intValue).toArray();
        program.attribTypes = shaders.attributeTypes.stream().mapToInt(Integer::intValue).toArray();
        program.samplerCount = shaders.samplers.size();
        program.samplerUnits = shaders.samplers.stream().mapToInt(LinkedShaders.Resource::unit).toArray();
        program.samplerTargets = shaders.samplers.stream().mapToInt(LinkedShaders.Resource::target).toArray();
        program.texelBufferCount = shaders.texelBuffers.size();
        program.texelBufferUnits = shaders.texelBuffers.stream().mapToInt(LinkedShaders.Resource::unit).toArray();
        program.uniformBlockCount = shaders.uniformBlocks.size();
        program.uniformBlockBindings = shaders.uniformBlocks.stream().mapToInt(LinkedShaders.Block::binding).toArray();
        program.storageBlockCount = shaders.storageBlocks.size();
        program.storageBlockBindings = shaders.storageBlocks.stream().mapToInt(LinkedShaders.Block::binding).toArray();
        program.usesFixed = shaders.usesFixed;
        program.usesMatrices = shaders.usesMatrices;
        program.usesMatrixSlots = shaders.usesMatrixSlots;
        program.uniformsSize = shaders.uniformsSize;
        if (program.uniformsSize > 0) program.uniforms = MemoryUtil.nmemCallocChecked(1, program.uniformsSize);
        program.bindingCount = GlProgram.BINDING_RESOURCES + program.samplerCount + program.texelBufferCount + program.uniformBlockCount + program.storageBlockCount;
        layout(program);
        program.linked = true;
        return program;
    }

    private static long module(String source, int stage) throws GlslException {
        ByteBuffer code = Spirv.compile(source, stage);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateShaderModule(Vk.device, VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(code), null, out), "create a shader module");
            return out.get(0);
        } finally {
            MemoryUtil.memFree(code);
        }
    }

    /** VkDescriptorType of a binding, or -1 when the program does not use it. */
    private static int descriptorType(GlProgram program, int binding) {
        if (binding == GlProgram.BINDING_FIXED) return program.usesFixed ? VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER : -1;
        if (binding == GlProgram.BINDING_UNIFORMS) return program.uniformsSize > 0 ? VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER : -1;
        if (binding == GlProgram.BINDING_MATRICES) return program.usesMatrices ? VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER : -1;
        int index = binding - GlProgram.BINDING_RESOURCES;
        if (index < program.samplerCount) return VK12.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        index -= program.samplerCount;
        if (index < program.texelBufferCount) return VK12.VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER;
        index -= program.texelBufferCount;
        return index < program.uniformBlockCount ? VK12.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER : VK12.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
    }

    private static void layout(GlProgram program) {
        int used = 0;
        for (int i = 0; i < program.bindingCount; i++) if (descriptorType(program, i) >= 0) used++;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(used, stack);
            VkDescriptorUpdateTemplateEntry.Buffer entries = VkDescriptorUpdateTemplateEntry.calloc(used, stack);
            for (int i = 0, at = 0; i < program.bindingCount; i++) {
                int type = descriptorType(program, i);
                if (type < 0) continue;
                bindings.get(at).binding(i).descriptorType(type).descriptorCount(1).stageFlags(VK12.VK_SHADER_STAGE_ALL_GRAPHICS);
                entries.get(at++).dstBinding(i).descriptorCount(1).descriptorType(type).offset(i * 24L).stride(24);
            }
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateDescriptorSetLayout(Vk.device, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .flags(Vk.pushDescriptors ? KHRPushDescriptor.VK_DESCRIPTOR_SET_LAYOUT_CREATE_PUSH_DESCRIPTOR_BIT_KHR : 0).pBindings(bindings), null, out), "create a descriptor set layout");
            program.setLayout = out.get(0);
            VkPushConstantRange.Buffer constants = VkPushConstantRange.calloc(1, stack).stageFlags(VK12.VK_SHADER_STAGE_ALL_GRAPHICS).size(PushConstants.SIZE);
            Vk.check(VK12.vkCreatePipelineLayout(Vk.device, VkPipelineLayoutCreateInfo.calloc(stack).sType$Default()
                    .setLayoutCount(1).pSetLayouts(stack.longs(program.setLayout)).pPushConstantRanges(constants), null, out), "create a pipeline layout");
            program.pipelineLayout = out.get(0);
            if (used == 0) return;
            Vk.check(VK12.vkCreateDescriptorUpdateTemplate(Vk.device, VkDescriptorUpdateTemplateCreateInfo.calloc(stack).sType$Default()
                    .pDescriptorUpdateEntries(entries)
                    .templateType(Vk.pushDescriptors ? KHRPushDescriptor.VK_DESCRIPTOR_UPDATE_TEMPLATE_TYPE_PUSH_DESCRIPTORS_KHR : VK12.VK_DESCRIPTOR_UPDATE_TEMPLATE_TYPE_DESCRIPTOR_SET)
                    .descriptorSetLayout(program.setLayout).pipelineBindPoint(VK12.VK_PIPELINE_BIND_POINT_GRAPHICS).pipelineLayout(program.pipelineLayout), null, out), "create a descriptor update template");
            program.updateTemplate = out.get(0);
        }
    }

    /** Frees everything once the submission being recorded has finished. */
    public static void destroy(GlProgram program) {
        program.linked = false;
        Frames.defer(() -> PipelineWarmup.afterQueued(() -> free(program)));
    }

    private static void free(GlProgram program) {
        VK12.vkDestroyShaderModule(Vk.device, program.vertexModule, null);
        VK12.vkDestroyShaderModule(Vk.device, program.geometryModule, null);
        VK12.vkDestroyShaderModule(Vk.device, program.fragmentModule, null);
        VK12.vkDestroyDescriptorUpdateTemplate(Vk.device, program.updateTemplate, null);
        VK12.vkDestroyPipelineLayout(Vk.device, program.pipelineLayout, null);
        VK12.vkDestroyDescriptorSetLayout(Vk.device, program.setLayout, null);
        MemoryUtil.nmemFree(program.uniforms);
    }
}
