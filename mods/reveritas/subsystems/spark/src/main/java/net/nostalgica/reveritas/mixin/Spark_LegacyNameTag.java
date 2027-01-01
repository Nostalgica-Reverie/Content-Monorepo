package net.nostalgica.reveritas.mixin;

import net.nostalgica.reveritas.spark.RecordedTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "wily.legacy.client.LegacyNameTag", remap = false)
public abstract class Spark_LegacyNameTag {
    @Inject(method = "renderBorder", at = @At("HEAD"), require = 0)
    private static void reveritas$startBorder(CallbackInfo ci) {
        RecordedTags.startBorder();
    }

    @Inject(method = "renderBorder", at = @At("RETURN"), require = 0)
    private static void reveritas$finishBorder(CallbackInfo ci) {
        RecordedTags.finishBorder();
    }
}
