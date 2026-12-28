package creepereater.l4jaddons.client.config;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum LegacyUiProfile implements ConfigOptionValue {
   L4J("l4j"),
   TU0("tu0"),
   TU1("tu1"),
   TU2("tu2"),
   TU3("tu3"),
   TU4("tu4"),
   TU5("tu5"),
   TU6("tu6"),
   TU7("tu7"),
   TU8("tu8"),
   TU9("tu9");

   public static final Codec<LegacyUiProfile> CODEC = StringRepresentable.fromEnum(LegacyUiProfile::values);
   private final String key;

   private LegacyUiProfile(String key) {
      this.key = key;
   }

   public String translationPrefix() {
      return "l4jaddons.options.legacy_ui_profile.";
   }

   @Override
   public String getSerializedName() {
      return this.key;
   }

   public static LegacyUiProfile fromJson(JsonElement element) {
      return ConfigOptionValue.fromJson(element, values());
   }

   public RekindledMenuVersion rekindledVersion() {
      return switch (this) {
         case TU0 -> RekindledMenuVersion.TU0;
         case TU1 -> RekindledMenuVersion.TU1;
         case TU2 -> RekindledMenuVersion.TU2;
         case TU3 -> RekindledMenuVersion.TU3;
         case TU4 -> RekindledMenuVersion.TU4;
         case TU5 -> RekindledMenuVersion.TU5;
         case TU6 -> RekindledMenuVersion.TU6;
         case TU7 -> RekindledMenuVersion.TU7;
         case TU8 -> RekindledMenuVersion.TU8;
         case TU9 -> RekindledMenuVersion.TU9;
         default -> null;
      };
   }
}
