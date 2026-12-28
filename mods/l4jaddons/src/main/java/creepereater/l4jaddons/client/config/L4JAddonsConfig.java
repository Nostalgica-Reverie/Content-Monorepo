package creepereater.l4jaddons.client.config;

import com.mojang.serialization.Codec;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPredictor;
import creepereater.l4jaddons.config.L4JAddonsCommonConfig;
import creepereater.l4jaddons.config.Tweak;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import wily.factoryapi.FactoryAPI;
import wily.factoryapi.base.config.FactoryConfig;
import wily.factoryapi.base.config.FactoryConfigControl;
import wily.factoryapi.base.config.FactoryConfigDisplay;
import wily.legacy.client.LegacyOptions;

public final class L4JAddonsConfig {
   private static final AchievementToastMode[] ACHIEVEMENT_TOAST_MODES = AchievementToastMode.values();
   private static final ControllerKeyboardMode[] CONTROLLER_KEYBOARD_MODES = ControllerKeyboardMode.values();
   private static final ControllerDiagramMode[] CONTROLLER_DIAGRAM_MODES = ControllerDiagramMode.values();
   private static final LegacyUiProfile[] LEGACY_UI_PROFILES = LegacyUiProfile.values();
   private static final Path PATH = FactoryAPI.getConfigDirectory().resolve("l4jaddons-client.json");
   private static final FactoryConfig.StorageHandler STORAGE = new FactoryConfig.StorageHandler(false).withFile(PATH.toFile());
   public static final FactoryConfig<AchievementToastMode> ACHIEVEMENT_TOAST = cycle("achievementToast", "achievement_toast", AchievementToastMode.XBOX_360, AchievementToastMode.CODEC, ACHIEVEMENT_TOAST_MODES, AchievementToastMode::label);
   public static final FactoryConfig<ControllerKeyboardMode> CONTROLLER_KEYBOARD = cycle("controllerKeyboard", "controller_keyboard", ControllerKeyboardMode.XBOX_360, ControllerKeyboardMode.CODEC, CONTROLLER_KEYBOARD_MODES, ControllerKeyboardMode::label);
   public static final FactoryConfig<ControllerDiagramMode> CONTROLLER_DIAGRAM = cycle("controllerDiagram", "controller_diagram", ControllerDiagramMode.XBOX_360, ControllerDiagramMode.CODEC, CONTROLLER_DIAGRAM_MODES, ControllerDiagramMode::label);
   public static final FactoryConfig<LegacyUiProfile> LEGACY_UI_PROFILE = cycle(
      "legacyUiProfile",
      "legacy_ui_profile",
      LegacyUiProfile.L4J,
      LegacyUiProfile.CODEC,
      LEGACY_UI_PROFILES,
      LegacyUiProfile::label,
      L4JAddonsConfig::legacyUiProfileTooltip
   );
   public static final FactoryConfig<Boolean> LEGACY_CONTROLS = tweak(Tweak.LEGACY_CONTROLS, "legacy_controls");
   public static final FactoryConfig<Boolean> OLD_GLASS_RENDERING = tweak(Tweak.OLD_GLASS_RENDERING, "old_glass_rendering");
   public static final FactoryConfig<Boolean> TWO_D_HEADS = tweak(Tweak.TWO_D_HEADS, "two_d_heads", value -> reloadResources());
   public static final FactoryConfig<Boolean> TU1_SKY = tweak(Tweak.TU1_SKY, "tu1_sky");
   public static final FactoryConfig<Boolean> LEGACY_POTION_CREATIVE_STORAGE = STORAGE.register(FactoryConfig.createBoolean(
      "legacyPotionCreativeStorage",
      FactoryConfigDisplay.createToggle(Component.translatable("l4jaddons.options.legacy_potion_creative_storage")),
      false,
      value -> {
      },
      STORAGE
   ));
   public static final FactoryConfig<Boolean> VITA_SCALE = tweak(Tweak.VITA_SCALE, "vita_scale");
   private static boolean loaded;
   private static boolean loading;
   private static boolean registeredLegacyOptionPresetOptions;

   private L4JAddonsConfig() {
   }

   public static synchronized void init() {
      if (loaded) {
         return;
      }

      L4JAddonsCommonConfig.init();
      loading = true;
      try {
         STORAGE.load();
      } finally {
         loading = false;
      }
      registerLegacyOptionPresetOptions();
      loaded = true;
   }

   public static synchronized boolean isEnabled(Tweak tweak) {
      return switch (tweak) {
         case LAVA_SPAWN_PROTECTION, OAK_BOAT, STARTER_MAP_OPEN -> L4JAddonsCommonConfig.isEnabled(tweak);
         case PS3_TROPHY_TOASTS -> achievementToastMode() == AchievementToastMode.PS3;
         case XBOX_360_ACHIEVEMENT_TOASTS -> achievementToastMode() == AchievementToastMode.XBOX_360;
         default -> clientTweak(tweak).get();
      };
   }

   public static synchronized void setEnabled(Tweak tweak, boolean enabled) {
      switch (tweak) {
         case LAVA_SPAWN_PROTECTION, OAK_BOAT, STARTER_MAP_OPEN -> L4JAddonsCommonConfig.setEnabled(tweak, enabled);
         case PS3_TROPHY_TOASTS -> setAchievementToastMode(enabled ? AchievementToastMode.PS3 : resetToastMode(AchievementToastMode.PS3));
         case XBOX_360_ACHIEVEMENT_TOASTS -> setAchievementToastMode(enabled ? AchievementToastMode.XBOX_360 : resetToastMode(AchievementToastMode.XBOX_360));
         default -> {
            init();
            clientTweak(tweak).set(enabled);
            STORAGE.save();
         }
      }
   }

   public static synchronized ControllerKeyboardMode controllerKeyboard() {
      init();
      return CONTROLLER_KEYBOARD.get();
   }

   public static synchronized ControllerDiagramMode controllerDiagram() {
      init();
      return CONTROLLER_DIAGRAM.get();
   }

   public static synchronized LegacyUiProfile legacyUiProfile() {
      init();
      return LEGACY_UI_PROFILE.get();
   }

   public static synchronized AchievementToastMode achievementToastMode() {
      init();
      return ACHIEVEMENT_TOAST.get();
   }

   public static synchronized boolean legacyPotionCreativeStorage() {
      init();
      return LEGACY_POTION_CREATIVE_STORAGE.get();
   }

   public static synchronized void setLegacyUiProfile(LegacyUiProfile profile) {
      init();
      LEGACY_UI_PROFILE.set(profile == null ? LegacyUiProfile.L4J : profile);
      STORAGE.save();
   }

   public static synchronized void setAchievementToastMode(AchievementToastMode mode) {
      init();
      ACHIEVEMENT_TOAST.set(mode == null ? AchievementToastMode.XBOX_360 : mode);
      STORAGE.save();
   }

   public static synchronized void resetToDefaults() {
      init();
      STORAGE.reset();
      STORAGE.save();
   }

   public static synchronized void saveLegacyOptionPresetOptions(Map<String, Object> legacyOptions) {
      init();
      if (!containsLegacyOptionPresetOption(legacyOptions)) {
         return;
      }

      STORAGE.save();
      if (CONTROLLER_KEYBOARD.get().usesPredictions()) {
         KeyboardPredictor.warm();
      }
   }

   private static void registerLegacyOptionPresetOptions() {
      if (registeredLegacyOptionPresetOptions) {
         return;
      }

      for (FactoryConfig<?> config : legacyOptionPresetOptions()) {
         LegacyOptions.CLIENT_STORAGE.configMap.put(config.getKey(), config);
      }
      registeredLegacyOptionPresetOptions = true;
   }

   private static boolean containsLegacyOptionPresetOption(Map<String, Object> legacyOptions) {
      for (FactoryConfig<?> config : legacyOptionPresetOptions()) {
         if (legacyOptions.containsKey(config.getKey())) {
            return true;
         }
      }
      return false;
   }

   private static List<FactoryConfig<?>> legacyOptionPresetOptions() {
      return List.of(
         ACHIEVEMENT_TOAST,
         CONTROLLER_KEYBOARD,
         CONTROLLER_DIAGRAM,
         LEGACY_UI_PROFILE,
         LEGACY_CONTROLS,
         OLD_GLASS_RENDERING,
         TWO_D_HEADS,
         TU1_SKY,
         LEGACY_POTION_CREATIVE_STORAGE
      );
   }

   private static <T extends Enum<T>> FactoryConfig<T> cycle(String key, String label, T fallback, Codec<T> codec, T[] values, Function<T, Component> valueLabel) {
      return cycle(key, label, fallback, codec, values, valueLabel, value -> Component.empty());
   }

   private static <T extends Enum<T>> FactoryConfig<T> cycle(
      String key,
      String label,
      T fallback,
      Codec<T> codec,
      T[] values,
      Function<T, Component> valueLabel,
      Function<T, Component> tooltip
   ) {
      return STORAGE.register(FactoryConfig.create(
         key,
         FactoryConfigDisplay.<T>builder().valueToComponent(valueLabel).tooltip(tooltip).build(Component.translatable("l4jaddons.options." + label)),
         new FactoryConfigControl.FromInt<>(codec, index -> values[index], Enum::ordinal, () -> values.length),
         fallback,
         value -> {
         },
         STORAGE
      ));
   }

   private static Component legacyUiProfileTooltip(LegacyUiProfile profile) {
      return profile == null || profile.rekindledVersion() == null ? Component.empty() : Component.translatable("l4jaddons.options.legacy_ui_profile.warning");
   }

   private static FactoryConfig<Boolean> tweak(Tweak tweak, String label) {
      return tweak(tweak, label, value -> {
      });
   }

   private static FactoryConfig<Boolean> tweak(Tweak tweak, String label, Consumer<Boolean> changed) {
      return STORAGE.register(FactoryConfig.createBoolean(
         tweak.key(),
         FactoryConfigDisplay.createToggle(Component.translatable("l4jaddons.options." + label)),
         false,
         changed,
         STORAGE
      ));
   }

   private static FactoryConfig<Boolean> clientTweak(Tweak tweak) {
      init();
      return switch (tweak) {
         case LEGACY_CONTROLS -> LEGACY_CONTROLS;
         case OLD_GLASS_RENDERING -> OLD_GLASS_RENDERING;
         case TWO_D_HEADS -> TWO_D_HEADS;
         case TU1_SKY -> TU1_SKY;
         case VITA_SCALE -> VITA_SCALE;
         default -> throw new IllegalArgumentException("Not a client option: " + tweak.key());
      };
   }

   private static AchievementToastMode resetToastMode(AchievementToastMode mode) {
      return achievementToastMode() == mode ? AchievementToastMode.L4J : achievementToastMode();
   }

   private static void reloadResources() {
      if (loading) {
         return;
      }

      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft != null) {
         minecraft.reloadResourcePacks();
      }
   }

}
