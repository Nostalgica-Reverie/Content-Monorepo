package creepereater.l4jaddons.features.lavaspawnprotection;

public final class LavaSpawnProtectionClientHooks {
   private static Runnable warningHandler = () -> {
   };

   private LavaSpawnProtectionClientHooks() {
   }

   public static void setWarningHandler(Runnable handler) {
      warningHandler = handler == null ? () -> {
      } : handler;
   }

   public static void showWarning() {
      warningHandler.run();
   }
}
