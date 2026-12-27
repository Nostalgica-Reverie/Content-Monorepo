package org.embeddedt.embeddium.impl.render.chunk;

import it.unimi.dsi.fastutil.objects.Reference2ReferenceMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import org.embeddedt.embeddium.impl.gl.array.GlVertexArray;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexAttributeFormat;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexFormat;
import org.embeddedt.embeddium.impl.gl.debug.GLDebug;
import org.embeddedt.embeddium.impl.gl.device.CommandList;
import org.embeddedt.embeddium.impl.gl.device.RenderDevice;
import org.embeddedt.embeddium.impl.gl.state.GlStateService;
import org.embeddedt.embeddium.impl.gl.tessellation.*;
import org.embeddedt.embeddium.impl.render.chunk.compile.sorting.ChunkPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.data.SectionRenderDataStorage;
import org.embeddedt.embeddium.impl.render.chunk.fog.FogService;
import org.embeddedt.embeddium.impl.render.chunk.lists.ChunkRenderListIterable;
import org.embeddedt.embeddium.impl.render.chunk.lists.ChunkRenderList;
import org.embeddedt.embeddium.impl.render.chunk.multidraw.BatchAssembler;
import org.embeddedt.embeddium.impl.render.chunk.multidraw.CachedBatch;
import org.embeddedt.embeddium.impl.render.chunk.region.RenderRegion;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderInterface;
import org.embeddedt.embeddium.impl.render.chunk.shader.ChunkShaderTextureSlot;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexLayout;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.VertexFetchMode;
import org.embeddedt.embeddium.impl.render.viewport.CameraTransform;
import org.taumc.celeritas.lwjgl.GL11;
import org.taumc.celeritas.lwjgl.GL13;

import java.util.Iterator;

public abstract class DefaultChunkRenderer extends ShaderChunkRenderer {
    private final Reference2ReferenceMap<ChunkPrimitiveType, SharedQuadIndexBuffer.Handle> sharedIndexBuffers;

    private final BatchAssembler.TessellationProvider tessellationProvider = this::prepareTessellation;

    /**
     * The texture unit that pulled passes read vertex data from. Loaders bind their own textures to low units, so this
     * stays clear of them. Shader pack programs reserve it when they pull vertex data.
     */
    public static final int VERTEX_DATA_TEXTURE_UNIT = 15;

    public static final int SKY_TEXTURE_UNIT = 14;

    /**
     * Stands in for vertex attributes in pulled passes. Compatibility profiles leave a draw undefined when attribute
     * array 0 is disabled, and pulled shaders don't declare any attributes.
     */
    private static final GlVertexFormat PLACEHOLDER_ATTRIBUTE_FORMAT = GlVertexFormat.builder(4)
            .addElement("celeritas_Placeholder", 0, GlVertexAttributeFormat.UNSIGNED_BYTE, 4, true, false)
            .build();

    private final GlStateService glState;
    protected final BatchAssembler batchAssembler;

    private TerrainRenderPass currentRenderPass;
    private GlVertexFormat currentVertexFormat;

    public DefaultChunkRenderer(RenderDevice device, RenderPassConfiguration<?> renderPassConfiguration, FogService fogService, GlStateService glState) {
        super(device, renderPassConfiguration, fogService);

        this.glState = glState;
        this.batchAssembler = new BatchAssembler(device);

        this.sharedIndexBuffers = new Reference2ReferenceOpenHashMap<>();
    }

    /**
     * The view returned by {@link #getRenderView()} when only the player camera is being rendered.
     */
    public static final Object DEFAULT_VIEW = new Object();

    protected boolean useBlockFaceCulling() {
        return true;
    }

    /**
     * {@return the view being rendered} A view is a sentinel object that stands for one perspective the world is
     * rendered from, such as the player camera or a shader pack's shadow camera. Each view keeps its own cached
     * batches, so views that alternate within a frame don't rebuild each other's. Views are compared by identity and
     * must come from a small fixed set, since every distinct view adds an entry to every region's batch cache.
     */
    protected Object getRenderView() {
        return DEFAULT_VIEW;
    }

    protected final SharedQuadIndexBuffer.Handle getSharedIndexBuffer(ChunkPrimitiveType type, CommandList commandList) {
        var buffer = this.sharedIndexBuffers.get(type);
        if (buffer == null) {
            buffer = SharedQuadIndexBuffer.acquire(commandList, type);
            this.sharedIndexBuffers.put(type, buffer);
        }
        return buffer;
    }

    protected abstract void configureShaderInterface(ChunkShaderInterface shader);

    @Override
    public void render(ChunkRenderMatrices matrices,
                       CommandList commandList,
                       ChunkRenderListIterable renderLists,
                       TerrainRenderPass renderPass,
                       CameraTransform occlusionCamera,
                       CameraTransform camera) {
        if (!renderLists.hasPass(renderPass)) {
            return;
        }

        this.begin(renderPass);

        // If there is no active program, shader compilation probably failed, and we can't render anything.
        if (this.activeProgram != null) {
            boolean useBlockFaceCulling = this.useBlockFaceCulling();

            GLDebug.pushGroup(770, renderPass.name() + " terrain pass");

            ChunkShaderInterface shader = this.activeProgram.getInterface();
            shader.setProjectionMatrix(matrices.projection());
            shader.setModelViewMatrix(matrices.modelView());

            var primitiveType = shader.getPrimitiveType();

            Iterator<ChunkRenderList> iterator = renderLists.iterator(renderPass.isReverseOrder());

            this.currentRenderPass = renderPass;

            boolean pulled = renderPass.vertexFetchMode() == VertexFetchMode.PULLED;

            this.bindSkyTexture();

            int previousActiveTexture = 0;

            if (pulled) {
                this.currentVertexFormat = PLACEHOLDER_ATTRIBUTE_FORMAT;
                previousActiveTexture = this.glState.activateTextureUnit(GL13.GL_TEXTURE0 + VERTEX_DATA_TEXTURE_UNIT);
            } else {
                this.currentVertexFormat = ChunkVertexLayout.requireAttributes(renderPass.vertexType().getLayout());
            }

            this.configureShaderInterface(shader);

            if (pulled) {
                shader.setTextureSlot(ChunkShaderTextureSlot.VERTEX_DATA, VERTEX_DATA_TEXTURE_UNIT);
            }

            long timestamp = System.nanoTime();

            useBlockFaceCulling = useBlockFaceCulling && !renderPass.isSorted();
            var cacheParams = new SectionRenderDataStorage.BatchCacheParams(useBlockFaceCulling, this.getRenderView());

            while (iterator.hasNext()) {
                ChunkRenderList renderList = iterator.next();

                var region = renderList.getRegion();
                var storage = region.getStorage(renderPass);

                if (storage == null) {
                    continue;
                }

                var cached = this.getRegionBatch(commandList, region, storage, renderList, occlusionCamera, renderPass,
                        useBlockFaceCulling, cacheParams);

                var batch = cached.getBatch();

                if (batch != null && !batch.isEmpty()) {
                    if (!renderPass.isSorted()) {
                        getSharedIndexBuffer(renderPassConfiguration.getPrimitiveTypeForPass(renderPass), commandList)
                                .ensureCapacity(commandList, batch.getIndexBufferSize());
                    }

                    if (pulled) {
                        region.getResources().bindVertexDataTexture(this.device.getDeviceFunctions());
                    }

                    setModelMatrixUniforms(shader, region, camera);
                    shader.setSectionFadeProgress(timestamp, region.getSectionLoadTimes(), region.getNewestSectionLoadTime());
                    batch.execute(commandList, cached.getTessellation(), primitiveType);
                }
            }

            if (pulled) {
                this.glState.activateTextureUnit(previousActiveTexture);
            }

            this.currentVertexFormat = null;
            this.currentRenderPass = null;

            GLDebug.popGroup();
        }

        this.end(renderPass);
    }

    private CachedBatch getRegionBatch(CommandList commandList,
                                       RenderRegion region,
                                       SectionRenderDataStorage storage,
                                       ChunkRenderList renderList,
                                       CameraTransform occlusionCamera,
                                       TerrainRenderPass renderPass,
                                       boolean useBlockFaceCulling,
                                       SectionRenderDataStorage.BatchCacheParams cacheParams) {
        var cached = storage.getCachedMultiDrawBatch(commandList, cacheParams);

        if (cached == null || !cached.isValidFor(renderList.getSectionsWithGeometry(), renderList.getSectionsWithGeometryCount(),
                occlusionCamera.intX, occlusionCamera.intY, occlusionCamera.intZ)) {
            cached = this.batchAssembler.createCachedBatch(region, storage, renderList, occlusionCamera, renderPass,
                    useBlockFaceCulling, commandList, this.tessellationProvider);

            storage.storeCachedMultiDrawBatch(commandList, cacheParams, cached);
        }

        return cached;
    }

    private void bindSkyTexture() {
        int skyTexture = this.environment.fogService().getSkyTexture();

        if (skyTexture != 0) {
            this.glState.bindTexture(SKY_TEXTURE_UNIT, GL11.GL_TEXTURE_2D, skyTexture);
        }
    }

    private static void setModelMatrixUniforms(ChunkShaderInterface shader, RenderRegion region, CameraTransform camera) {
        float x = getCameraTranslation(region.getOriginX(), camera.intX, camera.fracX);
        float y = getCameraTranslation(region.getOriginY(), camera.intY, camera.fracY);
        float z = getCameraTranslation(region.getOriginZ(), camera.intZ, camera.fracZ);

        shader.setRegionOffset(x, y, z);
    }

    private static float getCameraTranslation(int chunkBlockPos, int cameraBlockPos, float cameraPos) {
        return (chunkBlockPos - cameraBlockPos) - cameraPos;
    }

    private GlTessellation prepareTessellation(CommandList commandList, RenderRegion region, TerrainRenderPass pass) {
        var resources = region.getResources();
        var key = pass.tessellationKey();

        var tessellation = resources.getTessellation(key);

        if (tessellation == null) {
            tessellation = this.createRegionTessellation(commandList, resources);
            resources.updateTessellation(commandList, key, tessellation);
        }

        return tessellation;
    }

    protected TessellationBinding[] makeTessellationBindingArray(CommandList commandList, RenderRegion.DeviceResources resources) {
        return new TessellationBinding[] {
                TessellationBinding.forVertexBuffer(resources.getVertexBuffer(), this.currentVertexFormat),
                TessellationBinding.forElementBuffer(this.currentRenderPass.isSorted() ? resources.getIndexBuffer() : this.getSharedIndexBuffer(this.renderPassConfiguration.getPrimitiveTypeForPass(this.currentRenderPass), commandList).getBufferObject())
        };
    }

    protected GlTessellation createRegionTessellation(CommandList commandList, RenderRegion.DeviceResources resources) {
        var bindings = makeTessellationBindingArray(commandList, resources);
        GlVertexArrayTessellation tessellation = new GlVertexArrayTessellation(new GlVertexArray(), bindings);
        tessellation.init(commandList);

        return tessellation;
    }

    @Override
    public void delete(CommandList commandList) {
        super.delete(commandList);

        this.sharedIndexBuffers.values().forEach(buffer -> buffer.release(commandList));
        this.sharedIndexBuffers.clear();
    }
}
