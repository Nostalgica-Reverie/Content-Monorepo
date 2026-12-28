package creepereater.l4jaddons.config;

import creepereater.l4jaddons.L4JAddons;
import java.nio.file.Path;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import wily.factoryapi.FactoryAPI;
import wily.factoryapi.base.config.FactoryConfig;
import wily.factoryapi.base.config.FactoryConfigDisplay;

public final class L4JAddonsCommonConfig {
   private static final Path PATH = FactoryAPI.getConfigDirectory().resolve("l4jaddons-common.json");
   private static final FactoryConfig.StorageHandler STORAGE = FactoryConfig.registerCommonStorage(
      Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "common"),
      new FactoryConfig.StorageHandler(true).withFile(PATH.toFile())
   );
   public static final FactoryConfig<Boolean> LAVA_SPAWN_PROTECTION = option(Tweak.LAVA_SPAWN_PROTECTION, "lava_spawn_protection");
   public static final FactoryConfig<Boolean> OAK_BOAT = option(Tweak.OAK_BOAT, "oak_boat");
   public static final FactoryConfig<Boolean> STARTER_MAP_OPEN = option(Tweak.STARTER_MAP_OPEN, "starter_map_open");
   private static boolean loaded;

   private L4JAddonsCommonConfig() {
   }

   public static synchronized void init() {
      if (loaded) {
         return;
      }

      STORAGE.load();
      loaded = true;
   }

   public static synchronized boolean isEnabled(Tweak tweak) {
      init();
      return FactoryConfig.hasCommonConfigEnabled(option(tweak));
   }

   public static synchronized void setEnabled(Tweak tweak, boolean enabled) {
      init();
      STORAGE.setAndSync(option(tweak), enabled);
      STORAGE.save();
   }

   private static FactoryConfig<Boolean> option(Tweak tweak, String label) {
      return STORAGE.register(FactoryConfig.createBoolean(
         tweak.key(),
         FactoryConfigDisplay.createToggle(Component.translatable("l4jaddons.options." + label)),
         false,
         value -> {
         },
         STORAGE
      ));
   }

   private static FactoryConfig<Boolean> option(Tweak tweak) {
      return switch (tweak) {
         case LAVA_SPAWN_PROTECTION -> LAVA_SPAWN_PROTECTION;
         case OAK_BOAT -> OAK_BOAT;
         case STARTER_MAP_OPEN -> STARTER_MAP_OPEN;
         default -> throw new IllegalArgumentException("Not a common option: " + tweak.key());
      };
   }
}
