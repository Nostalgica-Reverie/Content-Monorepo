package creepereater.l4jaddons.client.features.sharedkeyboard;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public record KeyboardLayout(String[][] letters, String[][] symbols, String[][] accents) {
   private static final Gson GSON = new Gson();
   public static final KeyboardLayout PS3 = load("ps3");
   public static final KeyboardLayout PS_VITA = load("ps_vita");
   public static final KeyboardLayout XBOX_360 = load("xbox360");

   public KeyboardLayout {
      validate("letters", letters);
      validate("symbols", symbols);
      validate("accents", accents);
      if (letters.length != symbols.length || letters.length != accents.length) {
         throw new IllegalArgumentException("Keyboard layouts must have the same row count");
      }
      if (letters[0].length != symbols[0].length || letters[0].length != accents[0].length) {
         throw new IllegalArgumentException("Keyboard layouts must have the same column count");
      }
   }

   public int rows() {
      return this.letters.length;
   }

   public int columns() {
      return this.letters[0].length;
   }

   public String label(KeyboardPage page, boolean caps, int row, int col) {
      String label = this.rows(page)[row][col];
      return caps && page != KeyboardPage.SYMBOLS ? label.toUpperCase(Locale.ROOT) : label;
   }

   private String[][] rows(KeyboardPage page) {
      return switch (page) {
         case LETTERS -> this.letters;
         case SYMBOLS -> this.symbols;
         case ACCENTS -> this.accents;
      };
   }

   private static void validate(String name, String[][] rows) {
      if (rows == null || rows.length == 0 || rows[0] == null || rows[0].length == 0) {
         throw new IllegalArgumentException(name + " layout cannot be empty");
      }

      int columns = rows[0].length;
      for (String[] row : rows) {
         if (row == null || row.length != columns) {
            throw new IllegalArgumentException(name + " layout must be rectangular");
         }
      }
   }

   private static KeyboardLayout load(String name) {
      String path = "assets/l4jaddons/keyboard/layouts/" + name + ".json";
      try (InputStream stream = KeyboardLayout.class.getClassLoader().getResourceAsStream(path)) {
         if (stream == null) {
            throw new IllegalStateException("Missing keyboard layout: " + path);
         }

         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Data data = GSON.fromJson(reader, Data.class);
            return new KeyboardLayout(data.letters, data.symbols, data.accents);
         }
      } catch (IOException | JsonSyntaxException err) {
         throw new IllegalStateException("Failed to load keyboard layout: " + path, err);
      }
   }

   private static final class Data {
      private String[][] letters;
      private String[][] symbols;
      private String[][] accents;
   }
}
