package creepereater.l4jaddons.client.features.sharedkeyboard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.11
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import wily.factoryapi.FactoryAPI;

public final class SmoothTextRenderer {
   private static final Identifier DEFAULT_FONT = FactoryAPI.createLocation("l4jaddons", "selawik");
   private static final int BASE_SIZE = 16;
   private final Minecraft minecraft = Minecraft.getInstance();
   private final Style style;
   private final int topOffset;

   public SmoothTextRenderer() {
      this(DEFAULT_FONT);
   }

   public SmoothTextRenderer(Identifier font) {
      //? if >=1.21.11 {
      this.style = Style.EMPTY.withFont(new FontDescription.Resource(font));
      //?} else {
      /*this.style = Style.EMPTY.withFont(font);
      *///?}
      this.topOffset = defaultTopOffset(font);
   }

   public void draw(GuiGraphicsExtractor graphics, String text, int x, int y, int color, int size) {
      if (text.isEmpty()) {
         return;
      }

      graphics.pose().pushMatrix();
      graphics.pose().translate(x, y + this.topOffset(size));
      float scale = this.scale(size);
      graphics.pose().scale(scale, scale);
      graphics.text(this.minecraft.font, this.sequence(text), 0, 0, color, false);
      graphics.pose().popMatrix();
   }

   public void drawStable(GuiGraphicsExtractor graphics, String text, int x, int y, int color, int size) {
      int index = 0;
      int advance = 0;

      while (index < text.length()) {
         int next = text.offsetByCodePoints(index, 1);
         String value = text.substring(index, next);
         this.draw(graphics, value, x + this.scaled(advance, size), y, color, size);
         advance += this.baseWidth(value);
         index = next;
      }
   }

   public int width(String text, int size) {
      return this.scaled(this.baseWidth(text), size);
   }

   public int advance(String text, int size) {
      return this.width(text, size);
   }

   public int stableAdvance(String text, int size) {
      int index = 0;
      int advance = 0;

      while (index < text.length()) {
         int next = text.offsetByCodePoints(index, 1);
         advance += this.baseWidth(text.substring(index, next));
         index = next;
      }

      return this.scaled(advance, size);
   }

   public int height(String text, int size) {
      return Math.max(1, size);
   }

   private int baseWidth(String text) {
      return text.isEmpty() ? 0 : this.minecraft.font.width(this.sequence(text));
   }

   private FormattedCharSequence sequence(String text) {
      return FormattedCharSequence.forward(text, this.style);
   }

   private float scale(int size) {
      return Math.max(1, size) / (float)BASE_SIZE;
   }

   private int scaled(int value, int size) {
      return Math.max(0, Math.round(value * this.scale(size)));
   }

   private int topOffset(int size) {
      return Math.round(this.topOffset * this.scale(size));
   }

   private static int defaultTopOffset(Identifier fontId) {
      return fontId.getPath().contains("ps3_rodin") ? 6 : 4;
   }
}
