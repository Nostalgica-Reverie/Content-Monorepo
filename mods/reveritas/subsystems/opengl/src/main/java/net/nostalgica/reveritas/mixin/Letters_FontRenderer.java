package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.nostalgica.reveritas.text.SavedLines;
import net.nostalgica.reveritas.text.VulkanLetters;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontRenderer.class)
public abstract class Letters_FontRenderer {
    @Shadow
    protected float posX;
    @Shadow
    protected float posY;
    @Shadow
    private boolean unicodeFlag;
    @Shadow
    private float red;
    @Shadow
    private float blue;
    @Shadow
    private float green;
    @Shadow
    private float alpha;
    @Shadow
    private boolean randomStyle;
    @Shadow
    private boolean boldStyle;
    @Shadow
    private boolean italicStyle;
    @Shadow
    private boolean underlineStyle;
    @Shadow
    private boolean strikethroughStyle;

    @Unique
    @Nullable
    private SavedLines reveritas$lines;
    @Unique
    private boolean reveritas$linesCreated;

    @Shadow(remap = false)
    protected abstract void setColor(float r, float g, float b, float a);

    @Shadow(remap = false)
    protected abstract void bindTexture(ResourceLocation location);

    @Inject(method = "renderStringAtPos", at = @At("HEAD"), cancellable = true)
    private void reveritas$drawSaved(String text, boolean shadow, CallbackInfo ci) {
        if (!this.reveritas$linesCreated) {
            this.reveritas$linesCreated = true;
            this.reveritas$lines = SavedLines.create((FontRenderer) (Object) this);
        }
        if (this.reveritas$lines == null || this.randomStyle || this.boldStyle || this.italicStyle || this.underlineStyle || this.strikethroughStyle) return;
        SavedLines.Line line = this.reveritas$lines.find(text, shadow, this.unicodeFlag, this.posX, this.posY, this.red, this.blue, this.green, this.alpha);
        if (line == null) return;
        if (line.texture != null) this.bindTexture(line.texture);
        line.draw();
        this.setColor(line.endRed, line.endGreen, line.endBlue, line.endAlpha);
        this.posX = line.endX;
        this.boldStyle = line.endBold;
        this.italicStyle = line.endItalic;
        ci.cancel();
    }

    @Inject(method = "renderStringAtPos", at = @At("RETURN"))
    private void reveritas$save(String text, boolean shadow, CallbackInfo ci) {
        SavedLines.finish(this.posX, this.boldStyle, this.italicStyle);
    }

    @Inject(method = "setColor", at = @At("HEAD"), remap = false)
    private void reveritas$color(float r, float g, float b, float a, CallbackInfo ci) {
        SavedLines.color(r, g, b, a);
    }

    @Inject(method = "bindTexture", at = @At("HEAD"), remap = false)
    private void reveritas$texture(ResourceLocation location, CallbackInfo ci) {
        SavedLines.texture(location);
    }

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void reveritas$forget(IResourceManager resources, CallbackInfo ci) {
        if (this.reveritas$lines != null) this.reveritas$lines.clear();
    }

    @WrapWithCondition(method = {"renderDefaultChar", "renderUnicodeChar"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glBegin(I)V"))
    private boolean reveritas$begin(int mode) {
        return !VulkanLetters.begin(mode);
    }

    @WrapWithCondition(method = {"renderDefaultChar", "renderUnicodeChar"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glTexCoord2f(FF)V"))
    private boolean reveritas$texture(float u, float v) {
        return !VulkanLetters.texture(u, v);
    }

    @WrapWithCondition(method = {"renderDefaultChar", "renderUnicodeChar"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glVertex3f(FFF)V"))
    private boolean reveritas$corner(float x, float y, float z) {
        return !VulkanLetters.corner(x, y, z);
    }

    @WrapWithCondition(method = {"renderDefaultChar", "renderUnicodeChar"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;glEnd()V"))
    private boolean reveritas$end() {
        return !VulkanLetters.end();
    }
}
