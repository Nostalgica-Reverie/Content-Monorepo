//? if >=1.21.2 {
/*
 * Copyright (c) 2021 Brennan Ward. MIT License: see META-INF/licenses/FastSuite-LICENSE.txt.
 */
package net.nostalgica.patcher.mixin;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.nostalgica.patcher.recipe.CachedRecipeList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeMap.class)
abstract class RecipeMapMixin {
    @Unique
    private final Map<RecipeType<?>, CachedRecipeList<?>> patcher$indexes = new HashMap<>();

    @Shadow
    public abstract <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> byType(RecipeType<T> type);

    @Inject(method = "getRecipesFor", at = @At("HEAD"), cancellable = true)
    private <I extends RecipeInput, T extends Recipe<I>> void patcher$indexedLookup(RecipeType<T> type, I input, Level level, CallbackInfoReturnable<Stream<RecipeHolder<T>>> cir) {
        if (!input.isEmpty() && CachedRecipeList.INDEXED_TYPES.contains(type)) {
            cir.setReturnValue(this.patcher$index(type).candidates(input).filter(holder -> holder.value().matches(input, level)));
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private <I extends RecipeInput, T extends Recipe<I>> CachedRecipeList<RecipeHolder<T>> patcher$index(RecipeType<T> type) {
        synchronized (this.patcher$indexes) {
            return (CachedRecipeList<RecipeHolder<T>>) this.patcher$indexes.computeIfAbsent(type, t -> new CachedRecipeList<>(type, this.byType(type), RecipeHolder::value));
        }
    }
}
//?}
