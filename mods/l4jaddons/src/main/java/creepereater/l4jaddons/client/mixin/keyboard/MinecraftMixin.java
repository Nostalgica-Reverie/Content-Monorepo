package creepereater.l4jaddons.client.mixin.keyboard;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.ps3keyboard.Ps3KeyboardScreen;
import creepereater.l4jaddons.client.features.vitakeyboard.VitaKeyboardScreen;
import creepereater.l4jaddons.client.features.xbox360keyboard.Xbox360KeyboardScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import wily.legacy.client.screen.KeyboardScreen;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
   @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
   private Screen l4jaddons$swapKeyboard(Screen screen) {
      if (!(screen instanceof KeyboardScreen keyboard)) {
         return screen;
      }

      Screen parent = ((Minecraft)(Object)this).screen;
      KeyboardScreenAccessor accessor = (KeyboardScreenAccessor)keyboard;
      return switch (L4JAddonsConfig.controllerKeyboard()) {
         case XBOX_360 -> Xbox360KeyboardScreen.create(parent, accessor.l4jaddons$getListenerSupplier());
         case PS3 -> Ps3KeyboardScreen.create(parent, accessor.l4jaddons$getListenerSupplier());
         case PS_VITA -> VitaKeyboardScreen.create(parent, accessor.l4jaddons$getListenerSupplier());
         case L4JS -> screen;
      };
   }
}
