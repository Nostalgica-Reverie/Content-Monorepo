package creepereater.l4jaddons.client.mixin.addonoptions;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.config.LegacyUiProfile;
import creepereater.l4jaddons.client.features.addonoptions.LegacyUiProfileWarning;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.factoryapi.base.client.FactoryConfigWidgets;
import wily.factoryapi.base.config.FactoryConfig;
import wily.factoryapi.base.config.FactoryConfigDisplay;
import wily.legacy.client.screen.LegacyConfigWidgets;
import wily.legacy.client.screen.LegacySliderButton;
import wily.legacy.client.screen.OptionsScreen;
import wily.legacy.client.screen.RenderableVList;

import static creepereater.l4jaddons.client.config.L4JAddonsConfig.ACHIEVEMENT_TOAST;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.CONTROLLER_DIAGRAM;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.CONTROLLER_KEYBOARD;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.LEGACY_CONTROLS;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.LEGACY_POTION_CREATIVE_STORAGE;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.OLD_GLASS_RENDERING;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.TU1_SKY;
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.TWO_D_HEADS;
//? if >=1.21.11
import static creepereater.l4jaddons.client.config.L4JAddonsConfig.VITA_SCALE;
import static creepereater.l4jaddons.config.L4JAddonsCommonConfig.LAVA_SPAWN_PROTECTION;
import static creepereater.l4jaddons.config.L4JAddonsCommonConfig.OAK_BOAT;
import static creepereater.l4jaddons.config.L4JAddonsCommonConfig.STARTER_MAP_OPEN;

@Mixin(OptionsScreen.Section.class)
abstract class OptionsScreenSectionMixin {
   @Shadow
   @Final
   public static OptionsScreen.Section GAME_OPTIONS;

   @Shadow
   @Final
   public static OptionsScreen.Section ADVANCED_GAME_OPTIONS;

   @Shadow
   @Final
   public static OptionsScreen.Section ADVANCED_GRAPHICS;

   @Shadow
   @Final
   public static OptionsScreen.Section USER_INTERFACE;

   @Shadow
   @Final
   public static OptionsScreen.Section ADVANCED_USER_INTERFACE;

   @Inject(
      method = {"<clinit>"},
      at = {@At("TAIL")}
   )
   private static void l4jaddons$addAddonOptions(CallbackInfo ci) {
      moveElement(GAME_OPTIONS, 2, 0);
      moveElement(USER_INTERFACE, 1, 0);
      moveElement(ADVANCED_USER_INTERFACE, 1, 0);
      addAtTop(ADVANCED_GAME_OPTIONS, OptionsScreenSectionMixin::addGameplayOptions);
      addAtTop(ADVANCED_GRAPHICS, screen -> screen.getRenderableVList().addOptionsCategory(
         Component.translatable("l4jaddons.options.category.graphics"),
         TU1_SKY,
         OLD_GLASS_RENDERING,
         //? if >=1.21.11
         VITA_SCALE,
         TWO_D_HEADS
      ));
      addAtTop(ADVANCED_USER_INTERFACE, OptionsScreenSectionMixin::addUserInterfaceOptions);
   }

   private static void addGameplayOptions(OptionsScreen screen) {
      RenderableVList list = screen.getRenderableVList();
      list.addCategory(Component.translatable("l4jaddons.options.category.gameplay"));
      addSyncedOption(list, LAVA_SPAWN_PROTECTION);
      addSyncedOption(list, OAK_BOAT);
      addSyncedOption(list, STARTER_MAP_OPEN);
   }

   private static void addUserInterfaceOptions(OptionsScreen screen) {
      RenderableVList list = screen.getRenderableVList();
      list.addCategory(Component.translatable("l4jaddons.options.category.user_interface"));
      list.addOptions(ACHIEVEMENT_TOAST);
      list.addRenderable(createLegacyUiProfileWidget(screen));
      list.addOptions(
         CONTROLLER_KEYBOARD,
         CONTROLLER_DIAGRAM,
         LEGACY_CONTROLS,
         LEGACY_POTION_CREATIVE_STORAGE
      );
   }

   private static LegacySliderButton<LegacyUiProfile> createLegacyUiProfileWidget(OptionsScreen screen) {
      FactoryConfigDisplay<LegacyUiProfile> display = L4JAddonsConfig.LEGACY_UI_PROFILE.getDisplay();
      return new LegacySliderButton<>(
         0,
         0,
         0,
         16,
         button -> display.getMessage(button.getObjectValue()),
         button -> tooltip(display, button),
         LegacyUiProfileWarning.value(),
         () -> List.of(LegacyUiProfile.values()),
         OptionsScreenSectionMixin::setLegacyUiProfile,
         LegacyUiProfileWarning::value
      ) {
         @Override
         public void setFocused(boolean focused) {
            boolean leaving = isFocused() && !focused;
            super.setFocused(focused);
            if (leaving) {
               LegacyUiProfileWarning.tryShow(screen);
            }
         }
      };
   }

   private static Tooltip tooltip(FactoryConfigDisplay<LegacyUiProfile> display, LegacySliderButton<LegacyUiProfile> button) {
      return FactoryConfigWidgets.getCachedTooltip(display.tooltip().apply(button.getObjectValue()));
   }

   private static void setLegacyUiProfile(LegacySliderButton<LegacyUiProfile> button) {
      LegacyUiProfileWarning.select(button.getObjectValue());
      button.updateMessage();
   }

   private static <T> void addSyncedOption(RenderableVList list, FactoryConfig<T> config) {
      list.addRenderable(LegacyConfigWidgets.createWidget(config, 0, 0, 0, value -> config.sync()));
   }

   private static void addAtTop(OptionsScreen.Section section, Consumer<OptionsScreen> element) {
      section.elements().add(0, element);
   }

   private static void moveElement(OptionsScreen.Section section, int from, int to) {
      List<Consumer<OptionsScreen>> elements = section.elements();
      if (from >= elements.size()) {
         return;
      }

      elements.add(to, elements.remove(from));
   }
}
