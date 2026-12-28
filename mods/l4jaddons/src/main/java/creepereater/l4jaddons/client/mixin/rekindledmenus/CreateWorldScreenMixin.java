package creepereater.l4jaddons.client.mixin.rekindledmenus;

import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledDifficulty;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledMenus;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledWorldMoreOptionsScreen;
import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfileDefinition;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfiles;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.factoryapi.base.client.UIAccessor;
import wily.legacy.client.CommonColor;
import wily.legacy.client.screen.LegacyButton;
import wily.legacy.client.screen.LegacySliderButton;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.TickBox;
import wily.legacy.util.client.LegacyRenderUtil;

@Mixin(value = CreateWorldScreen.class, priority = 900)
public abstract class CreateWorldScreenMixin extends Screen {
   @Shadow
   @Final
   private WorldCreationUiState uiState;
   @Unique
   private Panel l4jaddons$panel;
   @Unique
   private RekindledLayout l4jaddons$layout;
   @Unique
   private List<RekindledMenuProfileDefinition.ScreenWidget> l4jaddons$createWorldWidgets = List.of();
   @Unique
   private Map<String, AbstractWidget> l4jaddons$widgets = Map.of();
   @Unique
   private boolean l4jaddons$vanillaCreateWorld;

   protected CreateWorldScreenMixin(Component title) {
      super(title);
   }

   @Shadow
   protected abstract void onCreate();

   @Inject(method = "init", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$init(CallbackInfo ci) {
      if (!RekindledMenus.active()) {
         return;
      }

      if (l4jaddons$vanillaCreateWorld) {
         l4jaddons$clearProfileState();
         return;
      }

      ci.cancel();
      clearWidgets();
      RekindledMenuProfileDefinition.ScreenProfile createWorld = RekindledMenuProfiles.active().createWorldScreen();
      l4jaddons$layout = createWorld.layout();
      l4jaddons$createWorldWidgets = createWorld.widgets();
      l4jaddons$widgets = new HashMap<>();
      l4jaddons$panel = l4jaddons$layout.panel(this);
      l4jaddons$panel.init();
      addRenderableOnly(l4jaddons$panel);

      for (RekindledMenuProfileDefinition.ScreenWidget widget : l4jaddons$createWorldWidgets) {
         l4jaddons$addProfileWidget(widget);
      }

      EditBox nameEdit = l4jaddons$widget("name", EditBox.class);
      if (nameEdit != null) {
         setInitialFocus(nameEdit);
      }

      AbstractWidget difficultyWidget = l4jaddons$widgets.get("difficulty");
      if (difficultyWidget instanceof LegacySliderButton<?> difficulty) {
         uiState.addListener(state -> {
            difficulty.updateValue();
            difficulty.updateMessage();
            difficulty.active = !state.isHardcore();
         });
      }

      l4jaddons$applyLayout();
      uiState.onChanged();
   }

   @Unique
   private void l4jaddons$clearProfileState() {
      l4jaddons$panel = null;
      l4jaddons$layout = null;
      l4jaddons$createWorldWidgets = List.of();
      l4jaddons$widgets = Map.of();
   }

   @Unique
   private void l4jaddons$addProfileWidget(RekindledMenuProfileDefinition.ScreenWidget widget) {
      if (widget.isLabel()) {
         return;
      }

      AbstractWidget screenWidget = l4jaddons$createProfileWidget(widget);
      if (screenWidget == null) {
         return;
      }

      l4jaddons$widgets.put(widget.id(), addRenderableWidget(screenWidget));
   }

   @Unique
   private AbstractWidget l4jaddons$createProfileWidget(RekindledMenuProfileDefinition.ScreenWidget widget) {
      String action = widget.action();
      if (action == null || action.isBlank()) {
         L4JAddons.LOGGER.warn("Missing create world profile action for widget {}", widget.id());
         return null;
      }
      l4jaddons$validateWidgetType(widget);
      return switch (action) {
         case "online_game", "invite_only", "friends_of_friends" -> l4jaddons$disabledTickBox(l4jaddons$label(widget, Component.translatable("l4jaddons.menu." + widget.id())), false);
         case "friends_of_friends_checked" -> l4jaddons$disabledTickBox(l4jaddons$label(widget, Component.translatable("l4jaddons.menu." + widget.id())), true);
         case "world_name" -> l4jaddons$nameEdit();
         case "seed" -> l4jaddons$seedEdit(widget.label());
         case "game_mode" -> l4jaddons$gameModeButton();
         case "difficulty" -> l4jaddons$difficultyButton();
         case "create_world" -> new LegacyButton(0, 0, widget.width(), widget.height(), l4jaddons$label(widget, Component.translatable("selectWorld.create")), button -> onCreate());
         case "load_world" -> new LegacyButton(0, 0, widget.width(), widget.height(), l4jaddons$label(widget, Component.translatable("legacy.menu.load_save.load")), button -> onCreate());
         case "more_options" -> new LegacyButton(0, 0, widget.width(), widget.height(), l4jaddons$label(widget, Component.translatable("createWorld.tab.more.title")), button -> Minecraft.getInstance().setScreen(new RekindledWorldMoreOptionsScreen((Screen)(Object)this, uiState)));
         default -> {
            L4JAddons.LOGGER.warn("Unknown create world profile action {} for widget {}", widget.action(), widget.id());
            yield null;
         }
      };
   }

   @Unique
   private void l4jaddons$validateWidgetType(RekindledMenuProfileDefinition.ScreenWidget widget) {
      String expected = l4jaddons$expectedWidgetType(widget.action());
      if (!expected.isEmpty() && !expected.equals(widget.type())) {
         L4JAddons.LOGGER.warn("Create world profile widget {} uses type {} for {} but expected {}", widget.id(), widget.type(), widget.action(), expected);
      }
   }

   @Unique
   private String l4jaddons$expectedWidgetType(String action) {
      return switch (action) {
         case "online_game", "invite_only", "friends_of_friends", "friends_of_friends_checked" -> "tick_box";
         case "world_name", "seed" -> "text";
         case "game_mode", "difficulty" -> "option";
         case "create_world", "load_world", "more_options" -> "button";
         default -> "";
      };
   }

   @Unique
   private EditBox l4jaddons$nameEdit() {
      EditBox editBox = new EditBox(font, 0, 0, 1, 1, Component.translatable("selectWorld.enterName"));
      String name = uiState.getName();
      if (name.isBlank()) {
         name = "New World";
         uiState.setName(name);
      }
      editBox.setValue(name);
      editBox.setResponder(uiState::setName);
      uiState.addListener(state -> editBox.setTooltip(Tooltip.create(Component.translatable("selectWorld.targetFolder", Component.literal(state.getTargetFolder()).withStyle(ChatFormatting.ITALIC)))));
      return editBox;
   }

   @Unique
   private EditBox l4jaddons$seedEdit(Component label) {
      EditBox editBox = new EditBox(font, 0, 0, 1, 1, label);
      editBox.setValue(uiState.getSeed());
      editBox.setResponder(value -> uiState.setSeed(editBox.getValue()));
      return editBox;
   }

   @Unique
   private LegacySliderButton<SelectedGameMode> l4jaddons$gameModeButton() {
      return new LegacySliderButton<>(
         0,
         0,
         1,
         1,
         slider -> slider.getDefaultMessage(Component.translatable("selectWorld.gameMode"), slider.getObjectValue().displayName),
         slider -> Tooltip.create(slider.getObjectValue().getInfo()),
         uiState.getGameMode(),
         () -> List.of(SelectedGameMode.SURVIVAL, SelectedGameMode.CREATIVE),
         slider -> uiState.setGameMode(slider.getObjectValue()),
         uiState::getGameMode
      );
   }

   @Unique
   private LegacySliderButton<Difficulty> l4jaddons$difficultyButton() {
      return new LegacySliderButton<>(
         0,
         0,
         1,
         1,
         slider -> slider.getDefaultMessage(Component.translatable("options.difficulty"), RekindledDifficulty.name(slider.getObjectValue())),
         slider -> Tooltip.create(RekindledDifficulty.info(slider.getObjectValue())),
         uiState.getDifficulty(),
         () -> Arrays.asList(Difficulty.values()),
         slider -> uiState.setDifficulty(slider.getObjectValue()),
         uiState::getDifficulty
      );
   }

   @Unique
   private TickBox l4jaddons$disabledTickBox(Component msg, boolean selected) {
      TickBox tickBox = new TickBox(0, 0, 1, selected, value -> msg, value -> null, value -> {});
      tickBox.active = false;
      return tickBox;
   }

   @Unique
   private void l4jaddons$openVanillaCreateWorld() {
      l4jaddons$vanillaCreateWorld = true;
      Minecraft.getInstance().setScreen((Screen)(Object)this);
   }

   @Unique
   private Component l4jaddons$label(RekindledMenuProfileDefinition.ScreenWidget widget, Component fallback) {
      return widget.label().getString().isBlank() ? fallback : widget.label();
   }

   private Component l4jaddons$label(RekindledMenuProfileDefinition.ScreenWidget widget) {
      return widget.label().getString().isBlank() ? Component.translatable("l4jaddons.menu." + widget.id()) : widget.label();
   }

   @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
      if (!RekindledMenus.active() || l4jaddons$vanillaCreateWorld || l4jaddons$panel == null) {
         return;
      }

      ci.cancel();
      l4jaddons$applyLayout();
      LegacyRenderUtil.renderDefaultBackground(UIAccessor.of(this), graphics, false);
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      for (RekindledMenuProfileDefinition.ScreenWidget widget : l4jaddons$createWorldWidgets) {
         if (widget.isLabel()) {
            if (widget.id().equals("icon")) {
               l4jaddons$drawIconHolder(graphics, widget);
            } else {
               l4jaddons$drawLabel(graphics, widget);
            }
         }
      }
   }

   @Unique
   private void l4jaddons$drawIconHolder(GuiGraphicsExtractor graphics, RekindledMenuProfileDefinition.ScreenWidget widget) {
      int x = l4jaddons$panel.x + widget.x();
      int y = l4jaddons$panel.y + widget.y();
      int width = Math.max(1, widget.width());
      int height = Math.max(1, widget.height());
      graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, 0xFF5F5F5F);
      graphics.fill(x, y, x + width, y + height, 0xFFA0A0A0);
   }

   @Unique
   private void l4jaddons$drawLabel(GuiGraphicsExtractor graphics, RekindledMenuProfileDefinition.ScreenWidget widget) {
      AbstractWidget target = l4jaddons$labelTarget(widget.id());
      Component label = widget.label().getString().isBlank() ? Component.translatable("l4jaddons.menu." + widget.id()) : widget.label();
      int x = target == null ? l4jaddons$panel.x + widget.x() : target.getX();
      int y = target == null ? l4jaddons$panel.y + widget.y() : target.getY() - font.lineHeight - 2;
      graphics.text(font, label, x, y, CommonColor.GRAY_TEXT.get(), false);
   }

   @Unique
   private AbstractWidget l4jaddons$labelTarget(String id) {
      return switch (id) {
         case "name_label" -> l4jaddons$widgets.get("name");
         case "seed_label" -> l4jaddons$widgets.get("seed");
         case "seed_hint" -> l4jaddons$widgets.containsKey("game_mode") ? null : l4jaddons$widgets.get("difficulty");
         default -> null;
      };
   }

   @Unique
   private void l4jaddons$applyLayout() {
      if (l4jaddons$panel == null || l4jaddons$layout == null) {
         return;
      }

      l4jaddons$layout.applyPanel(this, l4jaddons$panel);
      for (RekindledMenuProfileDefinition.ScreenWidget widget : l4jaddons$createWorldWidgets) {
         if (!widget.isLabel()) {
            l4jaddons$place(l4jaddons$widgets.get(widget.id()), l4jaddons$panel.x + widget.x(), l4jaddons$panel.y + widget.y(), widget.width(), widget.height());
         }
      }
   }

   @Unique
   private <T extends AbstractWidget> T l4jaddons$widget(String id, Class<T> type) {
      AbstractWidget widget = l4jaddons$widgets.get(id);
      return type.isInstance(widget) ? type.cast(widget) : null;
   }

   @Unique
   private void l4jaddons$place(AbstractWidget widget, int x, int y, int width, int height) {
      if (widget != null) {
         //? if <1.21.11
         //boolean resized = widget.getWidth() != width;
         widget.setRectangle(width, height, x, y);
         //? if <1.21.11 {
         /*if (resized && widget instanceof EditBox editBox) {
            editBox.moveCursorToEnd(false);
         }
         *///?}
      }
   }
}

