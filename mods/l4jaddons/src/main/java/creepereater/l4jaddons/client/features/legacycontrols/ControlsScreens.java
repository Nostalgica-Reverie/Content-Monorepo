package creepereater.l4jaddons.client.features.legacycontrols;

import creepereater.l4jaddons.client.features.legacycontrols.screen.ControllerLayoutScreen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wily.factoryapi.base.ArbitrarySupplier;
import wily.factoryapi.base.config.FactoryConfig;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.screen.ControllerMappingScreen;
import wily.legacy.client.screen.LegacyKeyMappingScreen;
import wily.legacy.client.screen.OptionsScreen;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.RenderableVListScreen;
import wily.legacy.client.screen.OptionsScreen.Section;

public final class ControlsScreens {
   private static final Component TITLE = Component.translatable("controls.title");
   private static final Component MOUSE_TITLE = Component.translatable("options.mouse_settings.title");

   private ControlsScreens() {
   }

   public static Screen createLayoutScreen(Screen parent) {
      return new ControllerLayoutScreen(parent);
   }

   public static void openLegacyControls(Minecraft minecraft, Screen parent) {
      minecraft.setScreen(createLegacyControls(parent));
   }

   private static Screen createLegacyControls(Screen parent) {
      return new RenderableVListScreen(
         parent,
         TITLE,
         list -> list.addRenderables(
            new Renderable[]{
               Button.builder(MOUSE_TITLE, button -> Minecraft.getInstance().setScreen(createMouseSettings(list.getScreen()))).build(),
               Button.builder(
                     Component.translatable("controls.keybinds.title"),
                     button -> Minecraft.getInstance().setScreen(new LegacyKeyMappingScreen(list.getScreen()))
                  )
                  .build(),
               Button.builder(
                     Component.translatable("legacy.options.selectedController"),
                     button -> Minecraft.getInstance().setScreen(new ControllerMappingScreen(list.getScreen()))
                  )
                  .build()
            }
         )
      );
   }

   private static Screen createMouseSettings(Screen parent) {
      return new OptionsScreen(
         parent,
         new Section(
            MOUSE_TITLE,
            screen -> Panel.centered(screen, 250, 130),
            new ArrayList<>(
               List.of(
                  screen -> screen.getRenderableVList().addMultSliderOption(LegacyOptions.of(Minecraft.getInstance().options.sensitivity()), 2.0),
                  screen -> screen.getRenderableVList().addMultSliderOption(LegacyOptions.of(Minecraft.getInstance().options.mouseWheelSensitivity()), 2.0),
                  screen -> screen.getRenderableVList()
                     .addOptions(
                        new FactoryConfig[]{
                           //? if >=1.21.11 {
                           LegacyOptions.of(Minecraft.getInstance().options.invertMouseX()),
                           LegacyOptions.of(Minecraft.getInstance().options.invertMouseY()),
                           //?} else {
                           /*LegacyOptions.of(Minecraft.getInstance().options.invertYMouse()),
                           *///?}
                           LegacyOptions.of(Minecraft.getInstance().options.discreteMouseScroll()),
                           LegacyOptions.of(Minecraft.getInstance().options.touchscreen()),
                           LegacyOptions.cursorAtFirstInventorySlot,
                           LegacyOptions.systemCursor
                        }
                     )
               )
            ),
            ArbitrarySupplier.empty()
         )
      );
   }
}
