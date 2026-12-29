package net.nostalgica.reveritas.vulkan.gl;

import java.util.concurrent.atomic.AtomicInteger;

/** Linked program ready for pipeline creation. Fixed-function shaders are programs too, so draws have one path. */
public final class GlProgram {
    /** Descriptor binding of the fixed-function block, see FixedBlock. */
    public static final int BINDING_FIXED = 0;
    /** Descriptor binding of the block that holds plain (non-block) uniforms. */
    public static final int BINDING_UNIFORMS = 1;
    /** Descriptor binding of the matrix block: modelview, projection, normal matrix. See Matrices.putBlock. */
    public static final int BINDING_MATRICES = 2;
    /** First binding for samplers, then texel buffers, then uniform blocks, then storage blocks, all consecutive. */
    public static final int BINDING_RESOURCES = 3;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    public final int name;
    /** Unique, never reused. Part of the pipeline key. */
    public final int id = NEXT_ID.getAndIncrement();
    /** Same in every session for the same shaders. */
    public String identity;
    public boolean linked;
    public long vertexModule;
    public long geometryModule;
    public long fragmentModule;

    /** Shader location i reads attribute source {@code attribs[i]} (see {@link Attr}). */
    public int[] attribs = {};
    /** Shader type per location: 0 float, 1 int, 2 uint. */
    public int[] attribTypes = {};

    public long pipelineLayout;
    public long setLayout;
    /**
     * VkDescriptorUpdateTemplate. Entry i (= binding i) reads 24 bytes at {@code i * 24}: a VkDescriptorImageInfo for
     * samplers, a VkDescriptorBufferInfo for buffers, a VkBufferView for texel buffers.
     */
    public long updateTemplate;
    public int bindingCount;

    public int samplerCount;
    /** Texture unit per sampler binding; the value of the sampler uniform. */
    public int[] samplerUnits = {};
    /** GL texture target per sampler binding. */
    public int[] samplerTargets = {};
    public int texelBufferCount;
    public int[] texelBufferUnits = {};
    public int uniformBlockCount;
    /** GL uniform buffer binding point per block. */
    public int[] uniformBlockBindings = {};
    public int storageBlockCount;
    public int[] storageBlockBindings = {};

    /** Native memory in std140 layout for plain uniforms. */
    public long uniforms;
    public int uniformsSize;
    /** Bumped by every glUniform* that changes a value. */
    public int uniformsVersion = 1;
    /** Version last copied to the ring and where it went; owned by GLDraw. */
    public int uploadedVersion;
    public long uploadedBuffer;
    public long uploadedOffset;
    public long uploadedSerial;

    /** Whether any stage reads the fixed-function block. */
    public boolean usesFixed;
    /** Whether any stage reads the matrix block. MVP alone comes from push constants. */
    public boolean usesMatrices;
    /** Whether the matrix block holds {@link Matrices#SLOTS} sets, of which the first instance of a draw selects one. */
    public boolean usesMatrixSlots;
    /** Fixed-function wide-line variant: every attribute appears twice (start, end) at instance rate. */
    public boolean wideLines;

    public GlProgram(int name) {
        this.name = name;
    }
}
