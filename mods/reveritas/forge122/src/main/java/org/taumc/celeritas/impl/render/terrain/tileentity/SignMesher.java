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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes.Result;

@Desugar
record SignMesher(EntitySprite sprite, EntityMesh standing, EntityMesh hanging) implements BlockEntityMesher {
    private static final String TEXT_FIXES = "net.nostalgica.reveritas.mixin.Signs_TileEntitySignRenderer";

    static SignMesher create(TextureMap atlas) {
        if (!ModelQuads.isVanilla(TileEntitySignRenderer.class, TEXT_FIXES) || !ModelQuads.isVanilla(ModelSign.class)) {
            return null;
        }
        ModelSign model = new ModelSign();
        EntityMesh standing = EntityMesh.of(model.signBoard, model.signStick), hanging = EntityMesh.of(model.signBoard);
        EntitySprite sprite = EntitySprite.add(atlas, "sign");
        return standing != null && hanging != null && sprite != null ? new SignMesher(sprite, standing, hanging) : null;
    }

    static boolean isEmpty(TileEntitySign sign) {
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

    @Override
    public Class<TileEntitySignRenderer> renderer() {
        return TileEntitySignRenderer.class;
    }

    @Override
    public Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output) {
        boolean stands = state.getBlock() == Blocks.STANDING_SIGN;
        if (!this.sprite.isLoaded() || !stands && state.getBlock() != Blocks.WALL_SIGN) {
            return Result.NONE;
        }
        int metadata = state.getBlock().getMetaFromState(state);
        float angle = stands ? metadata * 360 / 16.0F : metadata == 2 ? 180 : metadata == 4 ? 90 : metadata == 5 ? -90 : 0;
        Matrix4f pose = output.pose(0.5F, 0.5F, 0.5F).rotateY((float) Math.toRadians(-angle));
        if (!stands) {
            pose.translate(0, -0.3125F, -0.4375F);
        }
        pose.scale(0.6666667F, -0.6666667F, -0.6666667F);
        output.write(stands ? this.standing : this.hanging, pose, this.sprite);
        return Result.PART;
    }
}
