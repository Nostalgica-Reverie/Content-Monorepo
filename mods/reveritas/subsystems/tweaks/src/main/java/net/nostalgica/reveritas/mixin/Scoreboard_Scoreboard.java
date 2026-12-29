package net.nostalgica.reveritas.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
    private final Map<ScoreObjective, Map<String, Score>> reveritas$byObjective = new HashMap<>();

    @Inject(method = "getOrCreateScore", at = @At("RETURN"))
    private void reveritas$index(String owner, ScoreObjective objective, CallbackInfoReturnable<Score> cir) {
        this.reveritas$byObjective.computeIfAbsent(objective, missing -> new HashMap<>()).put(owner, cir.getReturnValue());
    }

    @Inject(method = "getSortedScores", at = @At("HEAD"), cancellable = true)
    private void reveritas$useIndex(ScoreObjective objective, CallbackInfoReturnable<Collection<Score>> cir) {
        List<Score> scores = new ArrayList<>();
        Map<String, Score> indexed = this.reveritas$byObjective.get(objective);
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

    @Inject(method = "removeObjectiveFromEntity", at = @At("HEAD"))
    private void reveritas$forgetScore(String owner, ScoreObjective objective, CallbackInfo ci) {
        Map<ScoreObjective, Score> owned = this.entitiesScoreObjectives.get(owner);
        if (owned == null) return;
        for (ScoreObjective removed : objective == null ? owned.keySet() : Collections.singleton(objective)) {
            Map<String, Score> indexed = this.reveritas$byObjective.get(removed);
            if (indexed != null) indexed.remove(owner);
        }
    }

    @Inject(method = "removeObjective", at = @At("HEAD"))
    private void reveritas$forget(ScoreObjective objective, CallbackInfo ci) {
        this.reveritas$byObjective.remove(objective);
    }
}
