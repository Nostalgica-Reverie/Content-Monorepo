package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.client.model.ModelShulker;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityShulkerBoxRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes.Result;

@Desugar
record ShulkerBoxMesher(EntityMesh mesh, EntitySprite[] sprites) implements BlockEntityMesher {
    private static final float SCALE = 0.9995F, TURN = (float) Math.PI / 2;

    static ShulkerBoxMesher create(TextureMap atlas) {
        if (!ModelQuads.isVanilla(TileEntityShulkerBoxRenderer.class) || !ModelQuads.isVanilla(ModelShulker.class)) {
            return null;
        }
        ModelShulker model = new ModelShulker();
        EntityMesh mesh = EntityMesh.of(model.base, model.lid);
        EntitySprite[] sprites = EntitySprite.addColors(atlas, "shulker/shulker_");
        return mesh != null && sprites != null ? new ShulkerBoxMesher(mesh, sprites) : null;
    }

    @Override
    public Class<TileEntityShulkerBoxRenderer> renderer() {
        return TileEntityShulkerBoxRenderer.class;
    }

    @Override
    public Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output) {
        if (!(state.getBlock() instanceof BlockShulkerBox) || Lids.isOpen(tileEntity)) {
            return Result.NONE;
        }
        EntitySprite sprite = this.sprites[BlockShulkerBox.getColorFromBlock(state.getBlock()).getMetadata()];
        if (!sprite.isLoaded()) {
            return Result.NONE;
        }
        Matrix4f pose = output.pose(0.5F, 1.5F, 0.5F).scale(1, -1, -1).translate(0, 1, 0).scale(SCALE).translate(0, -1, 0);
        switch (state.getValue(BlockShulkerBox.FACING)) {
            case DOWN -> pose.translate(0, 2, 0).rotateX(2 * TURN);
            case NORTH -> pose.translate(0, 1, 1).rotateX(TURN).rotateZ(2 * TURN);
            case SOUTH -> pose.translate(0, 1, -1).rotateX(TURN);
            case WEST -> pose.translate(-1, 1, 0).rotateX(TURN).rotateZ(-TURN);
            case EAST -> pose.translate(1, 1, 0).rotateX(TURN).rotateZ(TURN);
            default -> {
            }
        }
        output.write(this.mesh, pose, sprite);
        return Result.WHOLE;
    }
}
