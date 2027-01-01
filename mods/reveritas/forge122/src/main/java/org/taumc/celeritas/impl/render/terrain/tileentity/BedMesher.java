package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.github.bsideup.jabel.Desugar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.client.model.ModelBed;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityBedRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.joml.Matrix4f;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.tileentity.BlockEntityMeshes.Result;

@Desugar
record BedMesher(EntityMesh head, EntityMesh foot, EntitySprite[] sprites) implements BlockEntityMesher {
    static BedMesher create(TextureMap atlas) {
        if (!ModelQuads.isVanilla(TileEntityBedRenderer.class) || !ModelQuads.isVanilla(ModelBed.class)) {
            return null;
        }
        ModelBed model = new ModelBed();
        EntityMesh head = EntityMesh.of(model.headPiece, model.legs[1], model.legs[3]);
        EntityMesh foot = EntityMesh.of(model.footPiece, model.legs[0], model.legs[2]);
        EntitySprite[] sprites = EntitySprite.addColors(atlas, "bed/");
        return head != null && foot != null && sprites != null ? new BedMesher(head, foot, sprites) : null;
    }

    @Override
    public Class<TileEntityBedRenderer> renderer() {
        return TileEntityBedRenderer.class;
    }

    @Override
    public Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, MeshOutput output) {
        EntitySprite sprite = this.sprites[((TileEntityBed) tileEntity).getColor().getMetadata()];
        if (state.getBlock() != Blocks.BED || !sprite.isLoaded()) {
            return Result.NONE;
        }
        EnumFacing facing = state.getValue(BlockHorizontal.FACING);
        float x = facing == EnumFacing.SOUTH || facing == EnumFacing.EAST ? 1 : 0;
        float z = facing == EnumFacing.SOUTH || facing == EnumFacing.WEST ? 1 : 0;
        int angle = facing == EnumFacing.SOUTH ? 180 : facing == EnumFacing.WEST ? -90 : facing == EnumFacing.EAST ? 90 : 0;
        Matrix4f pose = output.pose(x, 0.5625F, z).rotateX((float) Math.PI / 2).rotateZ((float) Math.toRadians(angle));
        output.write(state.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD ? this.head : this.foot, pose, sprite);
        return Result.WHOLE;
    }
}
