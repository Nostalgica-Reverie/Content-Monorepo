package net.nostalgica.reveritas.vulkan.gl;

import java.util.concurrent.atomic.AtomicInteger;

public final class GlProgram {
    public static final int BINDING_FIXED = 0;
    public static final int BINDING_UNIFORMS = 1;
    public static final int BINDING_MATRICES = 2;
    public static final int BINDING_RESOURCES = 3;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    public final int name;
    public final int id = NEXT_ID.getAndIncrement();
    public String identity;
    public boolean linked;
    public long vertexModule;
    public long geometryModule;
    public long fragmentModule;

    public int[] attribs = {};
    public int[] attribTypes = {};

    public long pipelineLayout;
    public long setLayout;
    public long updateTemplate;
    public int bindingCount;

    public int samplerCount;
    public int[] samplerUnits = {};
    public int[] samplerTargets = {};
    public int texelBufferCount;
    public int[] texelBufferUnits = {};
    public int uniformBlockCount;
    public int[] uniformBlockBindings = {};
    public int storageBlockCount;
    public int[] storageBlockBindings = {};

    public long uniforms;
    public int uniformsSize;
    public int uniformsVersion = 1;
    public int uploadedVersion;
    public long uploadedBuffer;
    public long uploadedOffset;
    public long uploadedSerial;

    public boolean usesFixed;
    public int fixedParts;
    public boolean usesMatrices;
    public boolean usesMatrixSlots;
    public boolean usesPoses;
    public boolean wideLines;

    public GlProgram(int name) {
        this.name = name;
    }
}
