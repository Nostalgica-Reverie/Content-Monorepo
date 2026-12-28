package creepereater.l4jaddons.fabric;

import creepereater.l4jaddons.client.L4JAddonsClient;
import creepereater.l4jaddons.client.features.legacypotions.LegacyPotionCreativeInput;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

public final class L4JAddonsFabricClient implements ClientModInitializer {
   @Override
   public void onInitializeClient() {
      KeyMappingHelper.registerKeyMapping(LegacyPotionCreativeInput.CYCLE_POTION_LEVEL);
      L4JAddonsClient.init();
   }
}
