package net.nostalgica.reveritas.vulkan.gl;

/** A GL buffer object. Its storage moves: glBufferData gives it a new range, so draws already recorded keep the old one. */
public final class GlBuffer {
    public final int name;
    public long vkBuffer;
    public long offset;
    public long size;
    /** Host address of byte 0, or 0 when the memory is not host visible. */
    public long mapped;
    /** VMA allocation owned by this object, or 0 when the range belongs to someone else. */
    public long allocation;
    public int usage;
    /** Bumped every time vkBuffer or offset changes, so cached bindings notice. */
    public int version;
    /** Last submission serial whose commands read or wrote this storage. */
    public long lastUsed;
    /** Client mapping handed out by glMapBuffer, or 0. */
    public long clientMap;
    public long mapOffset;
    public long mapLength;
    public int mapAccess;
    public boolean immutable;
    /** Bytes of the storage range, at least {@link #size}. */
    public long capacity;
    /** Serial of the last transfer recorded in the upload command buffer. */
    public long uploadSerial;
    /** Serial of the last GPU write, 0 when only the CPU wrote. */
    public long gpuWritten;
    /** Upload barrier epoch of the last write in the upload command buffer, with the bytes it covered. */
    public long uploadEpoch = -1;
    public long uploadStart, uploadEnd;
    public boolean hostCached;

    public GlBuffer(int name) {
        this.name = name;
    }
}
