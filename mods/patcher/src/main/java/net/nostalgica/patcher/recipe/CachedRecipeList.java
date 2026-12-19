/*
 * Copyright (c) 2021 Brennan Ward. MIT License: see META-INF/licenses/FastSuite-LICENSE.txt.
 */
package net.nostalgica.patcher.recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A per-type recipe index: a lookup only matches the recipes filed under an item in the input,
 * plus the ones that can't be indexed, instead of every recipe of the type.
 */
@SuppressWarnings("deprecation")
public final class CachedRecipeList<C extends RecipeInput, T extends Recipe<C>> {
    public static final Set<RecipeType<?>> INDEXED_TYPES = Set.of(RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING);

    private static final Logger LOGGER = LoggerFactory.getLogger("patcher/recipes");
    private static final Map<Class<?>, Boolean> SAFE_RECIPE_CLASSES = Collections.synchronizedMap(new IdentityHashMap<>());

    /** Each recipe's position in vanilla's byType order, so results keep that order. */
    private final Object2IntMap<RecipeHolder<T>> order = new Object2IntOpenHashMap<>();
    /** Indexable recipes, filed under every item their most selective ingredient accepts. */
    private final Reference2ObjectMap<Item, List<RecipeHolder<T>>> byPivotItem = new Reference2ObjectOpenHashMap<>();
    /** Recipes that can't be indexed (special, modded classes or custom ingredients): matched on every lookup. */
    private final List<RecipeHolder<T>> alwaysCheck = new ArrayList<>();

    public CachedRecipeList(RecipeType<T> type, Collection<RecipeHolder<T>> recipes) {
        long start = System.nanoTime();
        for (RecipeHolder<T> holder : recipes) {
            this.order.put(holder, this.order.size());
            Ingredient pivot = selectPivot(holder.value());
            if (pivot == null) {
                this.alwaysCheck.add(holder);
            } else {
                pivot.items().forEach(item -> this.byPivotItem.computeIfAbsent(item.value(), k -> new ArrayList<>()).add(holder));
            }
        }
        LOGGER.info("Indexed {} recipes in {} ms: {} indexed, {} always checked",
            BuiltInRegistries.RECIPE_TYPE.getKey(type), (System.nanoTime() - start) / 1_000_000,
            recipes.size() - this.alwaysCheck.size(), this.alwaysCheck.size());
    }

    public Stream<RecipeHolder<T>> getRecipesFor(C input, Level level) {
        List<RecipeHolder<T>> candidates = new ArrayList<>(this.gatherCandidates(input));
        candidates.sort(Comparator.comparingInt(this.order));
        return this.mergeByOrder(candidates, this.alwaysCheck).filter(holder -> holder.value().matches(input, level));
    }

    /** Lazily merges two ordered, disjoint lists, so findFirst stops without matching the rest. */
    private Stream<RecipeHolder<T>> mergeByOrder(List<RecipeHolder<T>> a, List<RecipeHolder<T>> b) {
        Iterator<RecipeHolder<T>> merged = new Iterator<>() {
            private int i;
            private int j;

            @Override
            public boolean hasNext() {
                return this.i < a.size() || this.j < b.size();
            }

            @Override
            public RecipeHolder<T> next() {
                if (this.j == b.size() || (this.i < a.size() && order.getInt(a.get(this.i)) <= order.getInt(b.get(this.j)))) {
                    return a.get(this.i++);
                }
                return b.get(this.j++);
            }
        };
        return StreamSupport.stream(Spliterators.spliterator(merged, (long) a.size() + b.size(), Spliterator.ORDERED), false);
    }

    private ObjectOpenHashSet<RecipeHolder<T>> gatherCandidates(C input) {
        ObjectOpenHashSet<RecipeHolder<T>> candidates = new ObjectOpenHashSet<>();
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty()) {
                List<RecipeHolder<T>> bucket = this.byPivotItem.get(stack.getItem());
                if (bucket != null) {
                    candidates.addAll(bucket);
                }
            }
        }
        return candidates;
    }

    /** The ingredient accepting the fewest items, or null when the recipe can't be indexed. */
    private static Ingredient selectPivot(Recipe<?> recipe) {
        if (recipe.isSpecial() || !isSafeRecipeClass(recipe.getClass())) {
            return null;
        }
        Ingredient pivot = null;
        long fewest = Long.MAX_VALUE;
        for (Ingredient ingredient : recipe.placementInfo().ingredients()) {
            // Fabric API's custom ingredients subclass Ingredient and may match more than items() lists.
            if (ingredient.getClass() != Ingredient.class) {
                return null;
            }
            long count = ingredient.items().count();
            if (count == 0) {
                return null;
            }
            if (count < fewest) {
                fewest = count;
                pivot = ingredient;
            }
        }
        return pivot;
    }

    private static boolean isSafeRecipeClass(Class<?> type) {
        return SAFE_RECIPE_CLASSES.computeIfAbsent(type, c -> c.getName().startsWith("net.minecraft.world.item.crafting."));
    }
}
