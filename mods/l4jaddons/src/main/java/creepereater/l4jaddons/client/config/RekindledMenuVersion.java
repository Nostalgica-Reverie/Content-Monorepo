package creepereater.l4jaddons.client.config;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum RekindledMenuVersion implements ConfigOptionValue {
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

   public static final Codec<RekindledMenuVersion> CODEC = StringRepresentable.fromEnum(RekindledMenuVersion::values);
   private final String key;

   private RekindledMenuVersion(String key) {
      this.key = key;
   }

   public String translationPrefix() {
      return "l4jaddons.options.rekindled_menu_version.";
   }

   @Override
   public String getSerializedName() {
      return this.key;
   }

   public static RekindledMenuVersion fromJson(JsonElement element) {
      return ConfigOptionValue.fromJson(element, values());
   }
}
