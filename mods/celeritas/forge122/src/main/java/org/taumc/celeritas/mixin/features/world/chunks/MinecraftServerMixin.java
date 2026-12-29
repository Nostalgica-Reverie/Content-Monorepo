package org.taumc.celeritas.mixin.features.world.chunks;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.taumc.celeritas.impl.world.chunks.AutoSave;

@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;saveAllWorlds(Z)V"))
    private void markAutoSave(MinecraftServer server, boolean silent, Operation<Void> original) {
        AutoSave.running = true;
        try {
            original.call(server, silent);
        } finally {
            AutoSave.running = false;
        }
    }
}
