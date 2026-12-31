package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySignRenderer;
import net.minecraft.util.text.ITextComponent;
import net.nostalgica.reveritas.tweaks.SignLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TileEntitySignRenderer.class)
public abstract class Signs_TileEntitySignRenderer {
    @WrapOperation(method = "render(Lnet/minecraft/tileentity/TileEntitySign;DDDFIF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiUtilRenderComponents;splitText(Lnet/minecraft/util/text/ITextComponent;ILnet/minecraft/client/gui/FontRenderer;ZZ)Ljava/util/List;"))
    private List<ITextComponent> reveritas$splitOnce(ITextComponent text, int width, FontRenderer font, boolean keepSpaces, boolean keepColors, Operation<List<ITextComponent>> original) {
        if (!(text instanceof SignLine)) return original.call(text, width, font, keepSpaces, keepColors);
        SignLine line = (SignLine) text;
        long now = Minecraft.getSystemTime();
        List<ITextComponent> split = line.reveritas$getSplit(now);
        if (split == null) {
            split = original.call(text, width, font, keepSpaces, keepColors);
            line.reveritas$setSplit(split, now);
        }
        return split;
    }

    @WrapOperation(method = "render(Lnet/minecraft/tileentity/TileEntitySign;DDDFIF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/text/ITextComponent;getFormattedText()Ljava/lang/String;"))
    private String reveritas$formatOnce(ITextComponent text, Operation<String> original) {
        if (!(text instanceof SignLine)) return original.call(text);
        SignLine line = (SignLine) text;
        String formatted = line.reveritas$getFormatted();
        if (formatted == null) line.reveritas$setFormatted(formatted = original.call(text));
        return formatted;
    }
}
