package creepereater.l4jaddons.features.startermap;

import creepereater.l4jaddons.config.L4JAddonsCommonConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.CustomData;

public final class StarterMapFeature {
   private StarterMapFeature() {
   }

   public static boolean isEnabled() {
      // Not isEnabled: in singleplayer, the first join comes before the handshake it waits for
      return L4JAddonsCommonConfig.STARTER_MAP_OPEN.get();
   }

   public static void openStarterMap(ServerPlayer player) {
      if (!isEnabled()) {
         return;
      }

      for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
         ItemStack stack = player.getInventory().getItem(slot);
         if (isStarterMap(stack)) {
            player.getInventory().setItem(slot, createMap(player, scale(stack)));
            return;
         }
      }
   }

   private static ItemStack createMap(ServerPlayer player, byte scale) {
      ServerLevel level = (ServerLevel) player.level();
      return MapItem.create(level, player.getBlockX(), player.getBlockZ(), scale, true, false);
   }

   private static boolean isStarterMap(ItemStack stack) {
      return stack.is(Items.MAP) && customData(stack).contains("map_scale");
   }

   private static byte scale(ItemStack stack) {
      return customData(stack).getByte("map_scale").orElse((byte) 0);
   }

   private static CompoundTag customData(ItemStack stack) {
      return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
   }
}
