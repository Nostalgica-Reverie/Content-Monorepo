package org.taumc.celeritas.mixin.features.legacy;

import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.impl.gui.LegacyVulkanOption;

@Pseudo
@Mixin(targets = "wily.legacy.client.screen.GraphicsScreen", remap = false)
public class LegacyGraphicsScreenMixin {
    @Inject(method = "addOptions", at = @At("TAIL"), remap = false, require = 0)
    private void celeritas$addVulkan(CallbackInfo ci) {
        LegacyVulkanOption.addTo((GuiScreen) (Object) this);
    }
}
