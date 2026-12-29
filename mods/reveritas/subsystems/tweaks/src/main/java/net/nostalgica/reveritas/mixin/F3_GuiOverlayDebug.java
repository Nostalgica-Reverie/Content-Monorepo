package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiOverlayDebug;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GuiOverlayDebug.class)
public abstract class F3_GuiOverlayDebug {
    @Unique
    private static final long REVERITAS$INTERVAL = 50_000_000L;
    @Unique
    private List<String> reveritas$left, reveritas$right;
    @Unique
    private long reveritas$leftTime, reveritas$rightTime;

    @WrapMethod(method = "call")
    private List<String> reveritas$reuseLeft(Operation<List<String>> original) {
        long now = System.nanoTime();
        if (this.reveritas$left == null || now - this.reveritas$leftTime >= REVERITAS$INTERVAL) {
            this.reveritas$left = original.call();
            this.reveritas$leftTime = now;
        }
        return new ArrayList<>(this.reveritas$left);
    }

    @WrapMethod(method = "getDebugInfoRight")
    private List<String> reveritas$reuseRight(Operation<List<String>> original) {
        long now = System.nanoTime();
        if (this.reveritas$right == null || now - this.reveritas$rightTime >= REVERITAS$INTERVAL) {
            this.reveritas$right = original.call();
            this.reveritas$rightTime = now;
        }
        return new ArrayList<>(this.reveritas$right);
    }
}
