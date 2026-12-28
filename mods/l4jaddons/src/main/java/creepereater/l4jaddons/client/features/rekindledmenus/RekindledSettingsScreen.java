package creepereater.l4jaddons.client.features.rekindledmenus;

import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfile;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfileDefinition;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfiles;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
//? if >=1.21.11
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.Difficulty;
import org.lwjgl.glfw.GLFW;
import wily.factoryapi.base.client.FactoryGuiGraphics;
import wily.factoryapi.base.config.FactoryConfig;
import wily.factoryapi.base.config.FactoryConfigControl;
import wily.factoryapi.base.config.FactoryConfigDisplay;
import wily.legacy.client.CommonColor;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.screen.LegacyButton;
import wily.legacy.client.screen.LegacyConfigWidgets;
import wily.legacy.client.screen.Legacy4JSettingsScreen;
import wily.legacy.client.screen.LegacySliderButton;
import wily.legacy.client.screen.PanelVListScreen;
import wily.legacy.client.screen.RenderableVList;
import wily.legacy.client.screen.TickBox;
import wily.legacy.init.LegacyGameRules;
import wily.legacy.util.LegacySprites;

public final class RekindledSettingsScreen extends PanelVListScreen {
   private static final Component SPLIT_SCREEN = Component.translatable("l4jaddons.two_split_vertical");
   private static final Component VISIBLE_ON_MAPS = Component.translatable("l4jaddons.visible_on_maps");
   private final RekindledMenuProfileDefinition.ScreenProfile screenProfile;
   private final boolean showInfoBox;
   private final Map<LayoutElement, RekindledMenuProfileDefinition.ScreenWidget> profileWidgets = new IdentityHashMap<>();
   private Difficulty selectedDifficulty = Difficulty.EASY;

   public RekindledSettingsScreen(Screen parent) {
      this(parent, RekindledMenuProfiles.active());
   }

   public RekindledSettingsScreen(Screen parent, RekindledMenuProfile profile) {
      this(parent, profile, "settings", new RekindledMenuProfileDefinition.ScreenProfile(profile.settingsTitle(), profile.layout(), profile.settingsWidgets()));
   }

   public RekindledSettingsScreen(Screen parent, RekindledMenuProfile profile, String key) {
      this(parent, profile, key, profile.settingsScreen(key));
   }

   private RekindledSettingsScreen(Screen parent, RekindledMenuProfile profile, String key, RekindledMenuProfileDefinition.ScreenProfile screenProfile) {
      super(parent, screen -> screenProfile.layout().panel(screen), screenProfile.title());
      this.screenProfile = screenProfile;
      this.showInfoBox = screenProfile.widgets().stream().anyMatch(widget -> "difficulty".equals(widget.action()));
      profile.buildSettings(this, screenProfile);
   }

   public void addOption(FactoryConfig<?> option) {
      getRenderableVList().addRenderable(LegacyConfigWidgets.createWidget(option));
   }

   public void addOption(RekindledMenuProfileDefinition.ScreenWidget widget, FactoryConfig<?> option) {
      addProfileRenderable(widget, LegacyConfigWidgets.createWidget(option));
   }

   public <T> void addOption(RekindledMenuProfileDefinition.ScreenWidget widget, FactoryConfig<T> option, Component name) {
      addProfileRenderable(widget, LegacyConfigWidgets.createWidget(new NamedConfig<>(option, name)));
   }

   public void addDisabledSplitScreen(RekindledMenuProfileDefinition.ScreenWidget widget) {
      TickBox tickBox = new TickBox(0, 0, 200, false, value -> SPLIT_SCREEN, value -> null, value -> {});
      tickBox.active = false;
      addProfileRenderable(widget, tickBox);
   }

   public void addBooleanOption(RekindledMenuProfileDefinition.ScreenWidget widget, FactoryConfig<Boolean> option) {
      addBooleanOption(widget, option, Component.literal(widget.id()));
   }

   public void addBooleanOption(RekindledMenuProfileDefinition.ScreenWidget widget, FactoryConfig<Boolean> option, Component fallback) {
      TickBox tickBox = new TickBox(0, 0, 200, option.get(), value -> label(widget, fallback), value -> null, value -> {
         option.set(value.selected);
         option.save();
      }, option::get);
      addProfileRenderable(widget, tickBox);
   }

   public void addStaticTickBox(RekindledMenuProfileDefinition.ScreenWidget widget, boolean selected) {
      TickBox tickBox = new TickBox(0, 0, 200, selected, value -> label(widget), value -> null, value -> {});
      tickBox.active = false;
      addProfileRenderable(widget, tickBox);
   }

   public void addVisibleOnMaps(RekindledMenuProfileDefinition.ScreenWidget widget) {
      Minecraft minecraft = Minecraft.getInstance();
      addProfileRenderable(widget, new TickBox(0, 0, 200, visibleOnMapsValue(), value -> label(widget, VISIBLE_ON_MAPS), value -> null, tickBox -> {
         if (minecraft.player != null && minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            minecraft.player.connection.sendCommand("gamerule " + LegacyGameRules.GLOBAL_MAP_PLAYER_ICON.getId() + " " + tickBox.selected);
         }
      }, this::visibleOnMapsValue));
   }

   private boolean visibleOnMapsValue() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player == null || LegacyGameRules.getSidedBooleanGamerule(minecraft.player, LegacyGameRules.GLOBAL_MAP_PLAYER_ICON);
   }

   private Component label(RekindledMenuProfileDefinition.ScreenWidget widget) {
      return label(widget, Component.translatable("l4jaddons.menu." + widget.id()));
   }

   private Component label(RekindledMenuProfileDefinition.ScreenWidget widget, Component fallback) {
      return widget.label().getString().isBlank() ? fallback : widget.label();
   }

   private record NamedConfig<T>(FactoryConfig<T> config, Component name) implements FactoryConfig<T> {
      @Override
      public String getKey() {
         return config.getKey();
      }

      @Override
      public T defaultValue() {
         return config.defaultValue();
      }

      @Override
      public FactoryConfigControl<T> control() {
         return config.control();
      }

      @Override
      public FactoryConfig.StorageAccess getStorageAccess() {
         return config.getStorageAccess();
      }

      @Override
      public FactoryConfigDisplay<T> getDisplay() {
         return new NamedDisplay<>(config.getDisplay(), name);
      }

      @Override
      public T get() {
         return config.get();
      }

      @Override
      public void set(T value) {
         config.set(value);
      }
   }

   private record NamedDisplay<T>(FactoryConfigDisplay<T> display, Component name) implements FactoryConfigDisplay<T> {
      @Override
      public Component name() {
         return name;
      }

      @Override
      public Function<T, Component> tooltip() {
         return display.tooltip();
      }

      @Override
      public BiFunction<Component, T, Component> captionFunction() {
         return display.captionFunction();
      }

      @Override
      public Function<T, Component> valueToComponent() {
         return display.valueToComponent();
      }

      @Override
      public BiFunction<FactoryConfigDisplay<T>, T, Component> messageFunction() {
         return display.messageFunction();
      }
   }

   public void addDifficulty(RekindledMenuProfileDefinition.ScreenWidget widget) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || minecraft.player == null) {
         if (widget == null) {
            addOption(LegacyOptions.createWorldDifficulty);
         } else {
            addOption(widget, LegacyOptions.createWorldDifficulty);
         }
         return;
      }

      selectedDifficulty = minecraft.level.getDifficulty();
      LegacySliderButton<Difficulty> button = new LegacySliderButton<>(
         0,
         0,
         230,
         16,
         slider -> slider.getDefaultMessage(Component.translatable("options.difficulty"), RekindledDifficulty.name(slider.getObjectValue())),
         slider -> Tooltip.create(RekindledDifficulty.info(slider.getObjectValue())),
         minecraft.level.getDifficulty(),
         () -> Arrays.asList(Difficulty.values()),
         slider -> {
            selectedDifficulty = slider.getObjectValue();
            if (minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
               minecraft.player.connection.sendCommand("difficulty " + slider.getObjectValue().getSerializedName());
            }
         },
         () -> minecraft.level.getDifficulty()
      );
      button.active = minecraft.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
      addProfileRenderable(widget, button);
   }

   @Override
   public void renderableVListInit() {
      applyLayout(true);
   }

   @Override
   public void initRenderableVListEntry(RenderableVList list, Renderable renderable) {
      if (renderable instanceof AbstractWidget widget) {
         widget.setWidth(list.listWidth);
      }

      RekindledLayout layout = screenProfile.layout();
      if (renderable instanceof LegacySliderButton<?> slider) {
         slider.setHeight(layout.row());
      } else if (renderable instanceof LegacyButton button) {
         button.setHeight(layout.row());
      } else if (renderable instanceof TickBox tickBox) {
         tickBox.updateHeight();
         tickBox.setHeight(layout.smallRow());
      }
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      applyLayout(false);
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      if (showInfoBox) {
         renderInfoBox(graphics);
      }
   }

   //? if <1.21.11 {
   /*@Override
   public boolean keyPressed(int key, int scancode, int modifiers) {
      return this.keyPressed(new KeyEvent(key, scancode, modifiers));
   }
   *///?}

   //? if >=1.21.11
   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == GLFW.GLFW_KEY_O) {
         minecraft.setScreen(new Legacy4JSettingsScreen(this));
         return true;
      }
      //? if >=1.21.11 {
      return super.keyPressed(event);
      //?} else {
      /*return super.keyPressed(event.key(), event.scancode(), event.modifiers());
      *///?}
   }

   private void applyLayout(boolean force) {
      RekindledLayout layout = screenProfile.layout();
      layout.applyPanel(this, panel);
      if (force) {
         getRenderableVList().layoutSpacing(item -> layout.spacing()).init(panel.x, panel.y, panel.width, 0);
      }
      repositionRenderableVList(layout);
   }

   private void repositionRenderableVList(RekindledLayout layout) {
      RenderableVList list = getRenderableVList();
      list.listWidth = panel.width;
      //? if >=1.21.11 {
      list.listHeight = panel.height;
      //?} else {
      /*((creepereater.l4jaddons.client.mixin.neoforge.RenderableVListAccessor)list).l4jaddons$setListHeight(panel.height);
      *///?}
      int y = 0;
      for (Renderable renderable : list.renderables) {
         initRenderableVListEntry(list, renderable);
         if (renderable instanceof LayoutElement element) {
            RekindledMenuProfileDefinition.ScreenWidget profileWidget = profileWidgets.get(element);
            if (profileWidget == null) {
               int rowHeight = renderable instanceof TickBox ? layout.smallRow() : renderable instanceof LegacyButton || renderable instanceof LegacySliderButton<?> ? layout.row() : element.getHeight();
               element.setX(panel.x + layout.padding());
               element.setY(panel.y + layout.padding() + y);
               y += rowHeight + layout.spacing();
               if (renderable instanceof AbstractWidget widget) {
                  widget.setWidth(panel.width - layout.padding() * 2);
               }
            } else {
               element.setX(panel.x + profileWidget.x());
               element.setY(panel.y + profileWidget.y());
               if (renderable instanceof AbstractWidget widget) {
                  widget.setRectangle(profileWidget.width(), profileWidget.height(), panel.x + profileWidget.x(), panel.y + profileWidget.y());
               }
            }
         }
      }
   }

   private void addProfileRenderable(RekindledMenuProfileDefinition.ScreenWidget widget, Renderable renderable) {
      if (widget != null && renderable instanceof LayoutElement element) {
         profileWidgets.put(element, widget);
      }
      getRenderableVList().addRenderable(renderable);
   }

   private void renderInfoBox(GuiGraphicsExtractor graphics) {
      int boxWidth = Math.max(40, Math.min(342, width - 30));
      int boxHeight = 64;
      int x = (width - boxWidth) / 2;
      int y = Math.min(height - boxHeight - 20, panel.y + panel.height + 8);
      FactoryGuiGraphics.of(graphics).blitSprite(LegacySprites.POINTER_PANEL, x, y, boxWidth, boxHeight);

      List<FormattedCharSequence> lines = font.split(RekindledDifficulty.info(selectedDifficulty), boxWidth - 16);
      for (int i = 0; i < Math.min(lines.size(), 4); i++) {
         graphics.text(font, lines.get(i), x + 8, y + 8 + i * 10, CommonColor.TIP_TEXT.get(), false);
      }
   }
}

