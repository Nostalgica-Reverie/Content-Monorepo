package net.nostalgica.reveritas.vulkan.shader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.lwjgl.system.MemoryUtil;

/** Vulkan GLSL of a whole program plus everything the GL API can ask about it. */
public final class LinkedShaders {
    public static final int DATA = 0, SAMPLER = 1, TEXEL_BUFFER = 2;

    /**
     * An active uniform, or a member of a uniform or storage block. {@code index} is the std140 offset for data, the
     * sampler or texel buffer number otherwise. {@code location} is -1 for block members.
     */
    public record Uniform(String name, int glType, int size, int kind, int index, int arrayStride, int matrixStride, int location, int block) {
    }

    /** {@code location} is the GL location. */
    public record Attribute(String name, int glType, int size, int location) {
    }

    public record Resource(String name, int target, int unit) {
    }

    public record Block(String name, int size, int binding) {
    }

    public record InitialValue(int offset, GlslType type, double[] values) {
        /** Stores the value into std140 memory. */
        public void write(long memory) {
            write(memory + offset, type, 0);
        }

        private int write(long address, GlslType type, int at) {
            if (type.array()) {
                for (int i = 0; i < type.dimensions()[0]; i++) at = write(address + (long) i * type.stride(), type.element(), at);
                return at;
            }
            if (type.struct() != null) {
                int offset = 0;
                for (GlslType.Field field : type.struct().fields()) {
                    offset = GlslType.align(offset, field.type().alignment());
                    at = write(address + offset, field.type(), at);
                    offset += field.type().size();
                }
                return at;
            }
            GlslType.Basic basic = type.basic();
            for (int c = 0; c < basic.columns(); c++) {
                for (int r = 0; r < basic.rows() && at < values.length; r++, at++) {
                    long target = address + c * 16L + r * 4L;
                    if (basic.kind() == GlslType.FLOAT) MemoryUtil.memPutFloat(target, (float) values[at]);
                    else MemoryUtil.memPutInt(target, (int) (long) values[at]);
                }
            }
            return at;
        }
    }

    /** Null for a missing stage. */
    public String vertex, geometry, fragment;
    public final List<Integer> attributeSources = new ArrayList<>();
    public final List<Integer> attributeTypes = new ArrayList<>();
    public final List<Uniform> uniforms = new ArrayList<>();
    public int uniformLocations;
    public final List<Attribute> attributes = new ArrayList<>();
    public final List<Resource> samplers = new ArrayList<>();
    public final List<Resource> texelBuffers = new ArrayList<>();
    public final List<Block> uniformBlocks = new ArrayList<>();
    public final List<Block> storageBlocks = new ArrayList<>();
    public final List<InitialValue> initialValues = new ArrayList<>();
    public final Map<String, Integer> fragmentOutputs = new LinkedHashMap<>();
    public final Map<String, Integer> fragmentIndices = new LinkedHashMap<>();
    public int uniformsSize;
    public boolean usesFixed, usesMatrices, usesMatrixSlots;
    public final StringBuilder log = new StringBuilder();
}
