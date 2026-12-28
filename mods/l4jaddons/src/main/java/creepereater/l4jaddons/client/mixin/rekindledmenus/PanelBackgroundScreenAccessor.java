package creepereater.l4jaddons.client.mixin.rekindledmenus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.PanelBackgroundScreen;

@Mixin(PanelBackgroundScreen.class)
public interface PanelBackgroundScreenAccessor {
   @Accessor("panel")
   Panel l4jaddons$panel();
}
