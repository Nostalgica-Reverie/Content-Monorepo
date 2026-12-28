package creepereater.l4jaddons.client;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.legacypotions.LegacyPotionCreativeInput;
import creepereater.l4jaddons.client.features.lavaspawnprotection.LavaSpawnProtectionClient;
import creepereater.l4jaddons.client.features.oakboat.OakBoatClient;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPredictor;
import wily.legacy.Legacy4JClient;

public final class L4JAddonsClient {
   private static boolean resetHookRegistered;

   private L4JAddonsClient() {
   }

   public static void init() {
      L4JAddonsConfig.init();
      registerResetHook();
      LegacyPotionCreativeInput.init();
      LavaSpawnProtectionClient.init();
      OakBoatClient.init();

      if (L4JAddonsConfig.controllerKeyboard().usesPredictions()) {
         KeyboardPredictor.warm();
      }
   }

   private static void registerResetHook() {
      if (resetHookRegistered) {
         return;
      }

      Legacy4JClient.whenResetOptions.add(L4JAddonsConfig::resetToDefaults);
      resetHookRegistered = true;
   }
}
