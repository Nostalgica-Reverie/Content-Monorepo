package creepereater.l4jaddons.client.features.lavaspawnprotection;

import creepereater.l4jaddons.features.lavaspawnprotection.LavaSpawnProtectionClientHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import wily.legacy.client.screen.ConfirmationScreen;

public final class LavaSpawnProtectionClient {
   private static final Component TITLE = Component.translatable("l4jaddons.lava_spawn_protection.title");
   private static final Component MESSAGE = Component.translatable("l4jaddons.lava_spawn_protection.description");

   private LavaSpawnProtectionClient() {
   }

   public static void init() {
      LavaSpawnProtectionClientHooks.setWarningHandler(LavaSpawnProtectionClient::showWarning);
   }

   private static void showWarning() {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.setScreen(ConfirmationScreen.createInfoScreen(minecraft.screen, TITLE, MESSAGE));
   }
}
