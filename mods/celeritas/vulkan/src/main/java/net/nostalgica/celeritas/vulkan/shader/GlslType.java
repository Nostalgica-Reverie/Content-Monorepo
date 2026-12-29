package net.nostalgica.celeritas.vulkan.shader;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A GLSL type: a basic, opaque or struct name plus array dimensions, outermost first. Knows its std140 layout. */
record GlslType(String name, int[] dimensions, Struct struct) {
    static final int FLOAT = 0, INT = 1, UINT = 2, BOOL = 3;

    /** {@code glType} is the enum glGetActiveUniform reports. */
    record Basic(int kind, int rows, int columns, int glType) {
    }

    record Field(String name, String emitName, GlslType type) {
    }

    record Struct(String name, List<Field> fields) {
    }

    /** {@code target} is the GL texture target, {@code glType} the enum of the sampler type. */
    record Sampler(int target, int glType) {
    }

    static final Map<String, Basic> BASIC = new HashMap<>();
    static final Map<String, Sampler> SAMPLERS = new HashMap<>();
    static final int TEXTURE_BUFFER = 0x8C2A, TEXTURE_RECTANGLE = 0x84F5;

    static {
        String[] scalars = {"float", "int", "uint", "bool"};
        String[] vectors = {"vec", "ivec", "uvec", "bvec"};
        int[] scalarEnums = {0x1406, 0x1404, 0x1405, 0x8B56};
        int[] vectorEnums = {0x8B50, 0x8B53, 0x8DC6, 0x8B57};
        for (int kind = 0; kind < 4; kind++) {
            BASIC.put(scalars[kind], new Basic(kind, 1, 1, scalarEnums[kind]));
            for (int size = 2; size <= 4; size++) BASIC.put(vectors[kind] + size, new Basic(kind, size, 1, vectorEnums[kind] + size - 2));
        }
        int[][] matrices = {{2, 2, 0x8B5A}, {3, 3, 0x8B5B}, {4, 4, 0x8B5C}, {2, 3, 0x8B65}, {2, 4, 0x8B66}, {3, 2, 0x8B67}, {3, 4, 0x8B68}, {4, 2, 0x8B69}, {4, 3, 0x8B6A}};
        for (int[] m : matrices) {
            Basic basic = new Basic(FLOAT, m[1], m[0], m[2]);
            BASIC.put("mat" + m[0] + "x" + m[1], basic);
            if (m[0] == m[1]) BASIC.put("mat" + m[0], basic);
        }
        sampler("1D", 0x0DE0, 0x8B5D, 0x8DC9, 0x8DD1, 0x8B61);
        sampler("2D", 0x0DE1, 0x8B5E, 0x8DCA, 0x8DD2, 0x8B62);
        sampler("3D", 0x806F, 0x8B5F, 0x8DCB, 0x8DD3, 0);
        sampler("Cube", 0x8513, 0x8B60, 0x8DCC, 0x8DD4, 0x8DC5);
        sampler("2DRect", TEXTURE_RECTANGLE, 0x8B63, 0x8DCD, 0x8DD5, 0x8B64);
        sampler("1DArray", 0x8C18, 0x8DC0, 0x8DCE, 0x8DD6, 0x8DC3);
        sampler("2DArray", 0x8C1A, 0x8DC1, 0x8DCF, 0x8DD7, 0x8DC4);
        sampler("CubeArray", 0x9009, 0x900C, 0x900E, 0x900F, 0x900D);
        sampler("Buffer", TEXTURE_BUFFER, 0x8DC2, 0x8DD0, 0x8DD8, 0);
        sampler("2DMS", 0x9100, 0x9108, 0x9109, 0x910A, 0);
    }

    private static void sampler(String suffix, int target, int glFloat, int glInt, int glUint, int glShadow) {
        SAMPLERS.put("sampler" + suffix, new Sampler(target, glFloat));
        SAMPLERS.put("isampler" + suffix, new Sampler(target, glInt));
        SAMPLERS.put("usampler" + suffix, new Sampler(target, glUint));
        if (glShadow != 0) SAMPLERS.put("sampler" + suffix + "Shadow", new Sampler(target, glShadow));
    }

    static GlslType of(String name) {
        return new GlslType(name, new int[0], null);
    }

    Basic basic() {
        return BASIC.get(name);
    }

    Sampler sampler() {
        return SAMPLERS.get(name);
    }

    boolean array() {
        return dimensions.length > 0;
    }

    GlslType element() {
        return new GlslType(name, Arrays.copyOfRange(dimensions, 1, dimensions.length), struct);
    }

    /** Vulkan GLSL has no rectangle samplers; those read an ordinary one with scaled coordinates. */
    String emitName() {
        return name.replace("2DRect", "2D");
    }

    String suffix() {
        StringBuilder out = new StringBuilder();
        for (int dimension : dimensions) out.append('[').append(dimension).append(']');
        return out.toString();
    }

    boolean sameAs(GlslType other) {
        if (!Arrays.equals(dimensions, other.dimensions) || (struct == null) != (other.struct == null)) return false;
        if (struct == null) return name.equals(other.name) || basic() != null && basic().equals(other.basic());
        if (struct.fields.size() != other.struct.fields.size()) return false;
        for (int i = 0; i < struct.fields.size(); i++) {
            Field a = struct.fields.get(i), b = other.struct.fields.get(i);
            if (!a.name.equals(b.name) || !a.type.sameAs(b.type)) return false;
        }
        return true;
    }

    int alignment() {
        if (array()) return 16;
        if (struct != null) return 16;
        Basic basic = basic();
        if (basic.columns > 1) return 16;
        return basic.rows == 3 ? 16 : basic.rows * 4;
    }

    int size() {
        if (array()) return dimensions[0] * stride();
        if (struct != null) {
            int end = 0;
            for (Field field : struct.fields) end = align(end, field.type.alignment()) + field.type.size();
            return align(end, 16);
        }
        Basic basic = basic();
        return basic.columns > 1 ? basic.columns * 16 : basic.rows * 4;
    }

    int stride() {
        return align(element().size(), 16);
    }

    /** Interface locations used by a varying or vertex attribute of this type. */
    int locations() {
        int count = 1;
        for (int dimension : dimensions) count *= dimension;
        if (struct == null) return basic() == null ? count : count * basic().columns;
        int inner = 0;
        for (Field field : struct.fields) inner += field.type.locations();
        return count * inner;
    }

    static int align(int value, int alignment) {
        return value + alignment - 1 & -alignment;
    }
}
