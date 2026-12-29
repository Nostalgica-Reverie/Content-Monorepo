package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.integrated.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IntegratedServer.class)
public abstract class ExitFreeze_IntegratedServer {
    @WrapOperation(method = "initiateShutdown", at = @At(value = "INVOKE", target = "Lcom/google/common/util/concurrent/Futures;getUnchecked(Ljava/util/concurrent/Future;)Ljava/lang/Object;", remap = false))
    private Object reveritas$stopWaiting(Future<?> task, Operation<Object> original) {
        while (!task.isDone()) {
            if (((MinecraftServer) (Object) this).isServerStopped()) return null;
            try {
                task.get(20, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | InterruptedException | ExecutionException ignored) {
            }
        }
        return original.call(task);
    }
}
