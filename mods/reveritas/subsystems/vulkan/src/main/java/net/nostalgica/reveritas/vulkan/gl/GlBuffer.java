package net.nostalgica.reveritas.vulkan.gl;

public final class GlBuffer {
    public final int name;
    public long vkBuffer;
    public long offset;
    public long size;
    public long mapped;
    public long allocation;
    public int usage;
    public int version;
    public long lastUsed;
    public long clientMap;
    public long mapOffset;
    public long mapLength;
    public int mapAccess;
    public boolean immutable;
    public long capacity;
    public long uploadSerial;
    public long gpuWritten;
    public long uploadEpoch = -1;
    public long uploadStart, uploadEnd;
    public boolean hostCached;

    public GlBuffer(int name) {
        this.name = name;
    }
}
