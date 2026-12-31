package net.nostalgica.reveritas.mixin;

import java.util.List;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentBase;
import net.nostalgica.reveritas.tweaks.SignLine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(TextComponentBase.class)
public abstract class Signs_TextComponentBase implements SignLine {
    @Unique
    private Object reveritas$kept;
    @Unique
    private long reveritas$splitTime;

    @Override
    @SuppressWarnings("unchecked")
    public List<ITextComponent> reveritas$getSplit(long now) {
        return this.reveritas$kept instanceof List && now - this.reveritas$splitTime < KEPT_MILLISECONDS ? (List<ITextComponent>) this.reveritas$kept : null;
    }

    @Override
    public void reveritas$setSplit(List<ITextComponent> split, long now) {
        this.reveritas$kept = split;
        this.reveritas$splitTime = now;
    }

    @Override
    public String reveritas$getFormatted() {
        return this.reveritas$kept instanceof String ? (String) this.reveritas$kept : null;
    }

    @Override
    public void reveritas$setFormatted(String formatted) {
        this.reveritas$kept = formatted;
    }
}
