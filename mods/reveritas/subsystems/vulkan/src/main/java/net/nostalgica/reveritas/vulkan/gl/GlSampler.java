package net.nostalgica.reveritas.vulkan.gl;

/** Sampler object. Uses the same parameter fields as a texture so both share one sampler cache. */
public final class GlSampler {
    public final int name;
    public final GlTexture parameters;

    public GlSampler(int name) {
        this.name = name;
        this.parameters = new GlTexture(0);
    }
}
