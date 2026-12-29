package net.nostalgica.celeritas.tweaks.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Scoreboard.class)
public abstract class Scoreboard_Scoreboard {
    @Shadow
    @Final
    private Map<String, Map<ScoreObjective, Score>> entitiesScoreObjectives;
    @Unique
    private final Map<ScoreObjective, Map<String, Score>> celeritas$byObjective = new HashMap<>();

    @Inject(method = "getOrCreateScore", at = @At("RETURN"))
    private void celeritas$index(String owner, ScoreObjective objective, CallbackInfoReturnable<Score> cir) {
        this.celeritas$byObjective.computeIfAbsent(objective, missing -> new HashMap<>()).put(owner, cir.getReturnValue());
    }

    @Inject(method = "getSortedScores", at = @At("HEAD"), cancellable = true)
    private void celeritas$useIndex(ScoreObjective objective, CallbackInfoReturnable<Collection<Score>> cir) {
        List<Score> scores = new ArrayList<>();
        Map<String, Score> indexed = this.celeritas$byObjective.get(objective);
        if (indexed != null) {
            for (Iterator<Map.Entry<String, Score>> entries = indexed.entrySet().iterator(); entries.hasNext();) {
                Map.Entry<String, Score> entry = entries.next();
                Map<ScoreObjective, Score> owned = this.entitiesScoreObjectives.get(entry.getKey());
                if (owned != null && owned.get(objective) == entry.getValue()) scores.add(entry.getValue());
                else entries.remove();
            }
        }
        scores.sort(Score.SCORE_COMPARATOR);
        cir.setReturnValue(scores);
    }

    @Inject(method = "removeObjective", at = @At("HEAD"))
    private void celeritas$forget(ScoreObjective objective, CallbackInfo ci) {
        this.celeritas$byObjective.remove(objective);
    }
}
