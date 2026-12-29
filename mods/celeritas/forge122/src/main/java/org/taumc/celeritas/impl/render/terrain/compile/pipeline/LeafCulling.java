package org.taumc.celeritas.impl.render.terrain.compile.pipeline;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.embeddedt.embeddium.impl.gui.SodiumGameOptions.LeafCullingMode;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.taumc.celeritas.CeleritasVintage;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Ported from Sodium Leaf Culling by ol1v3, used under the MIT license in licenses/sodium-leaf-culling.txt.
 */
final class LeafCulling {
    private final LeafCullingMode mode = CeleritasVintage.options().quality.leafCulling;
    private final Map<IBlockState, Boolean> bushy = new IdentityHashMap<>();
    private final BlockPos.MutableBlockPos other = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();

    boolean appliesTo(IBlockState state, IBlockAccess world, BlockPos pos) {
        return this.mode != LeafCullingMode.OFF
                && isLeaves(state, world, pos)
                && !state.isOpaqueCube()
                && !(this.mode.isSolid() && ShaderModBridge.areShadersEnabled());
    }

    boolean isSolid(IBlockAccess world, BlockPos pos) {
        return this.mode.isSolid() && this.isEnclosedLeaves(world, pos);
    }

    boolean hidesFace(IBlockAccess world, BlockPos pos, EnumFacing face) {
        this.other.setPos(pos).move(face);
        if (this.mode.isSolid()) {
            return this.isEnclosedLeaves(world, this.other);
        }
        return isLeaves(world.getBlockState(this.other), world, this.other)
                && isLeaves(world.getBlockState(this.other.move(face)), world, this.other);
    }

    private boolean isEnclosedLeaves(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (!isLeaves(state, world, pos)) {
            return false;
        }
        for (EnumFacing face : this.mode == LeafCullingMode.SOLID ? EnumFacing.VALUES : EnumFacing.HORIZONTALS) {
            this.side.setPos(pos).move(face);
            IBlockState neighbor = world.getBlockState(this.side);
            if (!neighbor.isOpaqueCube() && !isLeaves(neighbor, world, this.side)) {
                return false;
            }
        }
        return !this.isBushy(state);
    }

    private boolean isBushy(IBlockState state) {
        Boolean known = this.bushy.get(state);
        if (known == null) {
            known = !Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(state).getQuads(state, null, 42L).isEmpty();
            this.bushy.put(state, known);
        }
        return known;
    }

    private static boolean isLeaves(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.getBlock().isLeaves(state, world, pos);
    }
}
