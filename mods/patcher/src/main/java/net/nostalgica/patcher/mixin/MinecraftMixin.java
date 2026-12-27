package net.nostalgica.patcher.mixin;

import net.minecraft.client.Minecraft;
//? if >=26.2
//import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.nostalgica.patcher.EssentialBridge;
import net.nostalgica.patcher.Patcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.2 {
/*@Mixin(Gui.class)
*///?} else
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void redirectToEssential(Screen screen, CallbackInfo ci) {
        if (screen == null) {
            return;
        }
        EssentialBridge essential = EssentialBridge.INSTANCE;
        boolean opened = switch (screen.getClass().getName()) {
            case Patcher.STORE_SCREEN_CLASS -> essential.openWardrobe();
            case Patcher.FRIENDS_SCREEN_CLASS -> Minecraft.getInstance().level != null ? essential.openInviteMenu() : essential.openSocialMenu();
            default -> false;
        };
        if (opened) {
            ci.cancel();
        }
    }
}
