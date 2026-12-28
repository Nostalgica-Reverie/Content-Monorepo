package creepereater.l4jaddons.client.features.rekindledmenus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.WorldTypeEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FormattedCharSequence;
//? if >=1.21.11 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else {
/*import net.minecraft.world.level.GameRules;
import wily.legacy.init.LegacyGameRules;
*///?}
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import wily.factoryapi.base.Bearer;
import wily.factoryapi.base.client.FactoryGuiGraphics;
import wily.factoryapi.base.client.UIAccessor;
import wily.legacy.client.CommonColor;
import wily.legacy.client.screen.LoadSaveScreen;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.TickBox;
import wily.legacy.util.LegacySprites;
import wily.legacy.util.client.LegacyRenderUtil;

public final class RekindledWorldMoreOptionsScreen extends Screen {
   private static final int PANEL_WIDTH = 224;
   private static final int EDIT_PANEL_HEIGHT = 96;
   private static final int CREATE_PANEL_HEIGHT = 166;
   private static final int TOOLTIP_HEIGHT = 69;
   private static final int PANEL_GAP = 6;

   private final Screen parent;
   private final LoadSaveScreen loadParent;
   private final WorldCreationUiState uiState;
   private final Panel panel;
   private final List<Option> options = new ArrayList<>();
   private boolean pvp = true;
   private boolean trustPlayers;
   private boolean fireSpreads = true;
   private boolean tntExplodes = true;
   private boolean hostPrivileges;
   private boolean generateStructures;
   private boolean superflatWorld;
   private boolean superflatChanged;
   private boolean bonusChest;
   private int tooltipX;
   private int tooltipY;
   private int tooltipWidth;
   private int tooltipHeight;

   public RekindledWorldMoreOptionsScreen(LoadSaveScreen parent) {
      super(Component.translatable("createWorld.tab.more.title"));
      this.parent = parent;
      this.loadParent = parent;
      this.uiState = null;
      this.panel = Panel.createPanel(this, p -> {});
      this.trustPlayers = parent.trustPlayers;
      this.hostPrivileges = parent.hostPrivileges;
      applyToParent();
   }

   public RekindledWorldMoreOptionsScreen(Screen parent, WorldCreationUiState uiState) {
      super(Component.translatable("createWorld.tab.more.title"));
      this.parent = parent;
      this.loadParent = null;
      this.uiState = uiState;
      this.panel = Panel.createPanel(this, p -> {});
      this.trustPlayers = createTrustPlayers();
      this.hostPrivileges = uiState.isAllowCommands();
      this.generateStructures = uiState.isGenerateStructures();
      this.superflatWorld = isPreset(WorldPresets.FLAT);
      this.bonusChest = uiState.isBonusChest();
      applyToParent();
   }

   @Override
   protected void init() {
      clearWidgets();
      panel.init();
      addRenderableOnly(panel);
      options.clear();
      addOption(Component.translatable("gamerule.minecraft.pvp"), pvp, value -> pvp = value, Component.translatable("gamerule.minecraft.pvp.description"));
      addOption(Component.translatable("legacy.menu.selectWorld.trust_players"), trustPlayers, value -> trustPlayers = value, Component.translatable("legacy.menu.selectWorld.trust_players.description"));
      addOption(Component.translatable("legacy.gamerule.fire_spreads"), fireSpreads, value -> fireSpreads = value, Component.translatable("gamerule.doFireTick.description"));
      addOption(Component.translatable("legacy.gamerule.tnt_explodes"), tntExplodes, value -> tntExplodes = value, Component.translatable("gamerule.minecraft.tnt_explodes.description"));
      addOption(Component.translatable("legacy.menu.hostPrivileges"), hostPrivileges, value -> hostPrivileges = value, Component.translatable("legacy.menu.hostPrivileges.info"));
      if (isCreateWorld()) {
         addOption(Component.translatable("selectWorld.mapFeatures"), generateStructures, value -> generateStructures = value, Component.translatable("selectWorld.mapFeatures.info"));
         addOption(Component.translatable("legacy.menu.selectWorld.superflat_world"), superflatWorld, this::setSuperflatWorld, Component.translatable("legacy.menu.selectWorld.mapType.flat.description"));
         addOption(Component.translatable("selectWorld.bonusItems"), bonusChest, value -> bonusChest = value, Component.translatable("legacy.menu.selectWorld.bonusItems.description"));
      }
      if (!options.isEmpty()) {
         setInitialFocus(options.get(0).box);
      }
      applyLayout();
   }

   private void addOption(Component label, boolean selected, Consumer<Boolean> setter, Component tooltip) {
      TickBox box = new TickBox(0, 0, PANEL_WIDTH - 24, selected, value -> label, value -> null, tickBox -> {
         setter.accept(tickBox.selected);
         applyToParent();
      });
      addRenderableWidget(box);
      options.add(new Option(box, tooltip));
   }

   private void applyToParent() {
      if (loadParent != null) {
         loadParent.trustPlayers = trustPlayers;
         loadParent.hostPrivileges = hostPrivileges;
         loadParent.applyGameRules = (rules, server) -> {
            //? if >=1.21.11 {
            rules.set(GameRules.PVP, pvp, server);
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, fireSpreads ? 128 : 0, server);
            rules.set(GameRules.TNT_EXPLODES, tntExplodes, server);
            //?} else {
            /*rules.getRule(LegacyGameRules.PLAYER_VS_PLAYER).set(pvp, server);
            rules.getRule(GameRules.RULE_DOFIRETICK).set(fireSpreads, server);
            rules.getRule(LegacyGameRules.getTntExplodes()).set(tntExplodes, server);
            *///?}
         };
         return;
      }
      if (uiState == null) {
         return;
      }
      GameRules rules = uiState.getGameRules();
      //? if >=1.21.11 {
      rules.set(GameRules.PVP, pvp, null);
      rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, fireSpreads ? 128 : 0, null);
      rules.set(GameRules.TNT_EXPLODES, tntExplodes, null);
      //?} else {
      /*rules.getRule(LegacyGameRules.PLAYER_VS_PLAYER).set(pvp, null);
      rules.getRule(GameRules.RULE_DOFIRETICK).set(fireSpreads, null);
      rules.getRule(LegacyGameRules.getTntExplodes()).set(tntExplodes, null);
      *///?}
      uiState.setGameRules(rules);
      uiState.setAllowCommands(hostPrivileges);
      uiState.setGenerateStructures(generateStructures);
      uiState.setBonusChest(bonusChest);
      if (superflatChanged) {
         setPreset(superflatWorld ? WorldPresets.FLAT : WorldPresets.NORMAL);
      }
      applyCreateTrustPlayers();
   }

   private void setSuperflatWorld(boolean value) {
      if (superflatWorld == value) {
         return;
      }

      superflatWorld = value;
      superflatChanged = true;
   }

   private boolean createTrustPlayers() {
      Bearer<Boolean> bearer = trustPlayersBearer();
      return bearer == null ? true : bearer.get();
   }

   private void applyCreateTrustPlayers() {
      Bearer<Boolean> bearer = trustPlayersBearer();
      if (bearer != null) {
         bearer.set(trustPlayers);
      }
   }

   private Bearer<Boolean> trustPlayersBearer() {
      try {
         java.lang.reflect.Field field = parent.getClass().getDeclaredField("trustPlayers");
         field.setAccessible(true);
         Object value = field.get(parent);
         if (value instanceof Bearer<?> bearer) {
            return bearer.secureCast(Boolean.class);
         }
      } catch (ReflectiveOperationException ignored) {
      }
      return null;
   }

   private boolean isPreset(ResourceKey<WorldPreset> preset) {
      return uiState != null && uiState.getWorldType().preset().is(preset);
   }

   private void setPreset(ResourceKey<WorldPreset> preset) {
      WorldTypeEntry entry = preset(preset);
      if (entry != null) {
         uiState.setWorldType(entry);
      }
   }

   private WorldTypeEntry preset(ResourceKey<WorldPreset> preset) {
      for (WorldTypeEntry entry : uiState.getNormalPresetList()) {
         if (entry.preset().is(preset)) {
            return entry;
         }
      }
      for (WorldTypeEntry entry : uiState.getAltPresetList()) {
         if (entry.preset().is(preset)) {
            return entry;
         }
      }
      return null;
   }

   private boolean isCreateWorld() {
      return uiState != null;
   }

   private int panelHeight() {
      return isCreateWorld() ? CREATE_PANEL_HEIGHT : EDIT_PANEL_HEIGHT;
   }

   private int optionY(int index) {
      if (!isCreateWorld() || index < 5) {
         return 6 + index * 17;
      }
      return 107 + (index - 5) * 17;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      applyLayout();
      LegacyRenderUtil.renderDefaultBackground(UIAccessor.of(this), graphics, false);
      //? if >=1.21.11 {
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      //?} else
      //creepereater.l4jaddons.compat.GuiCompat.renderWidgets(this, graphics, mouseX, mouseY, delta);
      renderWorldOptions(graphics);
      renderTooltip(graphics);
   }

   private void renderWorldOptions(GuiGraphicsExtractor graphics) {
      if (!isCreateWorld()) {
         return;
      }
      int labelX = panel.x + 12;
      int labelY = panel.y + 93;
      int boxX = panel.x + 9;
      int boxY = panel.y + 102;
      int boxWidth = Math.max(1, panel.width - 18);
      int boxHeight = 56;
      graphics.text(font, Component.translatable("createWorld.tab.world.title"), labelX, labelY, 0xFF404040, false);
      graphics.fill(boxX, boxY, boxX + boxWidth, boxY + 1, 0xFF606060);
      graphics.fill(boxX, boxY + boxHeight - 1, boxX + boxWidth, boxY + boxHeight, 0xFF606060);
      graphics.fill(boxX, boxY, boxX + 1, boxY + boxHeight, 0xFF606060);
      graphics.fill(boxX + boxWidth - 1, boxY, boxX + boxWidth, boxY + boxHeight, 0xFF606060);
   }

   private void renderTooltip(GuiGraphicsExtractor graphics) {
      FactoryGuiGraphics.of(graphics).blitSprite(LegacySprites.POINTER_PANEL, tooltipX, tooltipY, tooltipWidth, tooltipHeight);
      Component text = focusedTooltip();
      List<FormattedCharSequence> lines = font.split(text, tooltipWidth - 10);
      int count = Math.min(5, lines.size());
      for (int i = 0; i < count; i++) {
         graphics.text(font, lines.get(i), tooltipX + 5, tooltipY + 6 + i * 12, CommonColor.TIP_TEXT.get(), false);
      }
   }

   private Component focusedTooltip() {
      for (Option option : options) {
         if (option.box.isHoveredOrFocused()) {
            return option.tooltip;
         }
      }
      return options.isEmpty() ? Component.empty() : options.get(0).tooltip;
   }

   @Override
   public void onClose() {
      Minecraft.getInstance().setScreen(parent);
   }

   private void applyLayout() {
      int panelWidth = PANEL_WIDTH;
      int panelHeight = panelHeight();
      int x = (width - panelWidth) / 2;
      int y = (height - (panelHeight + PANEL_GAP + TOOLTIP_HEIGHT)) / 2 + 8;
      panel.appearance(LegacySprites.PANEL, panelWidth, panelHeight);
      panel.pos(x, y);
      for (int i = 0; i < options.size(); i++) {
         TickBox box = options.get(i).box;
         box.setRectangle(panel.width - 24, 10, panel.x + 12, panel.y + optionY(i));
         box.updateHeight();
      }
      tooltipX = panel.x;
      tooltipY = panel.y + panel.height + PANEL_GAP;
      tooltipWidth = Math.max(40, panel.width);
      tooltipHeight = TOOLTIP_HEIGHT;
   }

   private record Option(TickBox box, Component tooltip) {
   }
}
