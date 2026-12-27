/*
 * Copyright (c) 2021 Brennan Ward. MIT License: see META-INF/licenses/FastSuite-LICENSE.txt.
 */
package net.nostalgica.patcher.recipe;

import java.util.ArrayList;
//? if <1.21.2
//import java.util.Arrays;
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
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
//? if >=1.21.2
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
//? if <1.21
//import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
//? if >=1.21
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SuppressWarnings("deprecation")
public final class CachedRecipeList<E> {
    public static final Set<RecipeType<?>> INDEXED_TYPES = Set.of(RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING);

    private static final Logger LOGGER = LoggerFactory.getLogger("patcher/recipes");
    private static final Map<Class<?>, Boolean> VANILLA_CLASSES = Collections.synchronizedMap(new IdentityHashMap<>());

    private final Object2IntMap<E> order = new Object2IntOpenHashMap<>();
    private final Reference2ObjectMap<Item, List<E>> byPivotItem = new Reference2ObjectOpenHashMap<>();
    private final List<E> alwaysCheck = new ArrayList<>();

    public CachedRecipeList(RecipeType<?> type, Collection<E> recipes, Function<E, Recipe<?>> recipeOf) {
        long start = System.nanoTime();
        for (E holder : recipes) {
            this.order.put(holder, this.order.size());
            Ingredient pivot = selectPivot(recipeOf.apply(holder));
            if (pivot == null) {
                this.alwaysCheck.add(holder);
            } else {
                itemsOf(pivot).forEach(item -> this.byPivotItem.computeIfAbsent(item, k -> new ArrayList<>()).add(holder));
            }
        }
        LOGGER.info("Indexed {} recipes in {} ms: {} indexed, {} always checked",
            BuiltInRegistries.RECIPE_TYPE.getKey(type), (System.nanoTime() - start) / 1_000_000,
            recipes.size() - this.alwaysCheck.size(), this.alwaysCheck.size());
    }

    //? if >=1.21 {
    public Stream<E> candidates(RecipeInput input) {
    //?} else
    //public Stream<E> candidates(Container input) {
        List<E> candidates = new ArrayList<>(this.gatherCandidates(input));
        candidates.sort(Comparator.comparingInt(this.order));
        return this.mergeByOrder(candidates, this.alwaysCheck);
    }

    private Stream<E> mergeByOrder(List<E> a, List<E> b) {
        Iterator<E> merged = new Iterator<>() {
            private int i;
            private int j;

            @Override
            public boolean hasNext() {
                return this.i < a.size() || this.j < b.size();
            }

            @Override
            public E next() {
                if (this.j == b.size() || (this.i < a.size() && order.getInt(a.get(this.i)) <= order.getInt(b.get(this.j)))) {
                    return a.get(this.i++);
                }
                return b.get(this.j++);
            }
        };
        return StreamSupport.stream(Spliterators.spliterator(merged, (long) a.size() + b.size(), Spliterator.ORDERED), false);
    }

    //? if >=1.21 {
    private ObjectOpenHashSet<E> gatherCandidates(RecipeInput input) {
    //?} else
    //private ObjectOpenHashSet<E> gatherCandidates(Container input) {
        ObjectOpenHashSet<E> candidates = new ObjectOpenHashSet<>();
        //? if >=1.21 {
        int size = input.size();
        //?} else
        //int size = input.getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty()) {
                List<E> bucket = this.byPivotItem.get(stack.getItem());
                if (bucket != null) {
                    candidates.addAll(bucket);
                }
            }
        }
        return candidates;
    }

    private static Ingredient selectPivot(Recipe<?> recipe) {
        if (recipe.isSpecial() || !isVanillaClass(recipe.getClass())) {
            return null;
        }
        Ingredient pivot = null;
        long fewest = Long.MAX_VALUE;
        for (Ingredient ingredient : ingredientsOf(recipe)) {
            // Fabric API's custom ingredients subclass Ingredient and may match more than they list.
            if (ingredient.getClass() != Ingredient.class) {
                return null;
            }
            //? if <1.21.2 {
            /*if (ingredient.isEmpty()) {
                continue;
            }
            *///?}
            long count = itemsOf(ingredient).count();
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

    private static List<Ingredient> ingredientsOf(Recipe<?> recipe) {
        //? if >=1.21.2 {
        return recipe.placementInfo().ingredients();
        //?} else
        //return recipe.getIngredients();
    }

    private static Stream<Item> itemsOf(Ingredient ingredient) {
        //? if >=1.21.2 {
        return ingredient.items().map(Holder::value);
        //?} else
        //return Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).distinct();
    }

    private static boolean isVanillaClass(Class<?> type) {
        return VANILLA_CLASSES.computeIfAbsent(type, c -> c.getName().startsWith("net.minecraft."));
    }
}
