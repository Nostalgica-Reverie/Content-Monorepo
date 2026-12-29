package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memPutAddress;
import static org.lwjgl.system.MemoryUtil.memPutFloat;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.ArrayDeque;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;

/** Vertex array objects, client arrays and attribute pointers. */
public final class GlArrays {
    private static GlVertexArray[] table = new GlVertexArray[64];
    private static final ArrayDeque<Integer> FREE_NAMES = new ArrayDeque<>();
    private static int nextName = 1;

    private GlArrays() {
    }

    private static GlVertexArray get(int name) {
        return name > 0 && name < table.length ? table[name] : null;
    }

    public static void nglGenVertexArrays(int count, long names) {
        for (int i = 0; i < count; i++) {
            Integer reused = FREE_NAMES.poll();
            int name = reused != null ? reused : nextName++;
            if (name >= table.length) table = Arrays.copyOf(table, table.length * 2);
            table[name] = new GlVertexArray(name);
            memPutInt(names + i * 4L, name);
        }
    }

    public static void nglCreateVertexArrays(int count, long names) {
        nglGenVertexArrays(count, names);
    }

    public static void nglDeleteVertexArrays(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            GlVertexArray array = get(name);
            if (array == null) continue;
            if (GlState.vertexArray == array) glBindVertexArray(0);
            table[name] = null;
            FREE_NAMES.add(name);
        }
    }

    public static boolean glIsVertexArray(int name) {
        return get(name) != null;
    }

    public static void glBindVertexArray(int name) {
        GlVertexArray array = name == 0 ? GlState.defaultVertexArray : get(name);
        if (array == GlState.vertexArray) return;
        if (array == null) {
            GlState.error = GL11C.GL_INVALID_OPERATION;
            return;
        }
        GlState.vertexArray = array;
        GlState.dirty |= Dirty.VERTEX;
    }

    static void pointer(int source, int size, int type, boolean normalized, boolean integer, int stride, long pointer) {
        GlVertexArray array = GlState.vertexArray;
        GlBuffer buffer = GlState.arrayBuffer;
        int effective = stride != 0 ? stride : elementSize(size, type);
        if (array.size[source] != size || array.type[source] != type || array.stride[source] != effective
                || array.normalized[source] != normalized || array.integer[source] != integer) {
            array.size[source] = size;
            array.type[source] = type;
            array.stride[source] = effective;
            array.normalized[source] = normalized;
            array.integer[source] = integer;
            array.layoutVersion++;
        } else if (array.buffer[source] == buffer && array.pointer[source] == pointer) {
            // Client memory behind an equal pointer is read again by every draw anyway.
            return;
        }
        array.buffer[source] = buffer;
        array.pointer[source] = pointer;
        GlState.dirty |= Dirty.VERTEX;
    }

    static int elementSize(int size, int type) {
        int components = size == GL12C.GL_BGRA ? 4 : size;
        return switch (type) {
            case GL11C.GL_BYTE, GL11C.GL_UNSIGNED_BYTE -> components;
            case GL11C.GL_SHORT, GL11C.GL_UNSIGNED_SHORT, GL30C.GL_HALF_FLOAT -> components * 2;
            case GL11C.GL_DOUBLE -> components * 8;
            case GL12C.GL_UNSIGNED_INT_2_10_10_10_REV, GL33C.GL_INT_2_10_10_10_REV -> 4;
            default -> components * 4;
        };
    }

    static void enable(int source, boolean on) {
        GlVertexArray array = GlState.vertexArray;
        int enabled = on ? array.enabled | 1 << source : array.enabled & ~(1 << source);
        if (enabled == array.enabled) return;
        array.enabled = enabled;
        array.layoutVersion++;
        // The fixed-function shader reads a disabled array from a constant instead.
        GlState.dirty |= source >= Attr.VERTEX ? Dirty.VERTEX | Dirty.PROGRAM : Dirty.VERTEX;
    }

    private static int clientSource(int array) {
        return switch (array) {
            case GL11.GL_VERTEX_ARRAY -> Attr.VERTEX;
            case GL11.GL_NORMAL_ARRAY -> Attr.NORMAL;
            case GL11.GL_COLOR_ARRAY -> Attr.COLOR;
            case GL11.GL_TEXTURE_COORD_ARRAY -> Attr.TEXCOORD0 + GlState.clientActiveTexture;
            case GL14.GL_FOG_COORDINATE_ARRAY -> Attr.FOG_COORD;
            case GL14.GL_SECONDARY_COLOR_ARRAY -> Attr.SECONDARY_COLOR;
            default -> -1;
        };
    }

    public static void glEnableClientState(int array) {
        int source = clientSource(array);
        if (source >= 0) enable(source, true);
    }

    public static void glDisableClientState(int array) {
        int source = clientSource(array);
        if (source >= 0) enable(source, false);
    }

    /** For glIsEnabled. */
    static boolean isClientStateEnabled(int array) {
        int source = clientSource(array);
        return source >= 0 && (GlState.vertexArray.enabled & 1 << source) != 0;
    }

    public static void glClientActiveTexture(int texture) {
        int unit = texture - GL13C.GL_TEXTURE0;
        if (unit >= 0 && unit < 8) GlState.clientActiveTexture = unit;
        else GlState.error = GL11C.GL_INVALID_ENUM;
    }

    public static void nglVertexPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.VERTEX, size, type, false, false, stride, pointer);
    }

    public static void nglNormalPointer(int type, int stride, long pointer) {
        pointer(Attr.NORMAL, 3, type, true, false, stride, pointer);
    }

    public static void nglColorPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.COLOR, size, type, true, false, stride, pointer);
    }

    public static void nglSecondaryColorPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.SECONDARY_COLOR, size, type, true, false, stride, pointer);
    }

    public static void nglFogCoordPointer(int type, int stride, long pointer) {
        pointer(Attr.FOG_COORD, 1, type, false, false, stride, pointer);
    }

    public static void nglTexCoordPointer(int size, int type, int stride, long pointer) {
        pointer(Attr.TEXCOORD0 + GlState.clientActiveTexture, size, type, false, false, stride, pointer);
    }

    public static void nglEdgeFlagPointer(int stride, long pointer) {
    }

    public static void nglIndexPointer(int type, int stride, long pointer) {
    }

    private static boolean validIndex(int index) {
        if (index >= 0 && index < 16) return true;
        GlState.error = GL11C.GL_INVALID_VALUE;
        return false;
    }

    public static void nglVertexAttribPointer(int index, int size, int type, boolean normalized, int stride, long pointer) {
        if (validIndex(index)) pointer(index, size, type, normalized, false, stride, pointer);
    }

    public static void nglVertexAttribIPointer(int index, int size, int type, int stride, long pointer) {
        if (validIndex(index)) pointer(index, size, type, false, true, stride, pointer);
    }

    public static void glEnableVertexAttribArray(int index) {
        if (validIndex(index)) enable(index, true);
    }

    public static void glDisableVertexAttribArray(int index) {
        if (validIndex(index)) enable(index, false);
    }

    public static void glVertexAttribDivisor(int index, int divisor) {
        if (!validIndex(index) || GlState.vertexArray.divisor[index] == divisor) return;
        GlState.vertexArray.divisor[index] = divisor;
        GlState.vertexArray.layoutVersion++;
        GlState.dirty |= Dirty.VERTEX;
    }

    private static int attribParameter(int index, int name) {
        GlVertexArray array = GlState.vertexArray;
        return switch (name) {
            case GL20C.GL_VERTEX_ATTRIB_ARRAY_ENABLED -> array.enabled >> index & 1;
            case GL20C.GL_VERTEX_ATTRIB_ARRAY_SIZE -> array.size[index] == 0 ? 4 : array.size[index];
            case GL20C.GL_VERTEX_ATTRIB_ARRAY_STRIDE -> array.stride[index];
            case GL20C.GL_VERTEX_ATTRIB_ARRAY_TYPE -> array.type[index] == 0 ? GL11C.GL_FLOAT : array.type[index];
            case GL20C.GL_VERTEX_ATTRIB_ARRAY_NORMALIZED -> array.normalized[index] ? 1 : 0;
            case GL15C.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING -> array.buffer[index] == null ? 0 : array.buffer[index].name;
            case GL30C.GL_VERTEX_ATTRIB_ARRAY_INTEGER -> array.integer[index] ? 1 : 0;
            case GL33C.GL_VERTEX_ATTRIB_ARRAY_DIVISOR -> array.divisor[index];
            default -> 0;
        };
    }

    public static void nglGetVertexAttribiv(int index, int name, long out) {
        if (!validIndex(index)) return;
        if (name == GL20C.GL_CURRENT_VERTEX_ATTRIB) {
            for (int i = 0; i < 4; i++) memPutInt(out + i * 4L, (int) GlState.genericAttribs[index * 4 + i]);
        } else {
            memPutInt(out, attribParameter(index, name));
        }
    }

    public static void nglGetVertexAttribfv(int index, int name, long out) {
        if (!validIndex(index)) return;
        if (name == GL20C.GL_CURRENT_VERTEX_ATTRIB) {
            for (int i = 0; i < 4; i++) memPutFloat(out + i * 4L, GlState.genericAttribs[index * 4 + i]);
        } else {
            memPutFloat(out, attribParameter(index, name));
        }
    }

    public static void nglGetVertexAttribPointerv(int index, int name, long out) {
        if (validIndex(index)) memPutAddress(out, GlState.vertexArray.pointer[index]);
    }

    /** Client address of an array for glGetPointerv, 0 for unknown arrays. */
    static long clientPointer(int name) {
        int source = switch (name) {
            case GL11.GL_VERTEX_ARRAY_POINTER -> Attr.VERTEX;
            case GL11.GL_NORMAL_ARRAY_POINTER -> Attr.NORMAL;
            case GL11.GL_COLOR_ARRAY_POINTER -> Attr.COLOR;
            case GL11.GL_TEXTURE_COORD_ARRAY_POINTER -> Attr.TEXCOORD0 + GlState.clientActiveTexture;
            default -> -1;
        };
        return source < 0 ? 0 : GlState.vertexArray.pointer[source];
    }

    /** Copies all array state, used by glPushClientAttrib and glPopClientAttrib. */
    static void copy(GlVertexArray from, GlVertexArray to) {
        to.enabled = from.enabled;
        System.arraycopy(from.size, 0, to.size, 0, Attr.COUNT);
        System.arraycopy(from.type, 0, to.type, 0, Attr.COUNT);
        System.arraycopy(from.normalized, 0, to.normalized, 0, Attr.COUNT);
        System.arraycopy(from.integer, 0, to.integer, 0, Attr.COUNT);
        System.arraycopy(from.stride, 0, to.stride, 0, Attr.COUNT);
        System.arraycopy(from.pointer, 0, to.pointer, 0, Attr.COUNT);
        System.arraycopy(from.buffer, 0, to.buffer, 0, Attr.COUNT);
        System.arraycopy(from.divisor, 0, to.divisor, 0, Attr.COUNT);
        to.elementBuffer = from.elementBuffer;
        to.layoutVersion++;
    }
}
