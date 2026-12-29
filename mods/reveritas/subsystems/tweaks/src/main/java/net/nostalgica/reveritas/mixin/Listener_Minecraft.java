package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class Listener_Minecraft {
    @Unique
    private static final long REVERITAS$INTERVAL = 10_000_000L;
    @Unique
    private long reveritas$lastListener = System.nanoTime() - REVERITAS$INTERVAL;

    /** Nobody hears the listener move more than a hundred times a second, but every move takes the sound system's lock. */
    @WrapWithCondition(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/audio/SoundHandler;setListener(Lnet/minecraft/entity/Entity;F)V", remap = false))
    private boolean reveritas$limitListener(SoundHandler sounds, Entity listener, float partialTicks) {
        long now = System.nanoTime();
        if (now - this.reveritas$lastListener < REVERITAS$INTERVAL) return false;
        this.reveritas$lastListener = now;
        return true;
    }
}
