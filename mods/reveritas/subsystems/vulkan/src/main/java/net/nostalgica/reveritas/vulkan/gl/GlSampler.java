package net.nostalgica.reveritas.vulkan.gl;

public final class GlSampler {
    public final int name;
    public final GlTexture parameters;

    public GlSampler(int name) {
        this.name = name;
        this.parameters = new GlTexture(0);
    }
}
