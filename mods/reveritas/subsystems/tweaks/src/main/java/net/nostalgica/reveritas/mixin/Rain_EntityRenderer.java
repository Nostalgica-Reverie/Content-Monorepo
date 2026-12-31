package net.nostalgica.reveritas.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.nostalgica.reveritas.tweaks.Weather;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.taumc.celeritas.CeleritasVintage;

@Mixin(EntityRenderer.class)
public abstract class Rain_EntityRenderer {
    @Shadow
    @Final
    private Minecraft mc;
    @Shadow
    private int rendererUpdateCount;
    @Shadow
    @Final
    private float[] rainXCoords;
    @Shadow
    @Final
    private float[] rainYCoords;

    @Shadow
    public abstract void enableLightmap();

    @Shadow
    public abstract void disableLightmap();

    @Inject(method = "renderRainSnow", at = @At("HEAD"), cancellable = true)
    private void reveritas$drawWeather(float partialTicks, CallbackInfo ci) {
        if (this.mc.world.provider.getWeatherRenderer() != null) return;
        ci.cancel();
        float strength = this.mc.world.getRainStrength(partialTicks);
        if (strength <= 0) return;
        boolean fancy = CeleritasVintage.options().quality.weatherQuality.isFancy(this.mc.gameSettings.fancyGraphics);
        this.enableLightmap();
        Weather.draw(this.mc.getRenderViewEntity(), strength, partialTicks, this.rendererUpdateCount, fancy, this.rainXCoords, this.rainYCoords);
        this.disableLightmap();
    }
}
