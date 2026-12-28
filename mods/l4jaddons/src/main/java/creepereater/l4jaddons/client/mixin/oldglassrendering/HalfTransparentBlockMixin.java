package creepereater.l4jaddons.client.mixin.oldglassrendering;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.oldglassrendering.OldGlassRendering;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({HalfTransparentBlock.class})
abstract class HalfTransparentBlockMixin {
   @Inject(
      method = {"skipRendering"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void l4jaddons$showSharedGlassFaces(BlockState state, BlockState adjacentState, Direction direction, CallbackInfoReturnable<Boolean> cir) {
      if (L4JAddonsConfig.isEnabled(Tweak.OLD_GLASS_RENDERING) && OldGlassRendering.shouldRenderSharedFace(state, adjacentState)) {
         cir.setReturnValue(false);
      }
   }
}
