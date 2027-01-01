package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityEnderChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes.Result;

@Desugar
record EnderChestMesher(EntityMesh mesh, EntitySprite sprite) implements BlockEntityMesher {
    static EnderChestMesher create(TextureMap atlas) {
        if (!ModelQuads.isVanilla(TileEntityEnderChestRenderer.class) || !ModelQuads.isVanilla(ModelChest.class)) {
            return null;
        }
        EntityMesh mesh = ChestMesher.closed(new ModelChest());
        EntitySprite sprite = EntitySprite.add(atlas, "chest/ender");
        return mesh != null && sprite != null ? new EnderChestMesher(mesh, sprite) : null;
    }

    @Override
    public Class<TileEntityEnderChestRenderer> renderer() {
        return TileEntityEnderChestRenderer.class;
    }

    @Override
    public Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output) {
        if (state.getBlock() != Blocks.ENDER_CHEST || !this.sprite.isLoaded() || Lids.isOpen(tileEntity)) {
            return Result.NONE;
        }
        output.write(this.mesh, ChestMesher.pose(output, state.getValue(BlockEnderChest.FACING), false), this.sprite);
        return Result.WHOLE;
    }
}
