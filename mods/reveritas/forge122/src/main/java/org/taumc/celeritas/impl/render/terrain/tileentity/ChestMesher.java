package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockChest;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.model.ModelLargeChest;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes.Result;
import org.taumc.celeritas.mixin.features.render.tileentity.TileEntityChestRendererAccessor;

import java.util.Calendar;

@Desugar
record ChestMesher(boolean christmas, EntityMesh single, EntityMesh large, EntitySprite normal, EntitySprite normalLarge, EntitySprite trapped, EntitySprite trappedLarge) implements BlockEntityMesher {
    static ChestMesher create(TextureMap atlas) {
        if (!ModelQuads.isVanilla(TileEntityChestRenderer.class) || !ModelQuads.isVanilla(ModelChest.class) || !ModelQuads.isVanilla(ModelLargeChest.class)) {
            return null;
        }
        EntityMesh single = closed(new ModelChest()), large = closed(new ModelLargeChest());
        boolean christmas = isChristmas();
        EntitySprite normal = EntitySprite.add(atlas, christmas ? "chest/christmas" : "chest/normal");
        EntitySprite normalLarge = EntitySprite.add(atlas, christmas ? "chest/christmas_double" : "chest/normal_double");
        EntitySprite trapped = christmas ? normal : EntitySprite.add(atlas, "chest/trapped");
        EntitySprite trappedLarge = christmas ? normalLarge : EntitySprite.add(atlas, "chest/trapped_double");
        if (single == null || large == null || normal == null || normalLarge == null || trapped == null || trappedLarge == null) {
            return null;
        }
        return new ChestMesher(christmas, single, large, normal, normalLarge, trapped, trappedLarge);
    }

    static EntityMesh closed(ModelChest model) {
        return EntityMesh.of(model.chestLid, model.chestKnob, model.chestBelow);
    }

    private static boolean isChristmas() {
        Calendar now = Calendar.getInstance();
        int day = now.get(Calendar.DAY_OF_MONTH);
        return now.get(Calendar.MONTH) == Calendar.DECEMBER && day >= 24 && day <= 26;
    }

    @Override
    public Class<TileEntityChestRenderer> renderer() {
        return TileEntityChestRenderer.class;
    }

    @Override
    public Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output) {
        var block = state.getBlock();
        if (block != Blocks.CHEST && block != Blocks.TRAPPED_CHEST || Lids.isOpen(tileEntity) || ((TileEntityChestRendererAccessor) renderer).celeritas$isChristmas() != this.christmas) {
            return Result.NONE;
        }
        boolean isLarge = false;
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            if (world.getBlockState(pos.offset(side)).getBlock() != block) {
                continue;
            }
            if (side == EnumFacing.WEST || side == EnumFacing.NORTH) {
                return Result.WHOLE;
            }
            isLarge = true;
        }
        boolean isTrapped = block == Blocks.TRAPPED_CHEST;
        EntitySprite sprite = isLarge ? isTrapped ? this.trappedLarge : this.normalLarge : isTrapped ? this.trapped : this.normal;
        if (!sprite.isLoaded()) {
            return Result.NONE;
        }
        EnumFacing facing = state.getValue(BlockChest.FACING);
        output.write(isLarge ? this.large : this.single, pose(output, facing, isLarge), sprite);
        return Result.WHOLE;
    }

    static Matrix4f pose(MeshOutput output, EnumFacing facing, boolean isLarge) {
        Matrix4f pose = output.pose(0, 1, 1).scale(1, -1, -1).translate(0.5F, 0.5F, 0.5F);
        if (isLarge && facing == EnumFacing.NORTH) {
            pose.translate(1, 0, 0);
        } else if (isLarge && facing == EnumFacing.EAST) {
            pose.translate(0, 0, -1);
        }
        int angle = facing == EnumFacing.NORTH ? 180 : facing == EnumFacing.WEST ? 90 : facing == EnumFacing.EAST ? -90 : 0;
        return pose.rotateY((float) Math.toRadians(angle)).translate(-0.5F, -0.5F, -0.5F);
    }
}
