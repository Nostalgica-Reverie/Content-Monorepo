package creepereater.l4jaddons.features.lavaspawnprotection;

import creepereater.l4jaddons.L4JAddons;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import wily.factoryapi.FactoryEvent;
import wily.factoryapi.base.network.CommonNetwork;

public final class LavaSpawnProtectionPackets {
   private LavaSpawnProtectionPackets() {
   }

   public static void init() {
      FactoryEvent.registerPayload(registry -> registry.register(false, WarningPayload.ID));
   }

   public static void warn(ServerPlayer player) {
      CommonNetwork.sendToPlayer(player, WarningPayload.INSTANCE);
   }

   public static final class WarningPayload extends CommonNetwork.EmptyPayload {
      public static final CommonNetwork.Identifier<WarningPayload> ID = CommonNetwork.Identifier.create(Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "lava_spawn_warning"), WarningPayload::new);
      public static final WarningPayload INSTANCE = new WarningPayload();

      private WarningPayload() {
         super(ID);
      }

      @Override
      public void apply(Context context) {
         if (!context.isClient()) {
            return;
         }
         context.executor().execute(LavaSpawnProtectionClientHooks::showWarning);
      }
   }
}
