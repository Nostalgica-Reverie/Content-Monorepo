package creepereater.l4jaddons.client.features.rekindledmenus;

import creepereater.l4jaddons.client.config.RekindledMenuVersion;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfile;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfiles;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import wily.legacy.Legacy4JClient;
import wily.legacy.client.screen.ConfirmationScreen;
import wily.legacy.client.screen.HowToPlayScreen;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.PanelVListScreen;
import wily.legacy.client.screen.RenderableVList;
import wily.legacy.client.screen.RenderableVListScreen;
import wily.legacy.util.LegacySprites;

public final class RekindledMenus {
   private RekindledMenus() {
   }

   public static boolean active() {
      return RekindledMenuProfiles.enabled();
   }

   public static void rebuildHelpAndOptions(RenderableVListScreen screen) {
      RekindledMenuProfile profile = RekindledMenuProfiles.active();
      RenderableVList list = screen.getRenderableVList();
      list.renderables.clear();
      for (RekindledMenuProfile.Entry entry : profile.helpAndOptionsEntries()) {
         list.addRenderable(button(entry.title(), () -> entry.create(screen)));
      }
   }

   public static Screen createHowToPlayScreen(Screen parent) {
      RekindledMenuProfile profile = RekindledMenuProfiles.active();
      if (usesPanelHowToPlay(profile.version())) {
         return new PanelVListScreen(parent, screen -> Panel.centered(screen, LegacySprites.PANEL, 240, Math.min(7, profile.helpTopics().size()) * 25 + 24, 0, 20), Component.translatable("legacy.menu.how_to_play")) {
            @Override
            public void renderableVListInit() {
               RenderableVList list = getRenderableVList();
               if (list.renderables.isEmpty()) {
                  for (RekindledMenuProfile.HelpTopic topic : profile.helpTopics()) {
                     list.addRenderable(button(topic.title(), () -> createTopicScreen(list.getScreen(), topic.path())));
                  }
               }
               list.cyclic(false).layoutSpacing(item -> 5).init(panel.x + 12, panel.y + 8, panel.width - 25, panel.height - 16);
            }
         };
      }
      return new RenderableVListScreen(parent, Component.translatable("legacy.menu.how_to_play"), list -> {
         for (RekindledMenuProfile.HelpTopic topic : profile.helpTopics()) {
            list.addRenderable(button(topic.title(), () -> createTopicScreen(list.getScreen(), topic.path())));
         }
      });
   }

   private static boolean usesPanelHowToPlay(RekindledMenuVersion version) {
      return version != RekindledMenuVersion.TU0 && version != RekindledMenuVersion.TU1;
   }

   public static Screen createTopicScreen(Screen parent, String path) {
      return HowToPlayScreen.Section.list
         .stream()
         .filter(section -> section.uiDefinitionLocation().getPath().equals("ui_definitions/how_to_play/" + path + ".json"))
         .findFirst()
         .map(section -> (Screen)section.build(parent))
         .orElse(parent);
   }

   public static Screen createResetScreen(Screen parent) {
      return new ConfirmationScreen(
         parent,
         Component.translatable("legacy.menu.reset_settings"),
         Component.translatable("legacy.menu.reset_message"),
         screen -> {
            Legacy4JClient.resetOptions(Minecraft.getInstance());
            screen.onClose();
         }
      );
   }

   private static Button button(String text, Supplier<Screen> screen) {
      return Button.builder(Component.literal(text), button -> Minecraft.getInstance().setScreen(screen.get())).build();
   }
}
