package creepereater.l4jaddons.mixin.startermap;

import com.llamalad7.mixinextras.sugar.Local;
import creepereater.l4jaddons.features.startermap.StarterMapFeature;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(priority = 900, targets = {"net.minecraft.server.network.config.PrepareSpawnTask$Ready"})
public class PrepareSpawnTaskMixin {
   @Inject(method = "spawn", at = @At(value = "INVOKE", target = "Ljava/util/Optional;ifPresent(Ljava/util/function/Consumer;)V", shift = At.Shift.AFTER, ordinal = 0))
   private void l4jaddons$openStarterMap(Connection connection, CommonListenerCookie cookie, CallbackInfoReturnable<ServerPlayer> cir, @Local Optional<CompoundTag> playerTag, @Local ServerPlayer player) {
      if (playerTag.isEmpty()) {
         StarterMapFeature.openStarterMap(player);
      }
   }
}
