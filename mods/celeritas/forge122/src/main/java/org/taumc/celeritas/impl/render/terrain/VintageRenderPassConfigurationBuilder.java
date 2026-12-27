package org.taumc.celeritas.impl.render.terrain;

import com.github.bsideup.jabel.Desugar;
import com.google.common.collect.ImmutableListMultimap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.BlockRenderLayer;
import org.embeddedt.embeddium.impl.render.chunk.RenderPassConfiguration;
import org.embeddedt.embeddium.impl.render.chunk.compile.sorting.QuadPrimitiveType;
import org.embeddedt.embeddium.impl.render.chunk.terrain.TerrainRenderPass;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.Material;
import org.embeddedt.embeddium.impl.render.chunk.terrain.material.parameters.AlphaCutoffParameter;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.embeddedt.embeddium.impl.render.chunk.terrain.sampling.AtlasEdgeMask;
import org.embeddedt.embeddium.impl.render.chunk.terrain.sampling.TerrainSampling;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.taumc.celeritas.CeleritasVintage;
import org.taumc.celeritas.impl.extensions.TextureMapExtension;

import java.util.Locale;
import java.util.Map;

public class VintageRenderPassConfigurationBuilder {

    public static final int ATLAS_EDGE_MASK_TEXTURE_UNIT = 3;

    /**
     * @param edgeMask if not null, the atlas is switched to LINEAR filtering for the pass and clamped using this mask
     */
    @Desugar
    private record VintagePipelineState(@Nullable AtlasEdgeMask edgeMask) implements TerrainRenderPass.PipelineState {
        @Override
        public void setup() {
            // Forcefully reset the mipmap state to the expected value for terrain. Mods sometimes manage to corrupt it.
            setAtlasFiltering(this.edgeMask != null);

            if (this.edgeMask != null) {
                var glState = GLStateManagerGlStateService.INSTANCE;
                int previous = glState.activateTextureUnit(OpenGlHelper.defaultTexUnit + ATLAS_EDGE_MASK_TEXTURE_UNIT);
                GlStateManager.bindTexture(this.edgeMask.handle());
                this.edgeMask.upload();
                glState.activateTextureUnit(previous);
            }
        }

        @Override
        public void clear() {
            if (this.edgeMask != null) {
                GLStateManagerGlStateService.INSTANCE.bindTexture(ATLAS_EDGE_MASK_TEXTURE_UNIT, GL11.GL_TEXTURE_2D, 0);
                // Everything else that samples the block atlas expects NEAREST filtering
                setAtlasFiltering(false);
            }
        }

        private static void setAtlasFiltering(boolean linear) {
            boolean mipped = Minecraft.getMinecraft().gameSettings.mipmapLevels > 0;
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            ((AbstractTexture) Minecraft.getMinecraft().getTextureManager().getTexture(TextureMap.LOCATION_BLOCKS_TEXTURE)).setBlurMipmapDirect(linear, mipped);
        }
    }

    private static TerrainSampling createTerrainSampling() {
        if (!CeleritasVintage.options().quality.useRgssTextureFiltering) {
            return TerrainSampling.NATIVE;
        }

        var atlas = (TextureMapExtension) Minecraft.getMinecraft().getTextureMapBlocks();
        var mask = AtlasEdgeMask.create(atlas.celeritas$getWidth(), atlas.celeritas$getHeight(), atlas.celeritas$getMipLevel(), atlas.celeritas$getSpriteRects());

        if (mask == null) {
            return TerrainSampling.NATIVE;
        }

        return new TerrainSampling.EdgeMasked(TerrainSampling.Filter.RGSS, mask);
    }

    private static TerrainRenderPass.TerrainRenderPassBuilder builderForRenderType(BlockRenderLayer chunkRenderType, ChunkVertexType vertexType, TerrainRenderPass.PipelineState pipelineState) {
        return TerrainRenderPass.builder().chunkFadeInDurationMs(CeleritasVintage.options().quality.chunkFadeInDuration).pipelineState(pipelineState).vertexType(vertexType).primitiveType(QuadPrimitiveType.TRIANGULATED);
    }

    public static RenderPassConfiguration<BlockRenderLayer> build(ChunkVertexType vertexType) {
        var sampling = createTerrainSampling();
        var pipelineState = new VintagePipelineState(sampling instanceof TerrainSampling.EdgeMasked masked ? masked.mask() : null);

        // First, build the main passes
        TerrainRenderPass solidPass, cutoutMippedPass, translucentPass;

        solidPass = builderForRenderType(BlockRenderLayer.SOLID, vertexType, pipelineState)
                .name("solid")
                .fragmentDiscard(false)
                .useReverseOrder(false)
                .build();
        cutoutMippedPass = builderForRenderType(BlockRenderLayer.CUTOUT_MIPPED, vertexType, pipelineState)
                .name("cutout_mipped")
                .fragmentDiscard(true)
                .useReverseOrder(false)
                .build();
        translucentPass = builderForRenderType(BlockRenderLayer.TRANSLUCENT, vertexType, pipelineState)
                .name("translucent")
                .fragmentDiscard(false)
                .useReverseOrder(true)
                .useTranslucencySorting(CeleritasVintage.options().performance.useTranslucentFaceSorting)
                .build();

        ImmutableListMultimap.Builder<BlockRenderLayer, TerrainRenderPass> vanillaRenderStages = ImmutableListMultimap.builder();

        // Build the materials for the vanilla render passes
        Material solidMaterial, cutoutMaterial, cutoutMippedMaterial, translucentMaterial;
        solidMaterial = new Material(solidPass, AlphaCutoffParameter.ZERO, true);
        translucentMaterial = new Material(translucentPass, AlphaCutoffParameter.ZERO, true);
        cutoutMippedMaterial = new Material(cutoutMippedPass, AlphaCutoffParameter.HALF, true);

        vanillaRenderStages.put(BlockRenderLayer.SOLID, solidPass);
        vanillaRenderStages.put(BlockRenderLayer.TRANSLUCENT, translucentPass);

        if (CeleritasVintage.options().performance.useRenderPassConsolidation) {
            cutoutMaterial = new Material(cutoutMippedPass, AlphaCutoffParameter.HALF, false);
            vanillaRenderStages.put(BlockRenderLayer.SOLID, cutoutMippedPass);
        } else {
            TerrainRenderPass cutoutPass;

            cutoutPass = builderForRenderType(BlockRenderLayer.CUTOUT, vertexType, pipelineState)
                    .name("cutout")
                    .fragmentDiscard(true)
                    .useReverseOrder(false)
                    .build();

            cutoutMaterial = new Material(cutoutPass, AlphaCutoffParameter.HALF, false);
            vanillaRenderStages.put(BlockRenderLayer.CUTOUT, cutoutPass);
            vanillaRenderStages.put(BlockRenderLayer.CUTOUT_MIPPED, cutoutMippedPass);
        }

        // Now build the material map
        Map<BlockRenderLayer, Material> renderTypeToMaterialMap = new Reference2ReferenceOpenHashMap<>(4,
                Reference2ReferenceOpenHashMap.VERY_FAST_LOAD_FACTOR);

        renderTypeToMaterialMap.put(BlockRenderLayer.SOLID, solidMaterial);
        renderTypeToMaterialMap.put(BlockRenderLayer.CUTOUT, cutoutMaterial);
        renderTypeToMaterialMap.put(BlockRenderLayer.CUTOUT_MIPPED, cutoutMippedMaterial);
        renderTypeToMaterialMap.put(BlockRenderLayer.TRANSLUCENT, translucentMaterial);

        for (BlockRenderLayer layer : BlockRenderLayer.values()) {
            if (!renderTypeToMaterialMap.containsKey(layer)) {
                CeleritasVintage.logger().warn("Falling back to cutout-like behavior for custom block render layer '{}'", layer);
                TerrainRenderPass pass = builderForRenderType(layer, vertexType, pipelineState).name(layer.name().toLowerCase(Locale.ROOT)).fragmentDiscard(true).useReverseOrder(false).build();
                Material material = new Material(pass, AlphaCutoffParameter.HALF, true);
                vanillaRenderStages.put(layer, pass);
                renderTypeToMaterialMap.put(layer, material);
            }
        }

        var vanillaRenderStageMap = vanillaRenderStages.build();

        return new RenderPassConfiguration<>(renderTypeToMaterialMap,
                vanillaRenderStageMap.asMap(),
                solidMaterial,
                cutoutMippedMaterial,
                translucentMaterial,
                sampling);
    }
}
