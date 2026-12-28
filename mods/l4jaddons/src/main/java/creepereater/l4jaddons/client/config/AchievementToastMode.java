package creepereater.l4jaddons.client.config;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum AchievementToastMode implements ConfigOptionValue {
   L4J("l4j"),
   XBOX_360("xbox_360"),
   PS3("ps3");

   public static final Codec<AchievementToastMode> CODEC = StringRepresentable.fromEnum(AchievementToastMode::values);
   private final String key;

   private AchievementToastMode(String key) {
      this.key = key;
   }

   public String translationPrefix() {
      return "l4jaddons.options.achievement_toast.";
   }

   @Override
   public String getSerializedName() {
      return this.key;
   }

   public static AchievementToastMode fromJson(JsonElement element) {
      return ConfigOptionValue.fromJson(element, values());
   }
}
