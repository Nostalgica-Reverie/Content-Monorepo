package net.nostalgica.celeritas.vulkan.gl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.EXTExtendedDynamicState;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkPipelineCacheCreateInfo;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineVertexInputDivisorStateCreateInfoEXT;
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkSpecializationInfo;
import org.lwjgl.vulkan.VkSpecializationMapEntry;
import org.lwjgl.vulkan.VkStencilOpState;
import org.lwjgl.vulkan.VkVertexInputAttributeDescription;
import org.lwjgl.vulkan.VkVertexInputBindingDescription;
import org.lwjgl.vulkan.VkVertexInputBindingDivisorDescriptionEXT;
import net.nostalgica.celeritas.vulkan.vk.Vk;

/** Vertex layouts and the pipeline cache. */
final class Pipelines {
    static final int POINTS = 0, LINES = 1, TRIANGLES = 2;

    /** Vertex layouts: ints are bindingCount, (stride, divisor) per binding, then (binding << 16 | offset, format) per location. */
    private static final ArrayList<int[]> LAYOUTS = new ArrayList<>();
    private static final HashMap<LayoutKey, Integer> LAYOUT_IDS = new HashMap<>();

    private static long cache;

    private static final int MIN_CAPACITY = 1024;
    private static long[] keysA = new long[MIN_CAPACITY];
    private static long[] keysB = new long[MIN_CAPACITY];
    private static long[] values = new long[MIN_CAPACITY];
    private static int count;

    private static final int[] FORMAT_SUPPORT = new int[128];

    private static final int[] DYNAMIC_BASE = {
            VK12.VK_DYNAMIC_STATE_VIEWPORT, VK12.VK_DYNAMIC_STATE_SCISSOR, VK12.VK_DYNAMIC_STATE_LINE_WIDTH,
            VK12.VK_DYNAMIC_STATE_DEPTH_BIAS, VK12.VK_DYNAMIC_STATE_BLEND_CONSTANTS,
            VK12.VK_DYNAMIC_STATE_STENCIL_COMPARE_MASK, VK12.VK_DYNAMIC_STATE_STENCIL_WRITE_MASK, VK12.VK_DYNAMIC_STATE_STENCIL_REFERENCE,
    };
    /** What {@link #packRaster} covers when it cannot be dynamic. */
    private static final int[] DYNAMIC_RASTER = {
            EXTExtendedDynamicState.VK_DYNAMIC_STATE_CULL_MODE_EXT, EXTExtendedDynamicState.VK_DYNAMIC_STATE_FRONT_FACE_EXT,
            EXTExtendedDynamicState.VK_DYNAMIC_STATE_PRIMITIVE_TOPOLOGY_EXT, EXTExtendedDynamicState.VK_DYNAMIC_STATE_DEPTH_TEST_ENABLE_EXT,
            EXTExtendedDynamicState.VK_DYNAMIC_STATE_DEPTH_WRITE_ENABLE_EXT, EXTExtendedDynamicState.VK_DYNAMIC_STATE_DEPTH_COMPARE_OP_EXT,
            EXTExtendedDynamicState.VK_DYNAMIC_STATE_STENCIL_TEST_ENABLE_EXT, EXTExtendedDynamicState.VK_DYNAMIC_STATE_STENCIL_OP_EXT,
    };

    /** First free bit of {@link #packState}. */
    private static final int RASTER_SHIFT = 49;
    private static long[] rasters = new long[64];
    private static int rasterCount;

    private record LayoutKey(int[] data) {
        @Override
        public boolean equals(Object other) {
            return other instanceof LayoutKey(int[] that) && Arrays.equals(data, that);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(data);
        }
    }

    private Pipelines() {
    }

    static int layout(int[] data, int length) {
        LayoutKey key = new LayoutKey(Arrays.copyOf(data, length));
        Integer id = LAYOUT_IDS.get(key);
        if (id == null) {
            id = LAYOUTS.size();
            LAYOUTS.add(key.data);
            LAYOUT_IDS.put(key, id);
        }
        return id;
    }

    /**
     * Pipeline handle. {@code state} is the packed blend state of {@link #packState}; program ids, layouts and
     * attachment formats are small interned numbers, so the whole key fits two longs.
     */
    static long get(GlProgram program, int layout, int formats, int topology, long state) {
        long a = (long) program.id << 32 | (long) layout << 12 | (long) formats << 2 | topology;
        int mask = values.length - 1;
        int slot = (int) hash(a, state) & mask;
        while (values[slot] != 0) {
            if (keysA[slot] == a && keysB[slot] == state) return values[slot];
            slot = slot + 1 & mask;
        }
        if (formats >= 1024 || layout >= 1 << 20) throw new IllegalStateException("Pipeline key overflow");
        int[] vertices = LAYOUTS.get(layout);
        GlFramebuffers.Formats attachments = GlFramebuffers.formats(formats);
        long packed = state & (1L << RASTER_SHIFT) - 1, raster = Vk.extendedDynamicState ? 0 : rasters[(int) (state >>> RASTER_SHIFT)];
        long created = PipelineWarmup.take(program, vertices, attachments, topology, packed, raster);
        if (created == 0) created = create(program, vertices, formats, attachments, topology, packed, raster);
        insert(a, state, created);
        return created;
    }

    private static long hash(long a, long b) {
        long h = (a ^ Long.rotateLeft(b, 29)) * 0x9E3779B97F4A7C15L;
        return h ^ h >>> 32;
    }

    private static void insert(long a, long b, long value) {
        if (++count * 2 > values.length) {
            long[] oldA = keysA, oldB = keysB, oldValues = values;
            keysA = new long[oldA.length * 2];
            keysB = new long[oldA.length * 2];
            values = new long[oldA.length * 2];
            for (int i = 0; i < oldValues.length; i++) if (oldValues[i] != 0) place(oldA[i], oldB[i], oldValues[i]);
        }
        place(a, b, value);
    }

    private static void place(long a, long b, long value) {
        int mask = values.length - 1;
        int slot = (int) hash(a, b) & mask;
        while (values[slot] != 0) slot = slot + 1 & mask;
        keysA[slot] = a;
        keysB[slot] = b;
        values[slot] = value;
    }

    /** Packs everything a pipeline bakes from GlState. */
    static long packState(int topology) {
        long state = topology == POINTS && GlState.program != null ? (long) Math.clamp(Math.round(GlState.pointSize), 1, 255) << 41 : 0;
        state |= GlState.colorMask | (long) (GlState.alphaTest ? GlState.alphaFunc & 7 : 7) << 4;
        if (GlState.polygonMode != GL11C.GL_FILL && Vk.fillModeNonSolid) state |= (long) (GlState.polygonMode == GL11C.GL_LINE ? 1 : 2) << 7;
        if (GlState.colorLogicOp && Vk.logicOp) {
            state |= 1L << 9 | (long) (GlState.logicOp & 15) << 10;
        } else if (GlState.blend) {
            state |= 1L << 14
                    | (long) factor(GlState.blendSrcRgb) << 15 | (long) factor(GlState.blendDstRgb) << 20
                    | (long) factor(GlState.blendSrcAlpha) << 25 | (long) factor(GlState.blendDstAlpha) << 30
                    | (long) equation(GlState.blendEquationRgb) << 35 | (long) equation(GlState.blendEquationAlpha) << 38;
        }
        return state;
    }

    /** Whether this device can have such a {@link #packState} result. */
    static boolean supported(long state) {
        return ((state >> 7 & 3) == 0 || Vk.fillModeNonSolid) && ((state >> 9 & 1) == 0 || Vk.logicOp);
    }

    /**
     * Packs the state that drivers without extended dynamic state bake as well. The result needs {@link #intern} to fit
     * into the key.
     */
    static long packRaster(int topology, int cull, int front, boolean depthTest, boolean stencilTest) {
        long state = topology | (long) cull << 3 | (long) front << 5;
        if (depthTest) state |= 1L << 6 | (GlState.depthMask ? 1L << 7 : 0) | (long) (GlState.depthFunc & 7) << 8;
        if (stencilTest) {
            state |= 1L << 11
                    | (long) stencil(GlState.stencilFail, GlState.stencilPass, GlState.stencilDepthFail, GlState.stencilFunc) << 12
                    | (long) stencil(GlState.stencilBackFail, GlState.stencilBackPass, GlState.stencilBackDepthFail, GlState.stencilBackFunc) << 24;
        }
        return state;
    }

    private static int stencil(int fail, int pass, int depthFail, int func) {
        return GlDraw.stencilOp(fail) | GlDraw.stencilOp(pass) << 3 | GlDraw.stencilOp(depthFail) << 6 | (func & 7) << 9;
    }

    /** Bits to add to the packed blend state for a {@link #packRaster} result. */
    // shortcut: linear search, enough for the few dozen combinations a game uses, hash them if a mod makes thousands
    static long intern(long raster) {
        int id = 0;
        while (id < rasterCount && rasters[id] != raster) id++;
        if (id == rasterCount) {
            if (id == 1 << 64 - RASTER_SHIFT) throw new IllegalStateException("Pipeline key overflow");
            if (id == rasters.length) rasters = Arrays.copyOf(rasters, id * 2);
            rasters[rasterCount++] = raster;
        }
        return (long) id << RASTER_SHIFT;
    }

    private static int factor(int gl) {
        return switch (gl) {
            case GL11C.GL_ZERO -> 0;
            case GL11C.GL_ONE -> 1;
            case GL11C.GL_SRC_COLOR -> 2;
            case GL11C.GL_ONE_MINUS_SRC_COLOR -> 3;
            case GL11C.GL_DST_COLOR -> 4;
            case GL11C.GL_ONE_MINUS_DST_COLOR -> 5;
            case GL11C.GL_SRC_ALPHA -> 6;
            case GL11C.GL_ONE_MINUS_SRC_ALPHA -> 7;
            case GL11C.GL_DST_ALPHA -> 8;
            case GL11C.GL_ONE_MINUS_DST_ALPHA -> 9;
            case GL14C.GL_CONSTANT_COLOR -> 10;
            case GL14C.GL_ONE_MINUS_CONSTANT_COLOR -> 11;
            case GL14C.GL_CONSTANT_ALPHA -> 12;
            case GL14C.GL_ONE_MINUS_CONSTANT_ALPHA -> 13;
            case GL11C.GL_SRC_ALPHA_SATURATE -> 14;
            case GL33C.GL_SRC1_COLOR -> 15;
            case GL33C.GL_ONE_MINUS_SRC1_COLOR -> 16;
            case GL33C.GL_SRC1_ALPHA -> 17;
            case GL33C.GL_ONE_MINUS_SRC1_ALPHA -> 18;
            default -> 1;
        };
    }

    private static int equation(int gl) {
        return switch (gl) {
            case GL14C.GL_FUNC_SUBTRACT -> 1;
            case GL14C.GL_FUNC_REVERSE_SUBTRACT -> 2;
            case GL14C.GL_MIN -> 3;
            case GL14C.GL_MAX -> 4;
            default -> 0;
        };
    }

    /** Any thread may call this once the cache is open. {@code baked} is a {@link #packRaster} result. */
    static long create(GlProgram program, int[] layout, int formatId, GlFramebuffers.Formats attachments, int topology, long state, long baked) {
        openCache();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            boolean geometry = program.geometryModule != 0;
            VkPipelineShaderStageCreateInfo.Buffer stages = VkPipelineShaderStageCreateInfo.calloc(geometry ? 3 : 2, stack);
            stages.get(0).sType$Default().stage(VK12.VK_SHADER_STAGE_VERTEX_BIT).module(program.vertexModule).pName(stack.UTF8("main"));
            if (topology == POINTS) {
                VkSpecializationMapEntry.Buffer size = VkSpecializationMapEntry.calloc(1, stack).constantID(2).offset(0).size(4);
                stages.get(0).pSpecializationInfo(VkSpecializationInfo.calloc(stack).pMapEntries(size).pData(stack.malloc(4).putFloat(0, (float) Math.max(1, state >> 41 & 255))));
            }
            VkSpecializationMapEntry.Buffer entries = VkSpecializationMapEntry.calloc(1, stack).constantID(0).offset(0).size(4);
            VkSpecializationInfo constants = VkSpecializationInfo.calloc(stack).pMapEntries(entries)
                    .pData(stack.malloc(4).putInt(0, 0x0200 | (int) (state >> 4 & 7)));
            stages.get(1).sType$Default().stage(VK12.VK_SHADER_STAGE_FRAGMENT_BIT).module(program.fragmentModule).pName(stack.UTF8("main")).pSpecializationInfo(constants);
            if (geometry) stages.get(2).sType$Default().stage(VK12.VK_SHADER_STAGE_GEOMETRY_BIT).module(program.geometryModule).pName(stack.UTF8("main"));

            int colors = attachments.color().length;

            VkPipelineColorBlendAttachmentState.Buffer blends = VkPipelineColorBlendAttachmentState.calloc(colors, stack);
            boolean blend = (state >> 14 & 1) != 0;
            for (int i = 0; i < colors; i++) {
                blends.get(i).colorWriteMask((int) state & 15).blendEnable(blend && blendable(attachments.color()[i]));
                if (blend) {
                    blends.get(i)
                            .srcColorBlendFactor((int) (state >> 15) & 31).dstColorBlendFactor((int) (state >> 20) & 31)
                            .srcAlphaBlendFactor((int) (state >> 25) & 31).dstAlphaBlendFactor((int) (state >> 30) & 31)
                            .colorBlendOp((int) (state >> 35) & 7).alphaBlendOp((int) (state >> 38) & 7);
                }
            }
            VkPipelineColorBlendStateCreateInfo blendState = VkPipelineColorBlendStateCreateInfo.calloc(stack).sType$Default()
                    .logicOpEnable((state >> 9 & 1) != 0).logicOp((int) (state >> 10) & 15).attachmentCount(colors).pAttachments(blends);

            int polygon = (int) (state >> 7) & 3;
            VkPipelineRasterizationStateCreateInfo raster = VkPipelineRasterizationStateCreateInfo.calloc(stack).sType$Default()
                    .polygonMode(polygon).depthBiasEnable(topology == TRIANGLES).lineWidth(1f);

            VkPipelineDepthStencilStateCreateInfo depthStencil = VkPipelineDepthStencilStateCreateInfo.calloc(stack).sType$Default().maxDepthBounds(1f);
            IntBuffer dynamic = stack.mallocInt(DYNAMIC_BASE.length + DYNAMIC_RASTER.length).put(DYNAMIC_BASE);
            int primitive;
            if (Vk.extendedDynamicState) {
                dynamic.put(DYNAMIC_RASTER);
                primitive = switch (topology) {
                    case POINTS -> VK12.VK_PRIMITIVE_TOPOLOGY_POINT_LIST;
                    case LINES -> VK12.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP;
                    default -> VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
                };
            } else {
                primitive = (int) baked & 7;
                raster.cullMode((int) (baked >> 3) & 3).frontFace((int) (baked >> 5) & 1);
                depthStencil.depthTestEnable((baked >> 6 & 1) != 0).depthWriteEnable((baked >> 7 & 1) != 0).depthCompareOp((int) (baked >> 8) & 7)
                        .stencilTestEnable((baked >> 11 & 1) != 0);
                stencil(depthStencil.front(), (int) (baked >> 12));
                stencil(depthStencil.back(), (int) (baked >> 24));
            }
            VkGraphicsPipelineCreateInfo.Buffer info = VkGraphicsPipelineCreateInfo.calloc(1, stack).sType$Default()
                    .pStages(stages)
                    .pVertexInputState(vertexInput(stack, layout))
                    .pInputAssemblyState(VkPipelineInputAssemblyStateCreateInfo.calloc(stack).sType$Default()
                            // Metal always restarts strips and MoltenVK logs a warning for every pipeline that asks for something else.
                            .primitiveRestartEnable(Vk.moltenVk && (primitive == VK12.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP || primitive == VK12.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP))
                            .topology(primitive))
                    .pViewportState(VkPipelineViewportStateCreateInfo.calloc(stack).sType$Default().viewportCount(1).scissorCount(1))
                    .pRasterizationState(raster)
                    .pMultisampleState(VkPipelineMultisampleStateCreateInfo.calloc(stack).sType$Default().rasterizationSamples(1))
                    .pDepthStencilState(depthStencil)
                    .pColorBlendState(blendState)
                    .pDynamicState(VkPipelineDynamicStateCreateInfo.calloc(stack).sType$Default().pDynamicStates(dynamic.flip()))
                    .layout(program.pipelineLayout);
            RenderPasses.describe(stack, info, formatId, attachments);
            LongBuffer out = stack.mallocLong(1);
            Vk.check(VK12.vkCreateGraphicsPipelines(Vk.device, cache, info, null, out), "create a pipeline");
            return out.get(0);
        }
    }

    private static void stencil(VkStencilOpState side, int baked) {
        side.failOp(baked & 7).passOp(baked >> 3 & 7).depthFailOp(baked >> 6 & 7).compareOp(baked >> 9 & 7);
    }

    private static Path cacheFile() {
        return Vk.cacheDirectory == null ? null : Vk.cacheDirectory.resolve("vulkan-pipelines.bin");
    }

    static void openCache() {
        if (cache != 0) return;
        ByteBuffer data = null;
        Path file = cacheFile();
        try {
            if (file != null && Files.isRegularFile(file)) {
                byte[] bytes = Files.readAllBytes(file);
                data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
            }
        } catch (IOException e) {
            Vk.LOGGER.warn("Could not read the pipeline cache", e);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer out = stack.mallocLong(1);
            // The driver checks the header itself and ignores data of another device or driver version.
            Vk.check(VK12.vkCreatePipelineCache(Vk.device, VkPipelineCacheCreateInfo.calloc(stack).sType$Default().pInitialData(data), null, out), "create the pipeline cache");
            cache = out.get(0);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    /** Writes the driver's cache so the next start does not compile the same pipelines again. */
    static void saveCache() {
        Path file = cacheFile();
        if (cache == 0 || file == null) return;
        ByteBuffer data = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer size = stack.mallocPointer(1);
            Vk.check(VK12.vkGetPipelineCacheData(Vk.device, cache, size, null), "measure the pipeline cache");
            data = MemoryUtil.memAlloc((int) size.get(0));
            Vk.check(VK12.vkGetPipelineCacheData(Vk.device, cache, size, data), "read the pipeline cache");
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                while (data.hasRemaining()) channel.write(data);
            }
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | IllegalStateException e) {
            Vk.LOGGER.warn("Could not save the pipeline cache", e);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static VkPipelineVertexInputStateCreateInfo vertexInput(MemoryStack stack, int[] layout) {
        int bindings = layout[0];
        int attributes = (layout.length - 1 - bindings * 2) / 2;
        VkVertexInputBindingDescription.Buffer binding = VkVertexInputBindingDescription.calloc(bindings, stack);
        VkVertexInputBindingDivisorDescriptionEXT.Buffer divisors = VkVertexInputBindingDivisorDescriptionEXT.calloc(bindings, stack);
        int divisorCount = 0;
        for (int i = 0; i < bindings; i++) {
            int divisor = layout[2 + i * 2];
            binding.get(i).binding(i).stride(layout[1 + i * 2]).inputRate(divisor == 0 ? VK12.VK_VERTEX_INPUT_RATE_VERTEX : VK12.VK_VERTEX_INPUT_RATE_INSTANCE);
            if (divisor > 1 && Vk.instanceDivisor) divisors.get(divisorCount++).binding(i).divisor(divisor);
        }
        VkVertexInputAttributeDescription.Buffer attribute = VkVertexInputAttributeDescription.calloc(attributes, stack);
        for (int i = 0, at = 1 + bindings * 2; i < attributes; i++, at += 2) {
            attribute.get(i).location(i).binding(layout[at] >>> 16).offset(layout[at] & 0xFFFF).format(layout[at + 1]);
        }
        VkPipelineVertexInputStateCreateInfo info = VkPipelineVertexInputStateCreateInfo.calloc(stack).sType$Default()
                .pVertexBindingDescriptions(binding).pVertexAttributeDescriptions(attribute);
        if (divisorCount > 0) {
            info.pNext(VkPipelineVertexInputDivisorStateCreateInfoEXT.calloc(stack).sType$Default().pVertexBindingDivisors(divisors.limit(divisorCount)));
        }
        return info;
    }

    private static boolean blendable(int format) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFormatProperties properties = VkFormatProperties.malloc(stack);
            VK12.vkGetPhysicalDeviceFormatProperties(Vk.physicalDevice, format, properties);
            return (properties.optimalTilingFeatures() & VK12.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT) != 0;
        }
    }

    static boolean vertexFormat(int format) {
        if (FORMAT_SUPPORT[format] == 0) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkFormatProperties properties = VkFormatProperties.malloc(stack);
                VK12.vkGetPhysicalDeviceFormatProperties(Vk.physicalDevice, format, properties);
                FORMAT_SUPPORT[format] = (properties.bufferFeatures() & VK12.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT) != 0 ? 1 : 2;
            }
        }
        return FORMAT_SUPPORT[format] == 1;
    }

    /** VkFormat for a vertex attribute, or 0 when the hardware cannot fetch it and the data has to be converted. */
    static int attributeFormat(int size, int type, boolean normalized, int shaderType) {
        if (size == GL12C.GL_BGRA) return VK12.VK_FORMAT_B8G8R8A8_UNORM;
        boolean integer = shaderType != 0;
        int format = switch (type) {
            case GL11C.GL_FLOAT -> 97 + size * 3;
            case GL11C.GL_UNSIGNED_BYTE -> bytes(size) + (integer ? 4 : normalized ? 0 : 2);
            case GL11C.GL_BYTE -> bytes(size) + (integer ? 5 : normalized ? 1 : 3);
            case GL11C.GL_UNSIGNED_SHORT -> 63 + size * 7 + (integer ? 4 : normalized ? 0 : 2);
            case GL11C.GL_SHORT -> 63 + size * 7 + (integer ? 5 : normalized ? 1 : 3);
            case GL30C.GL_HALF_FLOAT -> 63 + size * 7 + 6;
            case GL11C.GL_UNSIGNED_INT -> integer ? 95 + size * 3 : 0;
            case GL11C.GL_INT -> integer ? 96 + size * 3 : 0;
            case GL12C.GL_UNSIGNED_INT_2_10_10_10_REV -> normalized ? VK12.VK_FORMAT_A2B10G10R10_UNORM_PACK32 : VK12.VK_FORMAT_A2B10G10R10_USCALED_PACK32;
            case GL33C.GL_INT_2_10_10_10_REV -> normalized ? VK12.VK_FORMAT_A2B10G10R10_SNORM_PACK32 : VK12.VK_FORMAT_A2B10G10R10_SSCALED_PACK32;
            default -> 0;
        };
        return format != 0 && vertexFormat(format) ? format : 0;
    }

    private static int bytes(int size) {
        return switch (size) {
            case 1 -> VK12.VK_FORMAT_R8_UNORM;
            case 2 -> VK12.VK_FORMAT_R8G8_UNORM;
            case 3 -> VK12.VK_FORMAT_R8G8B8_UNORM;
            default -> VK12.VK_FORMAT_R8G8B8A8_UNORM;
        };
    }
}
