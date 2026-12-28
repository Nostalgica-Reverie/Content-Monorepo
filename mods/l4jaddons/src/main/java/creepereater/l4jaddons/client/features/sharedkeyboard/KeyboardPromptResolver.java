package creepereater.l4jaddons.client.features.sharedkeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

public final class KeyboardPromptResolver {
   private static final Prompt DEFAULT = new Prompt("Keyboard", "Enter text");
   private static final List<Rule> RULES = new ArrayList<>();

   private KeyboardPromptResolver() {
   }

   public static void register(String key, String title, String description) {
      registerScreen(key, title, description);
      registerTarget(key, title, description);
   }

   public static void registerScreen(String key, String title, String description) {
      RULES.add(new Rule(Source.SCREEN, cleanKey(key), new Prompt(title, description)));
   }

   public static void registerTitle(String key, String title, String description) {
      RULES.add(new Rule(Source.TITLE, cleanKey(key), new Prompt(title, description)));
   }

   public static void registerTarget(String key, String title, String description) {
      RULES.add(new Rule(Source.TARGET, cleanKey(key), new Prompt(title, description)));
   }

   public static Prompt resolve(Screen parent, GuiEventListener target) {
      Prompt prompt = match(Source.SCREEN, cleanKey(parent == null ? "" : parent.getClass().getSimpleName()));
      if (prompt != null) {
         return prompt;
      }

      String title = clean(parent == null ? "" : parent.getTitle().getString());
      prompt = match(Source.TITLE, cleanKey(title));
      if (prompt != null) {
         return prompt;
      }

      if (!title.isBlank()) {
         return new Prompt(title, DEFAULT.description());
      }

      prompt = match(Source.TARGET, cleanKey(target == null ? "" : target.getClass().getSimpleName()));
      return prompt == null ? DEFAULT : prompt;
   }

   private static Prompt match(Source source, String value) {
      if (value.isBlank()) {
         return null;
      }

      for (Rule rule : RULES) {
         if (rule.source() == source && value.contains(rule.key())) {
            return rule.prompt();
         }
      }

      return null;
   }

   private static String clean(String value) {
      String text = value == null ? "" : value.trim();
      return text.isBlank() || text.startsWith("gui.") || text.startsWith("legacy.") ? "" : text;
   }

   private static String cleanKey(String value) {
      StringBuilder key = new StringBuilder();
      for (char c : value.toLowerCase(Locale.ROOT).toCharArray()) {
         if (Character.isLetterOrDigit(c)) {
            key.append(c);
         }
      }

      return key.toString();
   }

   static {
      register("createworld", "Create New World", "Enter a name for your world");
      registerTitle("createnewworld", "Create New World", "Enter a name for your world");
      register("sign", "Edit Sign", "Enter text for your sign");
      registerTitle("entersigntext", "Edit Sign", "Enter text for your sign");
      registerTitle("editsign", "Edit Sign", "Enter text for your sign");
   }

   public record Prompt(String title, String description) {
   }

   private record Rule(Source source, String key, Prompt prompt) {
   }

   private enum Source {
      SCREEN,
      TITLE,
      TARGET
   }
}
