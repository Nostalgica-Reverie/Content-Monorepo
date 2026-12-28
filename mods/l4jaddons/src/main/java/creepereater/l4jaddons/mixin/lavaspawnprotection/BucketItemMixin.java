package creepereater.l4jaddons.mixin.lavaspawnprotection;

import creepereater.l4jaddons.features.lavaspawnprotection.LavaSpawnProtectionFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
abstract class BucketItemMixin {
   //? if >=1.21.11 {
   @Shadow
   public abstract Fluid getContent();
   //?} else {
   /*@Shadow
   @org.spongepowered.asm.mixin.Final
   public Fluid content;
   *///?}

   @Inject(
      //? if >=1.21.11 {
      method = {"emptyContents"},
      //?} else {
      /*method = {"emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z"},
      *///?}
      at = {@At("HEAD")},
      cancellable = true
   )
   private void l4jaddons$blockLavaNearSpawn(
      //? if >=1.21.11 {
      LivingEntity entity, Level level, BlockPos pos, BlockHitResult hit,
      //?} else {
      /*net.minecraft.world.entity.player.Player entity, Level level, BlockPos pos, BlockHitResult hit, net.minecraft.world.item.ItemStack container,
      *///?}
      CallbackInfoReturnable<Boolean> cir
   ) {
      if (/*? if >=1.21.11 {*/this.getContent()/*?} else {*//*this.content*//*?}*/ != Fluids.LAVA || !(entity instanceof ServerPlayer player) || !(level instanceof ServerLevel serverLevel)) {
         return;
      }

      if (LavaSpawnProtectionFeature.block(player, serverLevel, pos)) {
         cir.setReturnValue(false);
      }
   }
}
