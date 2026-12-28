package creepereater.l4jaddons.client.mixin.legacypotions;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.legacypotions.LegacyPotionCreativeInput;
import creepereater.l4jaddons.client.features.legacypotions.LegacyPotionCreativeInventory;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import wily.legacy.client.controller.BindingState;
import wily.legacy.client.screen.ControlTooltip;
import wily.legacy.client.screen.CreativeModeScreen;
import wily.legacy.client.screen.TabList;

@Mixin(CreativeModeScreen.class)
abstract class CreativeModeScreenMixin extends AbstractContainerScreen<CreativeModeScreen.CreativeModeMenu> {
   private static final String BREWING_TAB = "legacy.container.tab.brewing";

   @Shadow
   @Final
   protected List<List<ItemStack>> displayListing;

   @Shadow
   @Final
   protected EditBox searchBox;

   @Shadow
   @Final
   protected TabList tabList;

   private CreativeModeScreenMixin(CreativeModeScreen.CreativeModeMenu menu, Inventory inventory, Component title) {
      super(menu, inventory, title);
   }

   @Shadow
   public abstract void fillCreativeGrid();

   @Inject(
      method = "<init>",
      at = @At("RETURN")
   )
   private void l4jaddons$collapsePotionVariants(Player player, CallbackInfo ci) {
      if (!L4JAddonsConfig.legacyPotionCreativeStorage()) {
         return;
      }

      LegacyPotionCreativeInventory.resetCreativeSession();
      for (int i = 0; i < displayListing.size(); i++) {
         displayListing.set(i, LegacyPotionCreativeInventory.collapsePotionVariants(displayListing.get(i)));
      }
   }

   @Inject(
      method = "getItemsSearchResult",
      at = @At("RETURN"),
      cancellable = true
   )
   private static void l4jaddons$collapsePotionSearchResults(Minecraft minecraft, String value, CallbackInfoReturnable<List<ItemStack>> cir) {
      if (L4JAddonsConfig.legacyPotionCreativeStorage()) {
         cir.setReturnValue(LegacyPotionCreativeInventory.collapsePotionVariants(cir.getReturnValue()));
      }
   }

   @Inject(
      method = "addControlTooltips",
      at = @At("TAIL")
   )
   private void l4jaddons$addPotionCycleTooltip(ControlTooltip.Renderer renderer, CallbackInfo ci) {
      if (L4JAddonsConfig.legacyPotionCreativeStorage() && LegacyPotionCreativeInventory.canCyclePotionVariants() && this.l4jaddons$isBrewingTab()) {
         renderer.add(LegacyPotionCreativeInput.CYCLE_POTION_LEVEL, () -> Component.translatable("key.l4jaddons.cycle_potion_level"));
      }
   }

   @Inject(
      method = "keyPressed",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$cyclePotionVariantByKey(
      //? if >=1.21.11 {
      KeyEvent event,
      //?} else {
      /*int key, int scancode, int modifiers,
      *///?}
      CallbackInfoReturnable<Boolean> cir
   ) {
      //? if <1.21.11
      //KeyEvent event = new KeyEvent(key, scancode, modifiers);
      if (!L4JAddonsConfig.legacyPotionCreativeStorage() || this.searchBox.isFocused() || !this.l4jaddons$isBrewingTab() || !LegacyPotionCreativeInput.matches(event)) {
         return;
      }

      if (this.l4jaddons$cyclePotionVariants()) {
         cir.setReturnValue(true);
      }
   }

   @Inject(
      method = "bindingStateTick",
      at = @At("HEAD"),
      cancellable = true
   )
   private void l4jaddons$cyclePotionVariantByController(BindingState state, CallbackInfo ci) {
      if (!L4JAddonsConfig.legacyPotionCreativeStorage() || !this.l4jaddons$isBrewingTab() || !LegacyPotionCreativeInput.matches(state) || !state.justPressed) {
         return;
      }

      if (this.l4jaddons$cyclePotionVariants()) {
         state.block();
         ci.cancel();
      }
   }

   private boolean l4jaddons$cyclePotionVariants() {
      return LegacyPotionCreativeInventory.cycleAllPotionVariants(displayListing, this::fillCreativeGrid);
   }

   private boolean l4jaddons$isBrewingTab() {
      return tabList.selected != null
         && tabList.selected.getMessage().getContents() instanceof TranslatableContents contents
         && BREWING_TAB.equals(contents.getKey());
   }
}
