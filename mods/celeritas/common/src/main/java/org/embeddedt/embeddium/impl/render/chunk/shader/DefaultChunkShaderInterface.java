package org.embeddedt.embeddium.impl.render.chunk.shader;

import org.embeddedt.embeddium.impl.gl.shader.ShaderBindingContext;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformFloat3v;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformFloatArray;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformInt;
import org.embeddedt.embeddium.impl.gl.shader.uniform.GlUniformMatrix4f;
import org.embeddedt.embeddium.impl.gl.tessellation.GlPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.compile.sorting.QuadPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.VertexFetchGenerator;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.VertexFetchMode;
import org.joml.Matrix4fc;
import org.taumc.celeritas.lwjgl.MemoryStack;
import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import java.nio.FloatBuffer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * A forward-rendering shader program for chunks.
 */
public class DefaultChunkShaderInterface implements ChunkShaderInterface {
    private final Map<ChunkShaderTextureSlot, GlUniformInt> uniformTextures;

    private final GlUniformMatrix4f uniformModelViewMatrix;
    private final GlUniformMatrix4f uniformProjectionMatrix;
    private final GlUniformFloat3v uniformRegionOffset;
    private final GlUniformFloatArray uniformChunkFade;
    private final long fadeDurationNanos;

    // Whether the uniform currently holds 1.0 for every section, which every fully faded region can reuse.
    private boolean uploadedFullyFaded;

    // The additional shader components used by this program in order to setup the appropriate GL state
    private final List<? extends ChunkShaderComponent> components;

    private GlPrimitiveType primitiveType;

    public DefaultChunkShaderInterface(ShaderBindingContext context, ChunkShaderOptions options, ChunkShaderEnvironment environment) {
        this.uniformModelViewMatrix = context.bindUniform("u_ModelViewMatrix", GlUniformMatrix4f::new);
        this.uniformProjectionMatrix = context.bindUniform("u_ProjectionMatrix", GlUniformMatrix4f::new);
        this.uniformRegionOffset = context.bindUniform("u_RegionOffset", GlUniformFloat3v::new);
        this.uniformChunkFade = context.bindUniformIfPresent("celeritas_ChunkFade", GlUniformFloatArray::new);
        this.fadeDurationNanos = TimeUnit.MILLISECONDS.toNanos(options.pass().chunkFadeInDurationMs());

        this.uniformTextures = new EnumMap<>(ChunkShaderTextureSlot.class);
        this.uniformTextures.put(ChunkShaderTextureSlot.BLOCK, context.bindUniform("u_BlockTex", GlUniformInt::new));
        if (!options.pass().hasNoLightmap()) {
            this.uniformTextures.put(ChunkShaderTextureSlot.LIGHT, context.bindUniform("u_LightTex", GlUniformInt::new));
        }
        if (options.pass().vertexFetchMode() == VertexFetchMode.PULLED) {
            this.uniformTextures.put(ChunkShaderTextureSlot.VERTEX_DATA, context.bindUniform(VertexFetchGenerator.VERTEX_DATA_SAMPLER, GlUniformInt::new));
        }

        var edgeMaskUniform = context.bindUniformIfPresent("u_AtlasEdgeMask", GlUniformInt::new);
        if (edgeMaskUniform != null) {
            this.uniformTextures.put(ChunkShaderTextureSlot.ATLAS_EDGE_MASK, edgeMaskUniform);
        }

        this.components = options.components().stream().map(c -> c.create(context, environment)).toList();
    }

    @Deprecated // the shader interface should not modify pipeline state
    public void setupState(TerrainRenderPass pass) {
        if (pass.primitiveType() == QuadPrimitiveType.DIRECT) {
            primitiveType = GlPrimitiveType.QUADS;
        } else if (pass.primitiveType() == QuadPrimitiveType.TRIANGULATED) {
            primitiveType = GlPrimitiveType.TRIANGLES;
        } else {
            throw new IllegalArgumentException("Unknown primitive type");
        }

        for (var c : this.components) {
            c.setup();
        }
    }

    @Override
    public GlPrimitiveType getPrimitiveType() {
        return primitiveType;
    }

    public void setProjectionMatrix(Matrix4fc matrix) {
        this.uniformProjectionMatrix.set(matrix);
    }

    public void setModelViewMatrix(Matrix4fc matrix) {
        this.uniformModelViewMatrix.set(matrix);
    }

    public void setRegionOffset(float x, float y, float z) {
        this.uniformRegionOffset.set(x, y, z);
    }

    public void setTextureSlot(ChunkShaderTextureSlot slot, int val) {
        var uniform = this.uniformTextures.get(slot);

        if (uniform != null) {
            uniform.setInt(val);
        }
    }

    @Override
    public void setSectionFadeProgress(long timestamp, long[] loadTimes, long newestLoadTime) {
        var uniform = this.uniformChunkFade;

        if (uniform == null) {
            return;
        }

        boolean fullyFaded = timestamp - newestLoadTime >= this.fadeDurationNanos;

        if (fullyFaded && this.uploadedFullyFaded) {
            return;
        }

        try (MemoryStack stack = LWJGL.stackPush()) {
            FloatBuffer buf = stack.mallocFloat(loadTimes.length);
            long ptr = LWJGL.memAddress(buf);

            if (fullyFaded) {
                for (int i = 0; i < loadTimes.length; i++) {
                    LWJGL.memPutFloat(ptr + ((long) i << 2), 1.0f);
                }
            } else {
                float invDuration = 1.0f / this.fadeDurationNanos;

                for (int i = 0; i < loadTimes.length; i++) {
                    long loadTime = loadTimes[i];
                    float progress = loadTime == 0 ? 1.0f : Math.max(0.0f, Math.min(1.0f, (timestamp - loadTime) * invDuration));
                    LWJGL.memPutFloat(ptr + ((long) i << 2), progress);
                }
            }

            uniform.set(buf);
        }

        this.uploadedFullyFaded = fullyFaded;
    }
}
