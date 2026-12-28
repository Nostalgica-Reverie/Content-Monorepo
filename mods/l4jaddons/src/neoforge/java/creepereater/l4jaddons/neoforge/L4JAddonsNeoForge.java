package creepereater.l4jaddons.neoforge;

import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.L4JAddonsClient;
import creepereater.l4jaddons.client.features.legacypotions.LegacyPotionCreativeInput;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import net.minecraft.core.registries.Registries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.registries.RegisterEvent;
import wily.factoryapi.FactoryAPIClient;

@Mod(L4JAddons.MOD_ID)
public final class L4JAddonsNeoForge {
   public L4JAddonsNeoForge(IEventBus modBus) {
      modBus.addListener(L4JAddonsNeoForge::registerSounds);
      L4JAddons.init();
      if (FMLEnvironment.dist == Dist.CLIENT) {
         Client.init();
      }
   }

   private static void registerSounds(RegisterEvent event) {
      event.register(Registries.SOUND_EVENT, registry -> L4JAddonsSounds.ALL.forEach(sound -> registry.register(sound.getLocation(), sound)));
   }

   private static final class Client {
      private static void init() {
         FactoryAPIClient.registerKeyMapping(registry -> registry.accept(LegacyPotionCreativeInput.CYCLE_POTION_LEVEL));
         L4JAddonsClient.init();
      }
   }
}
