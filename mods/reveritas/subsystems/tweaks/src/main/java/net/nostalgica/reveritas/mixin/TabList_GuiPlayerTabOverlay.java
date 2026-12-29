package net.nostalgica.reveritas.mixin;

import com.google.common.collect.Ordering;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiPlayerTabOverlay.class)
public abstract class TabList_GuiPlayerTabOverlay {
    @Unique
    private static final long REVERITAS$SORT_INTERVAL = 250_000_000L;
    @Unique
    private Iterable<NetworkPlayerInfo> reveritas$players;
    @Unique
    private List<NetworkPlayerInfo> reveritas$sorted;
    @Unique
    private long reveritas$lastSort;

    @WrapOperation(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;", remap = false))
    private List<NetworkPlayerInfo> reveritas$reuseSorted(Ordering<NetworkPlayerInfo> ordering, Iterable<NetworkPlayerInfo> players, Operation<List<NetworkPlayerInfo>> original) {
        long now = System.nanoTime();
        if (this.reveritas$sorted == null || players != this.reveritas$players || now - this.reveritas$lastSort >= REVERITAS$SORT_INTERVAL
                || players instanceof Collection && ((Collection<?>) players).size() != this.reveritas$sorted.size()) {
            this.reveritas$sorted = original.call(ordering, players);
            this.reveritas$players = players;
            this.reveritas$lastSort = now;
        }
        return this.reveritas$sorted;
    }

    @Inject(method = "resetFooterHeader", at = @At("HEAD"))
    private void reveritas$forgetPlayers(CallbackInfo ci) {
        this.reveritas$players = null;
        this.reveritas$sorted = null;
    }
}
