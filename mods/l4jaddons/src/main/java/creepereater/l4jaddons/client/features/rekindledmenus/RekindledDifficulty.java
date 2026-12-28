package creepereater.l4jaddons.client.features.rekindledmenus;

import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;

public final class RekindledDifficulty {
   private static final String INFO_KEY_PREFIX = "l4jaddons.rekindled.difficulty.";

   private RekindledDifficulty() {
   }

   public static Component name(Difficulty difficulty) {
      return difficulty.getDisplayName();
   }

   public static Component info(Difficulty difficulty) {
      return Component.translatable(INFO_KEY_PREFIX + difficulty.getSerializedName() + ".info");
   }
}
