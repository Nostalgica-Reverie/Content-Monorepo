package creepereater.l4jaddons.client.features.legacypotions;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import wily.legacy.client.controller.BindingState;
import wily.legacy.client.controller.ControllerBinding;
import wily.legacy.client.controller.LegacyKeyMapping;

public final class LegacyPotionCreativeInput {
   public static final KeyMapping CYCLE_POTION_LEVEL = new KeyMapping("key.l4jaddons.cycle_potion_level", GLFW.GLFW_KEY_V, KeyMapping.Category.CREATIVE);

   private LegacyPotionCreativeInput() {
   }

   public static void init() {
      LegacyKeyMapping keyMapping = LegacyKeyMapping.of(CYCLE_POTION_LEVEL);
      keyMapping.setDefaultBinding(ControllerBinding.LEFT_TRIGGER);
      if (keyMapping.getBinding() == null) {
         keyMapping.setBinding(ControllerBinding.LEFT_TRIGGER);
      }
   }

   public static boolean matches(KeyEvent event) {
      //? if >=1.21.11 {
      return CYCLE_POTION_LEVEL.matches(event);
      //?} else {
      /*return CYCLE_POTION_LEVEL.matches(event.key(), event.scancode());
      *///?}
   }

   public static boolean matches(BindingState state) {
      return state.matches(CYCLE_POTION_LEVEL);
   }
}
