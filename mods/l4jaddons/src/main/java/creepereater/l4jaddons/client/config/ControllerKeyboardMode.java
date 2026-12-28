package creepereater.l4jaddons.client.config;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum ControllerKeyboardMode implements ConfigOptionValue {
   L4JS("l4js"),
   XBOX_360("xbox_360"),
   PS3("ps3"),
   PS_VITA("ps_vita");

   public static final Codec<ControllerKeyboardMode> CODEC = StringRepresentable.fromEnum(ControllerKeyboardMode::values);
   private final String key;

   private ControllerKeyboardMode(String key) {
      this.key = key;
   }

   public String translationPrefix() {
      return "l4jaddons.options.controller_keyboard.";
   }

   public boolean usesPredictions() {
      return this == PS3 || this == PS_VITA;
   }

   @Override
   public String getSerializedName() {
      return this.key;
   }

   public static ControllerKeyboardMode fromJson(JsonElement element) {
      return ConfigOptionValue.fromJson(element, values());
   }
}
