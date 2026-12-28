package creepereater.l4jaddons.client.features.ps3trophy;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface Ps3TrophyToastAccess {
   int l4jaddons$ps3ToastWidth();

   void l4jaddons$renderPs3Toast(GuiGraphicsExtractor graphics, float visiblePortion);
}
