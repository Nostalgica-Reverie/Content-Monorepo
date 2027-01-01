package org.taumc.celeritas.impl.render.terrain.tileentity;

import com.google.common.collect.ImmutableMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.embeddedt.embeddium.impl.render.chunk.compile.ChunkBuildBuffers;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;

import java.util.Map;

public final class BlockEntityMeshes {
    private static final boolean ENABLED = !"false".equals(System.getProperty("reveritas.blockEntityMeshes"));

    private static volatile Map<Class<?>, BlockEntityMesher> meshers = ImmutableMap.of();
    private static boolean drawingRest;

    public enum Result { NONE, PART, WHOLE }

    private BlockEntityMeshes() {
    }

    @SubscribeEvent
    public static void addSprites(TextureStitchEvent.Pre event) {
        TextureMap atlas = event.getMap();
        if (!ENABLED || !atlas.getBasePath().equals("textures")) {
            return;
        }
        ImmutableMap.Builder<Class<?>, BlockEntityMesher> found = ImmutableMap.builder();
        put(found, TileEntitySign.class, SignMesher.create(atlas));
        put(found, TileEntityChest.class, ChestMesher.create(atlas));
        put(found, TileEntityEnderChest.class, EnderChestMesher.create(atlas));
        put(found, TileEntityShulkerBox.class, ShulkerBoxMesher.create(atlas));
        put(found, TileEntityBed.class, BedMesher.create(atlas));
        meshers = found.build();
    }

    private static void put(ImmutableMap.Builder<Class<?>, BlockEntityMesher> found, Class<?> type, BlockEntityMesher mesher) {
        if (mesher != null) {
            found.put(type, mesher);
        }
    }

    public static Result add(TileEntity tileEntity, TileEntitySpecialRenderer<?> renderer, IBlockState state, BlockPos pos, IBlockAccess world, ChunkBuildBuffers buffers) {
        BlockEntityMesher mesher = meshers.get(tileEntity.getClass());
        if (mesher == null || renderer.getClass() != mesher.renderer() || ShaderModBridge.areShadersEnabled()) {
            return Result.NONE;
        }
        var material = buffers.getRenderPassConfiguration().getMaterialForRenderType(BlockRenderLayer.CUTOUT);
        return mesher.add(tileEntity, renderer, state, pos, world, new MeshOutput(buffers, material, world.getCombinedLight(pos, 0), pos));
    }

    public static boolean isFinished(TileEntity tileEntity) {
        return ((MeshedBlockEntity) tileEntity).celeritas$isMeshed() && (!(tileEntity instanceof TileEntitySign sign) || SignMesher.isEmpty(sign));
    }

    public static void rebuild(TileEntity tileEntity) {
        CeleritasWorldRenderer renderer = CeleritasWorldRenderer.instanceNullable();
        BlockPos pos = tileEntity.getPos();
        if (renderer != null && tileEntity.hasWorld() && tileEntity.getWorld().isRemote) {
            renderer.scheduleRebuildForChunk(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4, false);
        }
    }

    public static void setDrawingRest(boolean value) {
        drawingRest = value;
    }

    public static boolean isDrawingRest() {
        return drawingRest;
    }
}
