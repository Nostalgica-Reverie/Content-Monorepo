package creepereater.l4jaddons.client.mixin.legacycontrols;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.legacycontrols.ControlsScreens;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledMenus;
import creepereater.l4jaddons.config.Tweak;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.legacy.client.screen.HelpAndOptionsScreen;
import wily.legacy.client.screen.RenderableVList;
import wily.legacy.client.screen.RenderableVListScreen;

@Mixin({HelpAndOptionsScreen.class})
abstract class HelpAndOptionsScreenMixin extends RenderableVListScreen {
   protected HelpAndOptionsScreenMixin(Screen parent, Component title, Consumer<RenderableVList> builder) {
      super(parent, title, builder);
   }

   @Inject(
      method = {"<init>"},
      at = {@At("TAIL")},
      require = 0
   )
   private void l4jaddons$replaceMenu(CallbackInfo ci) {
      if (RekindledMenus.active()) {
         RekindledMenus.rebuildHelpAndOptions(this);
         return;
      }

      if (!L4JAddonsConfig.isEnabled(Tweak.LEGACY_CONTROLS) || l4jaddons$rekindledPackHelperPresent()) {
         return;
      }

      if (this.renderableVList.renderables.size() > 2) {
         this.renderableVList
            .renderables
            .set(2, openScreenButton(Component.translatable("controls.title"), () -> ControlsScreens.createLayoutScreen((Screen)this)).build());
      }
   }

   private static boolean l4jaddons$rekindledPackHelperPresent() {
      try {
         Class.forName("creepereater.rekindledpackhelper.RekindledPackHelper");
         return true;
      } catch (ReflectiveOperationException | LinkageError err) {
         return false;
      }
   }
}
