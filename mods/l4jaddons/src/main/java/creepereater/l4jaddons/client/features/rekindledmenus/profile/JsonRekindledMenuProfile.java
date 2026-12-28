package creepereater.l4jaddons.client.features.rekindledmenus.profile;

import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.config.RekindledMenuVersion;
import creepereater.l4jaddons.client.features.legacycontrols.ControlsScreens;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledMenus;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledSettingsMenuScreen;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledSettingsScreen;
import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.network.chat.Component;
import wily.legacy.client.ContentManager;
import net.minecraft.sounds.SoundSource;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.screen.Legacy4JContentListScreen;
import wily.legacy.skins.client.screen.TU3ChangeSkinScreen;

public final class JsonRekindledMenuProfile implements RekindledMenuProfile {
   private final RekindledMenuVersion version;
   private final RekindledMenuProfileDefinition definition;
   private final List<Entry> entries;

   public JsonRekindledMenuProfile(RekindledMenuVersion version) {
      this.version = version;
      this.definition = RekindledMenuProfileDefinitionLoader.load(version.getSerializedName());
      this.entries = buildEntries();
   }

   @Override
   public RekindledMenuVersion version() {
      return version;
   }

   @Override
   public RekindledLayout layout() {
      return definition.layout();
   }

   @Override
   public Component settingsTitle() {
      return definition.settingsTitle();
   }

   @Override
   public List<HelpTopic> helpTopics() {
      return definition.helpTopics();
   }

   @Override
   public List<Entry> helpAndOptionsEntries() {
      return entries;
   }

   @Override
   public RekindledMenuProfileDefinition.ScreenProfile settingsMenu() {
      return definition.settingsMenu();
   }

   @Override
   public Map<String, RekindledMenuProfileDefinition.ScreenProfile> settingsScreens() {
      return definition.settingsScreens();
   }

   @Override
   public RekindledMenuProfileDefinition.ScreenProfile settingsScreen(String key) {
      return definition.settingsScreens().getOrDefault(key, definition.settings());
   }

   @Override
   public RekindledMenuProfileDefinition.ScreenProfile createWorldScreen() {
      return definition.createWorld();
   }

   @Override
   public List<RekindledMenuProfileDefinition.ScreenWidget> settingsWidgets() {
      return definition.settings().widgets();
   }

   @Override
   public List<RekindledMenuProfileDefinition.ScreenWidget> createWorldWidgets() {
      return createWorldScreen().widgets();
   }

   @Override
   public void buildSettings(RekindledSettingsScreen screen, RekindledMenuProfileDefinition.ScreenProfile profile) {
      for (RekindledMenuProfileDefinition.ScreenWidget widget : profile.widgets()) {
         applySetting(screen, widget);
      }
   }

   private List<Entry> buildEntries() {
      ArrayList<Entry> values = new ArrayList<>();
      for (RekindledMenuProfileDefinition.MenuEntry entry : definition.helpAndOptionsEntries()) {
         values.add(new Entry(entry.title(), parent -> createEntryScreen(entry.action(), parent)));
      }
      return List.copyOf(values);
   }

   private Screen createEntryScreen(String action, Screen parent) {
      return switch (action) {
         case "how_to_play" -> RekindledMenus.createHowToPlayScreen(parent);
         case "controls" -> ControlsScreens.createLayoutScreen(parent);
         case "settings" -> settingsMenu().widgets().isEmpty() ? new RekindledSettingsScreen(parent, this) : new RekindledSettingsMenuScreen(parent, this);
         case "credits" -> new WinScreen(false, () -> Minecraft.getInstance().setScreen(parent));
         case "reset_defaults" -> RekindledMenus.createResetScreen(parent);
         case "change_skin" -> new TU3ChangeSkinScreen(parent);
         case "reinstall_content" -> createContentScreen(parent);
         default -> parent;
      };
   }

   private Screen createContentScreen(Screen parent) {
      if (ContentManager.CATEGORIES.isEmpty()) {
         return parent;
      }
      return new Legacy4JContentListScreen(parent, ContentManager.CATEGORIES.get(0), List.of());
   }

   private void applySetting(RekindledSettingsScreen screen, RekindledMenuProfileDefinition.ScreenWidget widget) {
      Minecraft minecraft = Minecraft.getInstance();
      String action = widget.action();
      if (action == null || action.isBlank()) {
         L4JAddons.LOGGER.warn("Missing settings profile action for widget {}", widget.id());
         return;
      }
      validateSettingType(widget);
      switch (action) {
         case "sound_music" -> screen.addOption(widget, LegacyOptions.ofSound(minecraft.options.getSoundSourceOptionInstance(SoundSource.MUSIC), "soundCategory.music"));
         case "sound_master" -> screen.addOption(widget, LegacyOptions.ofSound(minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER), "legacy.menu.sound"));
         case "legacy_gamma" -> screen.addOption(widget, LegacyOptions.legacyGamma);
         case "look_sensitivity" -> screen.addOption(widget, LegacyOptions.combinedLookSensitivity());
         case "split_screen_disabled" -> screen.addDisabledSplitScreen(widget);
         case "bob_view" -> screen.addBooleanOption(widget, LegacyOptions.of(minecraft.options.bobView()), Component.translatable("options.viewBobbing"));
         case "visible_maps" -> screen.addVisibleOnMaps(widget);
         case "in_game_gamertags" -> screen.addBooleanOption(widget, LegacyOptions.inGameOnlineIds, Component.translatable("legacy.options.inGameOnlineIds"));
         case "splitscreen_gamertags" -> screen.addBooleanOption(widget, LegacyOptions.inGameOnlineIds, Component.translatable("l4jaddons.split_gamertags"));
         case "hints" -> screen.addBooleanOption(widget, LegacyOptions.hints, Component.translatable("legacy.options.hints"));
         case "tooltips" -> screen.addBooleanOption(widget, LegacyOptions.inGameTooltips, Component.translatable("legacy.options.gameTooltips"));
         case "tooltip_boxes" -> screen.addBooleanOption(widget, LegacyOptions.tooltipBoxes, Component.translatable("legacy.options.tooltipBoxes"));
         case "autosave_interval" -> screen.addOption(widget, LegacyOptions.autoSaveInterval);
         case "game_sensitivity" -> screen.addOption(widget, LegacyOptions.controllerSensitivity, Component.translatable("options.sensitivity"));
         case "interface_sensitivity" -> screen.addOption(widget, LegacyOptions.interfaceSensitivity, Component.translatable("legacy.options.interfaceSensitivity"));
         case "interface_opacity" -> screen.addOption(widget, LegacyOptions.hudOpacity);
         case "render_clouds" -> screen.addBooleanOption(widget, LegacyOptions.lceClouds, Component.translatable("legacy.options.renderClouds"));
         case "bedrock_fog" -> screen.addStaticTickBox(widget, false);
         case "display_hud" -> screen.addBooleanOption(widget, LegacyOptions.displayHUD, Component.translatable("legacy.options.displayHUD"));
         case "display_hand" -> screen.addBooleanOption(widget, LegacyOptions.displayHand, Component.translatable("legacy.options.displayHand"));
         case "custom_skin_animation" -> screen.addBooleanOption(widget, LegacyOptions.customSkinAnimation, Component.translatable("legacy.options.customSkinAnimation"));
         case "difficulty" -> screen.addDifficulty(widget);
         case "animated_character" -> screen.addBooleanOption(widget, LegacyOptions.animatedCharacter, Component.translatable("legacy.options.animatedCharacter"));
         case "death_messages" -> screen.addBooleanOption(widget, LegacyOptions.deathMessages, Component.translatable("legacy.options.deathMessages"));
         case "hud_size" -> screen.addOption(widget, LegacyOptions.hudSize);
         case "lock_control_type_change" -> screen.addBooleanOption(widget, LegacyOptions.lockControlTypeChange, Component.translatable("legacy.options.lockControlTypeChange"));
         case "control_type" -> screen.addOption(widget, LegacyOptions.selectedControlType);
         //? if >=1.21.11
         case "options_preset" -> screen.addOption(widget, LegacyOptions.optionsPreset);
         default -> L4JAddons.LOGGER.warn("Unknown settings profile action {} for widget {}", action, widget.id());
      }
   }

   private static void validateSettingType(RekindledMenuProfileDefinition.ScreenWidget widget) {
      String expected = expectedSettingType(widget.action());
      if (!expected.isEmpty() && !expected.equals(widget.type())) {
         L4JAddons.LOGGER.warn("Settings profile widget {} uses type {} for {} but expected {}", widget.id(), widget.type(), widget.action(), expected);
      }
   }

   private static String expectedSettingType(String action) {
      return switch (action) {
         case "split_screen_disabled", "bob_view", "visible_maps", "in_game_gamertags", "splitscreen_gamertags", "hints", "tooltips", "tooltip_boxes", "render_clouds", "bedrock_fog", "display_hud", "display_hand", "custom_skin_animation" -> "tick_box";
         case "sound_music", "sound_master", "legacy_gamma", "look_sensitivity", "difficulty", "autosave_interval", "game_sensitivity", "interface_sensitivity", "interface_opacity" -> "option";
         default -> "";
      };
   }
}
