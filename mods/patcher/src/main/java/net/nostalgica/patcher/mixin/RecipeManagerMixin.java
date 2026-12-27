//? if <1.21.2 {
/*/^
 * Copyright (c) 2021 Brennan Ward. MIT License: see META-INF/licenses/FastSuite-LICENSE.txt.
 ^/
package net.nostalgica.patcher.mixin;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
//? if <1.21
//import java.util.Set;
import java.util.stream.Stream;

//? if >=1.21
import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
//? if <1.21 {
/^import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
^///?} else {
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
//?}
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.nostalgica.patcher.recipe.CachedRecipeList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RecipeManager.class)
abstract class RecipeManagerMixin {
    //? if >=1.21 {
    @Shadow
    private Multimap<RecipeType<?>, RecipeHolder<?>> byType;

    @Unique
    private final Map<RecipeType<?>, CachedRecipeList<RecipeHolder<?>>> patcher$indexes = new HashMap<>();

    @Unique
    private Multimap<RecipeType<?>, RecipeHolder<?>> patcher$indexed;

    @WrapOperation(
        method = {
            "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;)Ljava/util/List;"
        },
        at = @At(value = "INVOKE", target = "Ljava/util/Collection;stream()Ljava/util/stream/Stream;")
    )
    private Stream<?> patcher$indexedLookup(Collection<?> recipes, Operation<Stream<?>> original, @Local(argsOnly = true) RecipeType<?> type, @Local(argsOnly = true) RecipeInput input) {
        return CachedRecipeList.INDEXED_TYPES.contains(type) ? this.patcher$index(type).candidates(input) : original.call(recipes);
    }

    @Unique
    private CachedRecipeList<RecipeHolder<?>> patcher$index(RecipeType<?> type) {
        synchronized (this.patcher$indexes) {
            if (this.patcher$indexed != this.byType) {
                this.patcher$indexes.clear();
                this.patcher$indexed = this.byType;
            }
            return this.patcher$indexes.computeIfAbsent(type, t -> new CachedRecipeList<>(t, this.byType.get(t), RecipeHolder::value));
        }
    }
    //?} else {
    /^@Shadow
    private Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> recipes;

    @Unique
    private final Map<RecipeType<?>, CachedRecipeList<Map.Entry<ResourceLocation, Recipe<?>>>> patcher$indexes = new HashMap<>();

    @Unique
    private Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> patcher$indexed;

    @WrapOperation(
        method = {
            "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/List;"
        },
        at = @At(value = "INVOKE", target = "Ljava/util/Collection;stream()Ljava/util/stream/Stream;")
    )
    private Stream<?> patcher$indexedLookup(Collection<?> recipes, Operation<Stream<?>> original, @Local(argsOnly = true) RecipeType<?> type, @Local(argsOnly = true) Container input) {
        return CachedRecipeList.INDEXED_TYPES.contains(type) ? this.patcher$index(type).candidates(input).map(Map.Entry::getValue) : original.call(recipes);
    }

    @WrapOperation(
        method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
        at = @At(value = "INVOKE", target = "Ljava/util/Set;stream()Ljava/util/stream/Stream;")
    )
    private Stream<?> patcher$indexedCheck(Set<?> recipes, Operation<Stream<?>> original, @Local(argsOnly = true) RecipeType<?> type, @Local(argsOnly = true) Container input) {
        return CachedRecipeList.INDEXED_TYPES.contains(type) ? this.patcher$index(type).candidates(input) : original.call(recipes);
    }

    @Unique
    private CachedRecipeList<Map.Entry<ResourceLocation, Recipe<?>>> patcher$index(RecipeType<?> type) {
        synchronized (this.patcher$indexes) {
            if (this.patcher$indexed != this.recipes) {
                this.patcher$indexes.clear();
                this.patcher$indexed = this.recipes;
            }
            return this.patcher$indexes.computeIfAbsent(type, t -> new CachedRecipeList<>(t, this.recipes.getOrDefault(t, Map.of()).entrySet(), Map.Entry::getValue));
        }
    }
    ^///?}
}
*///?}
