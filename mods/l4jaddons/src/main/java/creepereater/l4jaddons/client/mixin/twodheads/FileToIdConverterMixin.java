package creepereater.l4jaddons.client.mixin.twodheads;

import creepereater.l4jaddons.client.features.twodheads.TwoDHeads;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FileToIdConverter.class)
abstract class FileToIdConverterMixin {
   @Shadow
   @Final
   private String prefix;

   @Shadow
   @Final
   private String extension;

   @Inject(
      method = {"listMatchingResources"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void l4jaddons$filter2dHeadModels(ResourceManager manager, CallbackInfoReturnable<Map<Identifier, Resource>> cir) {
      cir.setReturnValue(TwoDHeads.filter(this.prefix, this.extension, manager, cir.getReturnValue()));
   }
}
