package creepereater.l4jaddons.client.config;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum ControllerDiagramMode implements ConfigOptionValue {
   XBOX_360("xbox_360"),
   XBOX_ONE("xbox_one"),
   PS3("ps3"),
   PS4("ps4"),
   STEAM_DECK("steam_deck");

   public static final Codec<ControllerDiagramMode> CODEC = StringRepresentable.fromEnum(ControllerDiagramMode::values);
   private final String key;

   private ControllerDiagramMode(String key) {
      this.key = key;
   }

   public String translationPrefix() {
      return "l4jaddons.options.controller_diagram.";
   }

   @Override
   public String getSerializedName() {
      return this.key;
   }

   public static ControllerDiagramMode fromJson(JsonElement element) {
      return ConfigOptionValue.fromJson(element, values());
   }
}
