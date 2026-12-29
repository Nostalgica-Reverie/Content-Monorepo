package net.nostalgica.celeritas.tweaks.mixin;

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
    private static final long CELERITAS$SORT_INTERVAL = 250_000_000L;
    @Unique
    private Iterable<NetworkPlayerInfo> celeritas$players;
    @Unique
    private List<NetworkPlayerInfo> celeritas$sorted;
    @Unique
    private long celeritas$lastSort;

    @WrapOperation(method = "renderPlayerlist", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;", remap = false))
    private List<NetworkPlayerInfo> celeritas$reuseSorted(Ordering<NetworkPlayerInfo> ordering, Iterable<NetworkPlayerInfo> players, Operation<List<NetworkPlayerInfo>> original) {
        long now = System.nanoTime();
        if (this.celeritas$sorted == null || players != this.celeritas$players || now - this.celeritas$lastSort >= CELERITAS$SORT_INTERVAL
                || players instanceof Collection && ((Collection<?>) players).size() != this.celeritas$sorted.size()) {
            this.celeritas$sorted = original.call(ordering, players);
            this.celeritas$players = players;
            this.celeritas$lastSort = now;
        }
        return this.celeritas$sorted;
    }

    @Inject(method = "resetFooterHeader", at = @At("HEAD"))
    private void celeritas$forgetPlayers(CallbackInfo ci) {
        this.celeritas$players = null;
        this.celeritas$sorted = null;
    }
}
