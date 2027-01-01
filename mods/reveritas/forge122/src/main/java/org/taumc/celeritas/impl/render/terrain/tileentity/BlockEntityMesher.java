package org.taumc.celeritas.impl.render.terrain.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

interface BlockEntityMesher {
    Class<? extends TileEntitySpecialRenderer<?>> renderer();

    BlockEntityMeshes.Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output);
}
