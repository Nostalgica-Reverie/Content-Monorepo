package creepereater.l4jaddons.client.mixin.neoforge;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import wily.legacy.client.screen.RenderableVList;

@Mixin(RenderableVList.class)
public interface RenderableVListAccessor {
   @Accessor("listHeight")
   void l4jaddons$setListHeight(int height);
}
