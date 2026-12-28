package creepereater.l4jaddons.client.features.legacypotions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import wily.legacy.client.screen.CreativeModeScreen;

public final class LegacyPotionCreativeInventory {
   private static final int[] GLOBAL_LEVEL_STEPS = {1, 2, 3};
   private static final Map<String, PotionGroup> GROUPS = new LinkedHashMap<>();
   private static int globalLevelStep;
   private static boolean hasCycled;
   private static long lastCycleAt;

   private LegacyPotionCreativeInventory() {
   }

   public static void resetCreativeSession() {
      GROUPS.clear();
      globalLevelStep = 0;
      hasCycled = false;
      lastCycleAt = 0L;
   }

   public static List<ItemStack> collapsePotionVariants(List<ItemStack> original) {
      List<CollapsedEntry> collapsed = new ArrayList<>();
      Set<String> seenPotionGroups = new HashSet<>();
      for (ItemStack stack : original) {
         String key = groupKey(stack);
         if (key == null) {
            collapsed.add(new CollapsedEntry(null, stack));
            continue;
         }

         PotionGroup group = GROUPS.computeIfAbsent(key, unused -> new PotionGroup());
         group.add(stack);
         if (seenPotionGroups.add(key)) {
            collapsed.add(new CollapsedEntry(key, stack));
         }
      }

      List<ItemStack> result = new ArrayList<>();
      for (CollapsedEntry entry : collapsed) {
         PotionGroup group = entry.key() == null ? null : GROUPS.get(entry.key());
         result.add(group == null ? entry.stack() : group.selected(entry.stack()));
      }
      return result;
   }

   public static boolean cycleAllPotionVariants(List<List<ItemStack>> displayListing, Runnable refillGrid) {
      if (!canCyclePotionVariants()) {
         return false;
      }

      long now = System.currentTimeMillis();
      if (now - lastCycleAt < 180L) {
         return false;
      }

      lastCycleAt = now;
      globalLevelStep = (globalLevelStep + 1) % GLOBAL_LEVEL_STEPS.length;
      hasCycled = true;
      for (Map.Entry<String, PotionGroup> entry : GROUPS.entrySet()) {
         ItemStack selected = entry.getValue().selected(ItemStack.EMPTY);
         replaceInDisplayListings(displayListing, entry.getKey(), selected);
         replaceInGrid(CreativeModeScreen.creativeModeGrid, entry.getKey(), selected);
      }

      refillGrid.run();
      return true;
   }

   public static boolean canCyclePotionVariants() {
      return GROUPS.values().stream().anyMatch(PotionGroup::canCycle);
   }

   private static void replaceInDisplayListings(List<List<ItemStack>> displayListing, String key, ItemStack selected) {
      for (List<ItemStack> list : displayListing) {
         for (int i = 0; i < list.size(); i++) {
            if (key.equals(groupKey(list.get(i)))) {
               list.set(i, selected.copy());
            }
         }
      }
   }

   private static void replaceInGrid(Container grid, String key, ItemStack selected) {
      for (int i = 0; i < grid.getContainerSize(); i++) {
         if (key.equals(groupKey(grid.getItem(i)))) {
            grid.setItem(i, selected.copy());
         }
      }
   }

   private static String groupKey(ItemStack stack) {
      if (!isPotionStack(stack)) {
         return null;
      }

      PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
      Holder<Potion> potion = contents.potion().orElse(null);
      if (!(potion instanceof Holder.Reference<Potion> reference)) {
         return null;
      }

      Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
      Identifier potionId = reference.key().identifier();
      return itemId + "|" + potionId.getNamespace() + ":" + basePotionPath(potionId.getPath());
   }

   private static boolean isPotionStack(ItemStack stack) {
      Item item = stack.getItem();
      return item == Items.POTION || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION || item == Items.TIPPED_ARROW;
   }

   private static String basePotionPath(String path) {
      if (path.startsWith("strong_")) {
         return path.substring("strong_".length());
      }
      if (path.startsWith("long_")) {
         return path.substring("long_".length());
      }
      return path;
   }

   private static int potionLevel(ItemStack stack) {
      PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
      Holder<Potion> potion = contents.potion().orElse(null);
      if (potion instanceof Holder.Reference<Potion> reference) {
         String path = reference.key().identifier().getPath();
         if (path.startsWith("strong_")) {
            return 2;
         }
         if (path.startsWith("long_")) {
            return 3;
         }
         return potion.value().getEffects().isEmpty() ? 0 : 1;
      }
      return 0;
   }

   private record CollapsedEntry(String key, ItemStack stack) {
   }

   private static final class PotionGroup {
      private final List<ItemStack> variants = new ArrayList<>();

      private boolean canCycle() {
         return variants.size() > 1;
      }

      private void add(ItemStack stack) {
         if (variants.stream().anyMatch(variant -> ItemStack.isSameItemSameComponents(variant, stack))) {
            return;
         }

         variants.add(stack.copy());
         variants.sort(Comparator.comparingInt(LegacyPotionCreativeInventory::potionLevel));
      }

      private ItemStack selected(ItemStack representative) {
         if (!hasCycled && !representative.isEmpty()) {
            return representative.copy();
         }

         int targetLevel = GLOBAL_LEVEL_STEPS[globalLevelStep];
         return variants.stream().filter(variant -> potionLevel(variant) == targetLevel).findFirst().orElseGet(() -> closest(targetLevel, representative)).copy();
      }

      private ItemStack closest(int targetLevel, ItemStack representative) {
         ItemStack selected = ItemStack.EMPTY;
         int selectedLevel = Integer.MIN_VALUE;
         for (ItemStack variant : variants) {
            int level = potionLevel(variant);
            if (level <= targetLevel && level > selectedLevel) {
               selected = variant;
               selectedLevel = level;
            }
         }

         if (!selected.isEmpty()) {
            return selected;
         }

         return variants.stream().min(Comparator.comparingInt(LegacyPotionCreativeInventory::potionLevel)).orElse(representative);
      }
   }
}

