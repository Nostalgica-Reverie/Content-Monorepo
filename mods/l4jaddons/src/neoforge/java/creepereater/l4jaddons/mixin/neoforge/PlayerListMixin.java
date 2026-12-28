package creepereater.l4jaddons.mixin.neoforge;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import creepereater.l4jaddons.features.startermap.StarterMapFeature;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
   @ModifyExpressionValue(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;load(Lnet/minecraft/server/level/ServerPlayer;)Ljava/util/Optional;"))
   private Optional<CompoundTag> l4jaddons$checkFirstJoin(Optional<CompoundTag> playerTag, @Share("firstJoin") LocalBooleanRef firstJoin) {
      firstJoin.set(playerTag.isEmpty());
      return playerTag;
   }

   @Inject(method = "placeNewPlayer", at = @At("TAIL"))
   private void l4jaddons$openStarterMap(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci, @Share("firstJoin") LocalBooleanRef firstJoin) {
      if (firstJoin.get()) {
         StarterMapFeature.openStarterMap(player);
      }
   }
}
