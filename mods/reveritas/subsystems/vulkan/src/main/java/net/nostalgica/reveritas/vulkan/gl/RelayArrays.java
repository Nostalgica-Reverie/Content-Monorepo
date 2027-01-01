package net.nostalgica.reveritas.vulkan.gl;

import java.util.Arrays;

final class RelayArrays {
    final int[] buffer = new int[Attr.COUNT], stride = new int[Attr.COUNT], bytes = new int[Attr.COUNT];
    final long[] pointer = new long[Attr.COUNT];
    int enabled, client, divided;
    int elementBuffer;

    void set(int source, int boundBuffer, int size, int type, int givenStride, long address) {
        bytes[source] = GlArrays.elementSize(size, type);
        stride[source] = givenStride != 0 ? givenStride : bytes[source];
        buffer[source] = boundBuffer;
        pointer[source] = address;
        setClient(source, boundBuffer == 0 && address != 0);
    }

    private void setClient(int source, boolean on) {
        client = on ? client | 1 << source : client & ~(1 << source);
    }

    void enable(int source, boolean on) {
        enabled = on ? enabled | 1 << source : enabled & ~(1 << source);
    }

    void divide(int source, int divisor) {
        divided = divisor != 0 ? divided | 1 << source : divided & ~(1 << source);
    }

    void unbind(int name) {
        if (elementBuffer == name) elementBuffer = 0;
        for (int i = 0; i < Attr.COUNT; i++) {
            if (buffer[i] != name) continue;
            buffer[i] = 0;
            pointer[i] = 0;
            setClient(i, false);
        }
    }

    int fromGame() {
        return enabled & client;
    }

    void load(GlVertexArray from) {
        enabled = from.enabled;
        client = divided = 0;
        elementBuffer = from.elementBuffer == null ? 0 : from.elementBuffer.name;
        for (int i = 0; i < Attr.COUNT; i++) {
            buffer[i] = from.buffer[i] == null ? 0 : from.buffer[i].name;
            stride[i] = from.stride[i];
            bytes[i] = GlArrays.elementSize(from.size[i], from.type[i]);
            pointer[i] = from.pointer[i];
            setClient(i, from.buffer[i] == null && from.pointer[i] != 0);
            divide(i, from.divisor[i]);
        }
    }

    static RelayArrays[] grow(RelayArrays[] table, int name) {
        return name < table.length ? table : Arrays.copyOf(table, Math.max(name + 1, table.length * 2));
    }
}
