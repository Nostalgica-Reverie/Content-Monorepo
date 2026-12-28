package creepereater.l4jaddons.client.features.rekindledmenus.profile;

import com.google.gson.Gson;
import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;

public final class RekindledMenuProfileDefinitionLoader {
   private static final Gson GSON = new Gson();
   private static final String PREFIX = "assets/l4jaddons/rekindled_menus/profiles/";
   private static final RekindledLayout DEFAULT_LAYOUT = new RekindledLayout(150, 190, 166, 18, 7, 5, 10, 14);

   private RekindledMenuProfileDefinitionLoader() {
   }

   public static RekindledMenuProfileDefinition load(String key) {
      RawProfile raw = read(key);
      if (raw == null && !"tu0".equals(key)) {
         raw = read("tu0");
      }
      return raw == null ? empty() : raw.definition();
   }

   private static RawProfile read(String key) {
      String path = PREFIX + key + ".json";
      try (InputStream stream = RekindledMenuProfileDefinitionLoader.class.getClassLoader().getResourceAsStream(path)) {
         if (stream == null) {
            return null;
         }
         return GSON.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), RawProfile.class);
      } catch (Exception err) {
         L4JAddons.LOGGER.warn("Failed to read rekindled profile {}", path, err);
         return null;
      }
   }

   private static RekindledMenuProfileDefinition empty() {
      Component title = Component.literal("Settings");
      RekindledMenuProfileDefinition.ScreenProfile screen = new RekindledMenuProfileDefinition.ScreenProfile(title, DEFAULT_LAYOUT, List.of());
      return new RekindledMenuProfileDefinition(DEFAULT_LAYOUT, title, List.of(), List.of(), screen, Map.of(), screen, screen);
   }

   private static RekindledLayout layout(RawLayout raw, RekindledLayout fallback) {
      if (raw == null) {
         return fallback;
      }
      return new RekindledLayout(
         value(raw.basePanelHeight, fallback.basePanelHeight()),
         value(raw.panelWidth, fallback.panelWidth()),
         value(raw.panelHeight, fallback.panelHeight()),
         value(raw.panelYOffset, fallback.panelYOffset()),
         value(raw.padding, fallback.padding()),
         value(raw.spacing, fallback.spacing()),
         value(raw.smallRow, fallback.smallRow()),
         value(raw.row, fallback.row())
      );
   }

   private static RekindledMenuProfileDefinition.ScreenProfile screen(RawScreen raw, Component titleFallback, RekindledLayout layoutFallback) {
      if (raw == null) {
         return new RekindledMenuProfileDefinition.ScreenProfile(titleFallback, layoutFallback, List.of());
      }
      RekindledLayout layout = layout(raw.layout, layoutFallback);
      return new RekindledMenuProfileDefinition.ScreenProfile(component(raw.title, titleFallback), layout, widgets(raw.widgets));
   }

   private static Map<String, RekindledMenuProfileDefinition.ScreenProfile> screens(Map<String, RawScreen> raw, Component titleFallback, RekindledLayout layoutFallback) {
      if (raw == null || raw.isEmpty()) {
         return Map.of();
      }
      LinkedHashMap<String, RekindledMenuProfileDefinition.ScreenProfile> values = new LinkedHashMap<>();
      for (Map.Entry<String, RawScreen> entry : raw.entrySet()) {
         if (!blank(entry.getKey())) {
            values.put(entry.getKey(), screen(entry.getValue(), titleFallback, layoutFallback));
         }
      }
      return Map.copyOf(values);
   }

   private static List<RekindledMenuProfile.HelpTopic> helpTopics(List<RawHelpTopic> raw) {
      if (raw == null || raw.isEmpty()) {
         return List.of();
      }
      ArrayList<RekindledMenuProfile.HelpTopic> values = new ArrayList<>();
      for (RawHelpTopic topic : raw) {
         if (topic != null && !blank(topic.title) && !blank(topic.path)) {
            values.add(new RekindledMenuProfile.HelpTopic(topic.title, topic.path));
         }
      }
      return List.copyOf(values);
   }

   private static List<RekindledMenuProfileDefinition.MenuEntry> entries(List<RawMenuEntry> raw) {
      if (raw == null || raw.isEmpty()) {
         return List.of();
      }
      ArrayList<RekindledMenuProfileDefinition.MenuEntry> values = new ArrayList<>();
      for (RawMenuEntry entry : raw) {
         if (entry != null && !blank(entry.title) && !blank(entry.action)) {
            values.add(new RekindledMenuProfileDefinition.MenuEntry(entry.title, entry.action));
         }
      }
      return List.copyOf(values);
   }

   private static List<RekindledMenuProfileDefinition.ScreenWidget> widgets(List<RawWidget> raw) {
      if (raw == null || raw.isEmpty()) {
         return List.of();
      }
      ArrayList<RekindledMenuProfileDefinition.ScreenWidget> values = new ArrayList<>();
      for (RawWidget widget : raw) {
         if (widget == null || blank(widget.id)) {
            continue;
         }
         String action = text(widget.action, "");
         values.add(new RekindledMenuProfileDefinition.ScreenWidget(
            widget.id,
            text(widget.type, action.isBlank() ? "label" : "option"),
            action,
            value(widget.x, 0),
            value(widget.y, 0),
            value(widget.width, 1),
            value(widget.height, 1),
            widget.label == null ? Component.empty() : Component.literal(widget.label)
         ));
      }
      return List.copyOf(values);
   }

   private static Component component(String value, Component fallback) {
      return blank(value) ? fallback : Component.literal(value);
   }

   private static String text(String value, String fallback) {
      return blank(value) ? fallback : value;
   }

   private static int value(Integer value, int fallback) {
      return value == null ? fallback : value;
   }

   private static boolean blank(String value) {
      return value == null || value.isBlank();
   }

   private static final class RawProfile {
      String settingsTitle;
      RawLayout layout;
      List<RawHelpTopic> helpTopics;
      List<RawMenuEntry> helpAndOptionsEntries;
      RawScreen settingsMenu;
      Map<String, RawScreen> settingsScreens;
      RawScreen settings;
      RawScreen createWorld;

      RekindledMenuProfileDefinition definition() {
         RekindledLayout layout = layout(this.layout, DEFAULT_LAYOUT);
         Component title = Component.literal(text(settingsTitle, "Settings"));
         return new RekindledMenuProfileDefinition(
            layout,
            title,
            helpTopics(helpTopics),
            entries(helpAndOptionsEntries),
            screen(settingsMenu, title, layout),
            screens(settingsScreens, title, layout),
            screen(settings, title, layout),
            screen(createWorld, title, layout)
         );
      }
   }

   private static final class RawLayout {
      Integer basePanelHeight;
      Integer panelWidth;
      Integer panelHeight;
      Integer panelYOffset;
      Integer padding;
      Integer spacing;
      Integer smallRow;
      Integer row;
   }

   private static final class RawHelpTopic {
      String title;
      String path;
   }

   private static final class RawMenuEntry {
      String title;
      String action;
   }

   private static final class RawScreen {
      String title;
      RawLayout layout;
      List<RawWidget> widgets;
   }

   private static final class RawWidget {
      String id;
      String type;
      String action;
      Integer x;
      Integer y;
      Integer width;
      Integer height;
      String label;
   }
}
