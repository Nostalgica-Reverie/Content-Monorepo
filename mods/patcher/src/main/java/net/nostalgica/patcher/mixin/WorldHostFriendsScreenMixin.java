//? if <26.1 {
/*package net.nostalgica.patcher.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.legacy.client.screen.compat.WorldHostFriendsScreen;

@Mixin(WorldHostFriendsScreen.class)
abstract class WorldHostFriendsScreenMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "CONSTANT", args = "stringValue=world-host.friends"))
    private static String useLegacyLabel(String key) {
        return "legacy.menu.online";
    }

    @WrapOperation(
        method = "<clinit>",
        at = @At(value = "FIELD", target = "Lio/github/gaming32/worldhost/WorldHostComponents;FRIENDS", remap = false)
    )
    private static Component skipWorldHostTitle(Operation<Component> original) {
        return Component.translatable("legacy.menu.online");
    }

    @Inject(method = "addFriendButtons", at = @At("HEAD"), cancellable = true, remap = false)
    private void skipWorldHostFriends(CallbackInfo ci) {
        ci.cancel();
    }
}
*///?}
