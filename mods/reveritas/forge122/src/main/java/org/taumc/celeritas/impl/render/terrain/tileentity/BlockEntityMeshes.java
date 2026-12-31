package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelSign;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySignRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;

public final class BlockEntityMeshes {
    private static final boolean ENABLED = !"false".equals(System.getProperty("reveritas.blockEntityMeshes"));

    private static volatile Signs signs;
    private static boolean drawingRest;

    private BlockEntityMeshes() {
    }

    @SubscribeEvent
    public static void addSprites(TextureStitchEvent.Pre event) {
        TextureMap atlas = event.getMap();
        if (!ENABLED || !atlas.getBasePath().equals("textures")) {
            return;
        }
        signs = Signs.create(atlas);
    }

    public static boolean add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, ChunkBuildBuffers buffers) {
        Signs signs = BlockEntityMeshes.signs;
        if (signs == null || tileEntity.getClass() != TileEntitySign.class || renderer.getClass() != TileEntitySignRenderer.class || ShaderModBridge.areShadersEnabled()) {
            return false;
        }
        return signs.add(state, pos, world, buffers);
    }

    public static boolean isFinished(TileEntity tileEntity) {
        if (!((MeshedBlockEntity) tileEntity).celeritas$isMeshed()) {
            return false;
        }
        TileEntitySign sign = (TileEntitySign) tileEntity;
        if (sign.lineBeingEdited >= 0) {
            return false;
        }
        for (ITextComponent line : sign.signText) {
            if (line != null && !(line instanceof TextComponentString text && text.getText().isEmpty() && text.getSiblings().isEmpty())) {
                return false;
            }
        }
        return true;
    }

    public static void setDrawingRest(boolean value) {
        drawingRest = value;
    }

    public static boolean isDrawingRest() {
        return drawingRest;
    }

    @Desugar
    private record Signs(EntitySprite sprite, EntityMesh board, EntityMesh stick) {
        private static final String TEXT_FIXES = "net.nostalgica.reveritas.mixin.Signs_TileEntitySignRenderer";

        static Signs create(TextureMap atlas) {
            if (!ModelQuads.isVanilla(TileEntitySignRenderer.class, TEXT_FIXES) || !ModelQuads.isVanilla(ModelSign.class)) {
                return null;
            }
            ModelSign model = new ModelSign();
            EntityMesh board = EntityMesh.of(model.signBoard), stick = EntityMesh.of(model.signStick);
            EntitySprite sprite = new EntitySprite("minecraft:entity/sign");
            return board != null && stick != null && atlas.setTextureEntry(sprite) ? new Signs(sprite, board, stick) : null;
        }

        boolean add(IBlockState state, BlockPos pos, IBlockAccess world, ChunkBuildBuffers buffers) {
            boolean standing = state.getBlock() == Blocks.STANDING_SIGN;
            if (!this.sprite.isLoaded() || !standing && state.getBlock() != Blocks.WALL_SIGN) {
                return false;
            }
            int metadata = state.getBlock().getMetaFromState(state);
            float angle = standing ? metadata * 360 / 16.0F : metadata == 2 ? 180 : metadata == 4 ? 90 : metadata == 5 ? -90 : 0;
            Matrix4f pose = new Matrix4f().translation((pos.getX() & 15) + 0.5F, (pos.getY() & 15) + 0.5F, (pos.getZ() & 15) + 0.5F);
            pose.rotateY((float) Math.toRadians(-angle));
            if (!standing) {
                pose.translate(0, -0.3125F, -0.4375F);
            }
            pose.scale(0.6666667F, -0.6666667F, -0.6666667F);
            var material = buffers.getRenderPassConfiguration().getMaterialForRenderType(BlockRenderLayer.CUTOUT);
            int light = world.getCombinedLight(pos, 0);
            this.board.write(pose, this.sprite, light, buffers, material);
            if (standing) {
                this.stick.write(pose, this.sprite, light, buffers, material);
            }
            return true;
        }
    }
}
