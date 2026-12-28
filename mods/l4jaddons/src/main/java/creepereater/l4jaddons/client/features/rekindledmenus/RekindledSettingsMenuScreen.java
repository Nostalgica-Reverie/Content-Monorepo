package creepereater.l4jaddons.client.features.rekindledmenus;

import creepereater.l4jaddons.client.features.legacycontrols.ControlsScreens;
import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfile;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfileDefinition;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wily.legacy.client.screen.LegacyButton;
import wily.legacy.client.screen.PanelVListScreen;
import wily.legacy.client.screen.RenderableVList;

public final class RekindledSettingsMenuScreen extends PanelVListScreen {
   private final RekindledMenuProfile profile;
   private final RekindledMenuProfileDefinition.ScreenProfile menu;
   private final Map<LayoutElement, RekindledMenuProfileDefinition.ScreenWidget> profileWidgets = new IdentityHashMap<>();

   public RekindledSettingsMenuScreen(Screen parent, RekindledMenuProfile profile) {
      this(parent, profile, profile.settingsMenu());
   }

   private RekindledSettingsMenuScreen(Screen parent, RekindledMenuProfile profile, RekindledMenuProfileDefinition.ScreenProfile menu) {
      super(parent, screen -> menu.layout().panel(screen), menu.title());
      this.profile = profile;
      this.menu = menu;
      for (RekindledMenuProfileDefinition.ScreenWidget widget : menu.widgets()) {
         addButton(widget);
      }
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
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      applyLayout(false);
      super.extractRenderState(graphics, mouseX, mouseY, delta);
   }

   private void applyLayout(boolean force) {
      RekindledLayout layout = menu.layout();
      layout.applyPanel(this, panel);
      if (force) {
         getRenderableVList().layoutSpacing(item -> layout.spacing()).init(panel.x, panel.y, panel.width, 0);
      }
      repositionRenderableVList(layout);
   }

   private void addButton(RekindledMenuProfileDefinition.ScreenWidget widget) {
      Component label = widget.label().getString().isBlank() ? Component.translatable("l4jaddons.menu." + widget.id()) : widget.label();
      LegacyButton button = new LegacyButton(0, 0, widget.width(), widget.height(), label, value -> Minecraft.getInstance().setScreen(open(widget.action())));
      profileWidgets.put(button, widget);
      getRenderableVList().addRenderable(button);
   }

   private Screen open(String action) {
      if (profile.settingsScreens().containsKey(action)) {
         return new RekindledSettingsScreen(this, profile, action);
      }
      return switch (action) {
         case "settings_control", "controls_layout" -> ControlsScreens.createLayoutScreen(this);
         case "reset_defaults" -> RekindledMenus.createResetScreen(this);
         default -> this;
      };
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
            RekindledMenuProfileDefinition.ScreenWidget widget = profileWidgets.get(element);
            if (widget == null) {
               element.setX(panel.x + layout.padding());
               element.setY(panel.y + layout.padding() + y);
               y += element.getHeight() + layout.spacing();
               if (renderable instanceof AbstractWidget button) {
                  button.setWidth(panel.width - layout.padding() * 2);
               }
            } else {
               element.setX(panel.x + widget.x());
               element.setY(panel.y + widget.y());
               if (renderable instanceof AbstractWidget button) {
                  button.setRectangle(widget.width(), widget.height(), panel.x + widget.x(), panel.y + widget.y());
               }
            }
         }
      }
   }

}
