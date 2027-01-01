package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderItemFrame;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.item.ItemMap;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class ItemFrameMeshes {
    private static final boolean ENABLED = !"false".equals(System.getProperty("reveritas.itemFrameMeshes"));
    private static final ModelResourceLocation[] LOCATIONS = {
            null, new ModelResourceLocation("item_frame", "normal"), new ModelResourceLocation("item_frame", "map")
    };

    private static final IBakedModel[] models = new IBakedModel[LOCATIONS.length];
    private static final EntityMesh[] meshes = new EntityMesh[LOCATIONS.length];
    private static Boolean vanilla;

    private ItemFrameMeshes() {
    }

    public static List<Placed> find(World world, int x, int y, int z) {
        var lists = world.getChunk(x, z).getEntityLists();
        if (y < 0 || y >= lists.length || lists[y].isEmpty()) {
            return ImmutableList.of();
        }
        List<Placed> found = new ArrayList<>();
        for (EntityItemFrame frame : lists[y].getByClass(EntityItemFrame.class)) {
            BlockPos pos = frame.getHangingPosition();
            if (pos != null && pos.getX() >> 4 == x && pos.getY() >> 4 == y && pos.getZ() >> 4 == z) {
                int kind = kind(frame);
                found.add(new Placed(frame, pos, frame.rotationYaw, kind, canMesh(frame) ? mesh(kind) : null));
            }
        }
        return found;
    }

    private static boolean canMesh(EntityItemFrame frame) {
        if (!ENABLED || frame.getClass() != EntityItemFrame.class || ShaderModBridge.areShadersEnabled()) {
            return false;
        }
        if (vanilla == null) {
            vanilla = ModelQuads.isVanilla(RenderItemFrame.class);
        }
        Render<?> renderer = Minecraft.getMinecraft().getRenderManager().getEntityRenderObject(frame);
        return vanilla && renderer != null && renderer.getClass() == RenderItemFrame.class;
    }

    private static EntityMesh mesh(int kind) {
        IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelShapes().getModelManager().getModel(LOCATIONS[kind]);
        if (models[kind] != model) {
            models[kind] = model;
            meshes[kind] = EntityMesh.of(model);
        }
        return meshes[kind];
    }

    private static int kind(EntityItemFrame frame) {
        return frame.getDisplayedItem().getItem() instanceof ItemMap ? MeshedFrame.MAP : MeshedFrame.ITEM;
    }

    public static boolean isMeshed(EntityItemFrame frame) {
        int kind = ((MeshedFrame) frame).celeritas$getMeshedKind();
        return kind != MeshedFrame.NONE && kind == kind(frame);
    }

    public static boolean isMap(EntityItemFrame frame) {
        return kind(frame) == MeshedFrame.MAP;
    }

    @Desugar
    public record Placed(EntityItemFrame frame, BlockPos pos, float yaw, int kind, EntityMesh mesh) {
        public void write(IBlockAccess world, ChunkBuildBuffers buffers, Collection<TextureAtlasSprite> animatedSprites) {
            if (this.mesh == null) {
                return;
            }
            Matrix4f pose = new Matrix4f().translation((this.pos.getX() & 15) + 0.5F, (this.pos.getY() & 15) + 0.5F, (this.pos.getZ() & 15) + 0.5F);
            pose.rotateY((float) Math.toRadians(180 - this.yaw)).translate(-0.5F, -0.5F, -0.5F);
            var material = buffers.getRenderPassConfiguration().getMaterialForRenderType(BlockRenderLayer.CUTOUT_MIPPED);
            this.mesh.write(pose, null, world.getCombinedLight(this.pos, 0), buffers, material);
            animatedSprites.addAll(this.mesh.animatedSprites);
        }

        void mark(boolean shown) {
            ((MeshedFrame) this.frame).celeritas$setMeshedKind(shown && this.mesh != null ? this.kind : MeshedFrame.NONE);
        }
    }
}
