package org.taumc.celeritas.mixin.features.model;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.BakedItemModel;
import net.minecraftforge.client.model.ItemLayerModel;
import net.minecraftforge.common.model.TRSRTransformation;
import org.embeddedt.embeddium.impl.model.item.ItemLayerMesher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.impl.extensions.GuiItemModelExtension;
import org.taumc.celeritas.impl.model.SpriteLayerTexels;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds generated item models as a watertight mesh, so there are no gaps between their faces (MC-73186); see
 * {@link ItemLayerMesher}. GUIs draw a single back-face quad per layer instead (see {@link BakedGuiItemModelMixin}).
 */
@Mixin(value = ItemLayerModel.class, remap = false)
public class ItemLayerModelMixin {
    @Unique
    private static final float FRONT_Z = 7.5f / 16f;

    @Unique
    private static final float BACK_Z = 8.5f / 16f;

    @Shadow
    private static BakedQuad buildQuad(VertexFormat format, Optional<TRSRTransformation> transform, EnumFacing side, TextureAtlasSprite sprite, int tint,
                                       float x0, float y0, float z0, float u0, float v0,
                                       float x1, float y1, float z1, float u1, float v1,
                                       float x2, float y2, float z2, float u2, float v2,
                                       float x3, float y3, float z3, float u3, float v3) {
        throw new AssertionError();
    }

    @Inject(method = "getQuadsForSprite", at = @At("HEAD"), cancellable = true)
    private static void celeritas$buildWatertightQuads(int tint, TextureAtlasSprite sprite, VertexFormat format, Optional<TRSRTransformation> transform,
                                                        CallbackInfoReturnable<ImmutableList<BakedQuad>> cir) {
        ImmutableList.Builder<BakedQuad> builder = ImmutableList.builder();
        celeritas$addMesh(builder, new TextureAtlasSprite[] { sprite }, new int[] { tint }, format, transform);
        cir.setReturnValue(builder.build());
    }

    @WrapOperation(method = "bake", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/model/ItemLayerModel;getQuadsForSprite(ILnet/minecraft/client/renderer/texture/TextureAtlasSprite;Lnet/minecraft/client/renderer/vertex/VertexFormat;Ljava/util/Optional;)Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<BakedQuad> celeritas$collectLayer(int tint, TextureAtlasSprite sprite, VertexFormat format, Optional<TRSRTransformation> transform,
                                                            Operation<ImmutableList<BakedQuad>> original,
                                                            @Share("sprites") LocalRef<List<TextureAtlasSprite>> sprites) {
        if (sprites.get() == null) {
            sprites.set(new ArrayList<>());
        }
        sprites.get().add(sprite);
        // The layers are meshed together once all of them are known.
        return ImmutableList.of();
    }

    @ModifyExpressionValue(method = "bake", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/ImmutableList$Builder;build()Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<BakedQuad> celeritas$buildLayers(ImmutableList<BakedQuad> quads, @Local(argsOnly = true) VertexFormat format,
                                                           @Local Optional<TRSRTransformation> transform,
                                                           @Share("sprites") LocalRef<List<TextureAtlasSprite>> sprites,
                                                           @Share("guiQuads") LocalRef<ImmutableList<BakedQuad>> guiQuads) {
        if (sprites.get() == null) {
            return quads;
        }

        TextureAtlasSprite[] layers = sprites.get().toArray(new TextureAtlasSprite[0]);
        int[] tints = new int[layers.length];
        ImmutableList.Builder<BakedQuad> gui = ImmutableList.builder();
        for (int i = 0; i < layers.length; i++) {
            tints[i] = i;
            TextureAtlasSprite sprite = layers[i];
            // The back face as Forge builds it, which faces the screen in GUIs.
            gui.add(buildQuad(format, transform, EnumFacing.SOUTH, sprite, i,
                    0, 0, BACK_Z, sprite.getMinU(), sprite.getMaxV(),
                    1, 0, BACK_Z, sprite.getMaxU(), sprite.getMaxV(),
                    1, 1, BACK_Z, sprite.getMaxU(), sprite.getMinV(),
                    0, 1, BACK_Z, sprite.getMinU(), sprite.getMinV()));
        }
        guiQuads.set(gui.build());

        ImmutableList.Builder<BakedQuad> builder = ImmutableList.builder();
        builder.addAll(quads);
        celeritas$addMesh(builder, layers, tints, format, transform);
        return builder.build();
    }

    @ModifyExpressionValue(method = "bake", at = @At(value = "NEW", target = "net/minecraftforge/client/model/BakedItemModel"))
    private BakedItemModel celeritas$attachGuiQuads(BakedItemModel model, @Share("guiQuads") LocalRef<ImmutableList<BakedQuad>> guiQuads) {
        if (guiQuads.get() != null) {
            ((GuiItemModelExtension) model).celeritas$setGuiQuads(guiQuads.get());
        }
        return model;
    }

    /**
     * Adds the watertight mesh of the given layers (see {@link ItemLayerMesher}).
     */
    @Unique
    private static void celeritas$addMesh(ImmutableList.Builder<BakedQuad> builder, TextureAtlasSprite[] sprites, int[] tints,
                                          VertexFormat format, Optional<TRSRTransformation> transform) {
        List<ItemLayerMesher.LayerTexels> texels = new ArrayList<>();
        for (TextureAtlasSprite sprite : sprites) {
            texels.add(new SpriteLayerTexels(sprite));
        }
        List<ItemLayerMesher.LayerMesh> meshes = ItemLayerMesher.build(texels);

        for (int l = 0; l < sprites.length; l++) {
            TextureAtlasSprite sprite = sprites[l];
            ItemLayerMesher.LayerMesh mesh = meshes.get(l);
            int width = mesh.width(), height = mesh.height();

            for (ItemLayerMesher.SideFace side : mesh.sideFaces()) {
                EnumFacing facing;
                if (side.dy() < 0) {
                    facing = EnumFacing.UP;
                } else if (side.dy() > 0) {
                    facing = EnumFacing.DOWN;
                } else if (side.dx() < 0) {
                    facing = EnumFacing.WEST;
                } else {
                    facing = EnumFacing.EAST;
                }
                // The texture's top row is at the top of the model.
                float x0 = (float) side.x0() / width, y0 = 1f - (float) side.y0() / height;
                float x1 = (float) side.x1() / width, y1 = 1f - (float) side.y1() / height;
                builder.add(buildQuad(format, transform, facing, sprite, tints[l],
                        x0, y0, BACK_Z, celeritas$u(sprite, side.u(0) / width), celeritas$v(sprite, side.v(0) / height),
                        x1, y1, BACK_Z, celeritas$u(sprite, side.u(1) / width), celeritas$v(sprite, side.v(1) / height),
                        x1, y1, FRONT_Z, celeritas$u(sprite, side.u(2) / width), celeritas$v(sprite, side.v(2) / height),
                        x0, y0, FRONT_Z, celeritas$u(sprite, side.u(3) / width), celeritas$v(sprite, side.v(3) / height)));
            }

            for (ItemLayerMesher.Piece piece : mesh.pieces()) {
                float[] x = new float[4], y = new float[4], u = new float[4], v = new float[4];
                for (int c = 0; c < 4; c++) {
                    x[c] = (float) piece.x(c) / width;
                    y[c] = 1f - (float) piece.y(c) / height;
                    u[c] = celeritas$u(sprite, piece.u(c) / width);
                    v[c] = celeritas$v(sprite, piece.v(c) / height);
                }
                // The pieces are wound for the front face; the back face uses their corners in reverse.
                builder.add(buildQuad(format, transform, EnumFacing.NORTH, sprite, tints[l],
                        x[0], y[0], FRONT_Z, u[0], v[0],
                        x[1], y[1], FRONT_Z, u[1], v[1],
                        x[2], y[2], FRONT_Z, u[2], v[2],
                        x[3], y[3], FRONT_Z, u[3], v[3]));
                builder.add(buildQuad(format, transform, EnumFacing.SOUTH, sprite, tints[l],
                        x[3], y[3], BACK_Z, u[3], v[3],
                        x[2], y[2], BACK_Z, u[2], v[2],
                        x[1], y[1], BACK_Z, u[1], v[1],
                        x[0], y[0], BACK_Z, u[0], v[0]));
            }
        }
    }

    @Unique
    private static float celeritas$u(TextureAtlasSprite sprite, float fraction) {
        return sprite.getInterpolatedU(16f * fraction);
    }

    @Unique
    private static float celeritas$v(TextureAtlasSprite sprite, float fraction) {
        return sprite.getInterpolatedV(16f * fraction);
    }
}
