package creepereater.l4jaddons.client.features.oldglassrendering;

import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class OldGlassRendering {
   private OldGlassRendering() {
   }

   public static boolean shouldRenderSharedFace(BlockState state, BlockState adjacentState) {
      return isGlass(state) && isGlass(adjacentState);
   }

   private static boolean isGlass(BlockState state) {
      return state.getBlock() instanceof TransparentBlock;
   }
}
