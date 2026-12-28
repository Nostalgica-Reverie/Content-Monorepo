package creepereater.l4jaddons.client.features.xboxachievement;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface XboxAchievementToastAccess {
   int l4jaddons$toastWidth(Font font);

   void l4jaddons$renderXboxToast(GuiGraphicsExtractor graphics, Font font, long time, float visiblePortion);
}
