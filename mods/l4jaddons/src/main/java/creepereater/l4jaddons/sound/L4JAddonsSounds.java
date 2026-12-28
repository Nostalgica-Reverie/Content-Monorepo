package creepereater.l4jaddons.sound;

import creepereater.l4jaddons.L4JAddons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class L4JAddonsSounds {
   //? if <1.21.11
   //public static final java.util.List<SoundEvent> ALL = new java.util.ArrayList<>();
   public static final SoundEvent KEYBOARD_FOCUS = register("keyboard.focus");
   public static final SoundEvent KEYBOARD_SELECT = register("keyboard.select");
   public static final SoundEvent KEYBOARD_BACK = register("keyboard.back");
   public static final SoundEvent KEYBOARD_TOGGLE = register("keyboard.toggle");
   public static final SoundEvent VITA_KEYBOARD_FOCUS = register("keyboard.vita.focus");
   public static final SoundEvent VITA_KEYBOARD_SELECT = register("keyboard.vita.select");
   public static final SoundEvent VITA_KEYBOARD_BACK = register("keyboard.vita.back");
   public static final SoundEvent VITA_KEYBOARD_TOGGLE = register("keyboard.vita.toggle");
   public static final SoundEvent PS3_KEYBOARD_FOCUS = register("keyboard.ps3.focus");
   public static final SoundEvent PS3_KEYBOARD_SELECT = register("keyboard.ps3.select");
   public static final SoundEvent PS3_KEYBOARD_BACK = register("keyboard.ps3.back");
   public static final SoundEvent PS3_KEYBOARD_TOGGLE = register("keyboard.ps3.toggle");
   public static final SoundEvent XBOX360_KEYBOARD_FOCUS = register("keyboard.xbox360.focus");
   public static final SoundEvent XBOX360_KEYBOARD_SELECT = register("keyboard.xbox360.select");
   public static final SoundEvent XBOX360_KEYBOARD_BACK = register("keyboard.xbox360.back");
   public static final SoundEvent XBOX360_KEYBOARD_TOGGLE = register("keyboard.xbox360.toggle");
   public static final SoundEvent ACHIEVEMENT_UNLOCKED = register("achievement.unlocked");
   public static final SoundEvent TROPHY_UNLOCKED = register("trophy.unlocked");

   private L4JAddonsSounds() {
   }

   public static void init() {
   }

   private static SoundEvent register(String path) {
      Identifier id = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, path);
      //? if >=1.21.11 {
      return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
      //?} else {
      /*SoundEvent sound = SoundEvent.createVariableRangeEvent(id);
      ALL.add(sound);
      return sound;
      *///?}
   }
}
