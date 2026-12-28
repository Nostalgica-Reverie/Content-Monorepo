package creepereater.l4jaddons.client.features.ps3trophy;

import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothIconRenderer;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothTextRenderer;
import creepereater.l4jaddons.client.features.toasts.SmoothToastShapes;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import wily.factoryapi.base.client.FactoryGuiGraphics;
import wily.legacy.client.LegacyOptions;
import wily.legacy.util.LegacySprites;

public final class Ps3TrophyToast {
   public static final int HEIGHT = 38;
   private static final int MIN_WIDTH = 36;
   private static final int MAX_WIDTH = 312;
   private static final int RIGHT_MARGIN = 30;
   private static final int TEXT_X = 42;
   private static final int TEXT_RIGHT_PADDING = 8;
   private static final int TITLE_SIZE = 9;
   private static final int BODY_SIZE = 9;
   private static final int ICON_SIZE = 28;
   private static final int ICON_X = 14;
   private static final int ICON_Y = 5;
   private static final int GRADE_ICON_SIZE = 8;
   private static final int BODY_TEXT_GAP = 4;
   private static final int TOAST_RADIUS = 3;
   private static final SmoothTextRenderer TEXT = new SmoothTextRenderer();
   private static final SmoothIconRenderer ICONS = new SmoothIconRenderer(16);
   private static final SmoothToastShapes SHAPES = new SmoothToastShapes();
   private static final Component TITLE = Component.translatable("l4jaddons.toast.trophy.earned");
   private static final Identifier BRONZE = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/ps3_trophy_bronze.png");
   private static final Identifier SILVER = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/ps3_trophy_silver.png");
   private static final Identifier GOLD = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/ps3_trophy_gold.png");
   private static final Identifier PLATINUM = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/ps3_trophy_platinum.png");

   private Ps3TrophyToast() {
   }

   public static int width(DisplayInfo display) {
      int bodyWidth = GRADE_ICON_SIZE + BODY_TEXT_GAP + TEXT.width(body(display), BODY_SIZE);
      int textWidth = Math.max(TEXT.width(TITLE.getString(), TITLE_SIZE), bodyWidth);
      return clamp(TEXT_X + textWidth + TEXT_RIGHT_PADDING, MIN_WIDTH, MAX_WIDTH);
   }

   public static float x(int screenWidth, int width, float visiblePortion) {
      float progress = ease(visiblePortion);
      return screenWidth - RIGHT_MARGIN - width + (width + RIGHT_MARGIN) * (1.0F - progress);
   }

   public static float y(int firstSlotIndex) {
      return (LegacyOptions.getUIMode().isSD() ? 12.0F : 30.0F) + firstSlotIndex * 30.0F;
   }

   public static void render(GuiGraphicsExtractor graphics, DisplayInfo display, Identifier advancementId, int width, float visiblePortion) {
      float progress = ease(visiblePortion);
      if (progress <= 0.0F) {
         return;
      }

      Identifier gradeIcon = gradeIcon(advancementId, display);
      SHAPES.roundRect(graphics, 1, 1, width - 2, HEIGHT, TOAST_RADIUS, fade(0xE01C1C1E, progress));
      drawAdvancementIcon(graphics, display);
      drawText(graphics, display, gradeIcon, width, progress);
   }

   private static void drawText(GuiGraphicsExtractor graphics, DisplayInfo display, Identifier gradeIcon, int width, float progress) {
      int alpha = Math.round(clamp((progress - 0.25F) / 0.25F, 0.0F, 1.0F) * 255.0F);
      if (alpha <= 0) {
         return;
      }

      int color = alpha << 24 | 0xFFFFFF;
      int bodyColor = alpha << 24 | 0xD8D8D8;
      int maxWidth = width - TEXT_X - TEXT_RIGHT_PADDING;
      graphics.pose().pushMatrix();
      graphics.pose().translate(TEXT_X, 6.0F);
      TEXT.draw(graphics, TITLE.getString(), 0, 6, color, TITLE_SIZE);
      ICONS.draw(graphics, gradeIcon, 0, 15, GRADE_ICON_SIZE, GRADE_ICON_SIZE);
      TEXT.draw(graphics, fit(body(display), maxWidth - GRADE_ICON_SIZE - BODY_TEXT_GAP, BODY_SIZE), GRADE_ICON_SIZE + BODY_TEXT_GAP, 16, bodyColor, BODY_SIZE);
      graphics.pose().popMatrix();
   }

   private static void drawAdvancementIcon(GuiGraphicsExtractor graphics, DisplayInfo display) {
      ItemStack icon = display.getIcon().create();
      FactoryGuiGraphics.of(graphics).blitSprite(LegacySprites.SMALL_PANEL, ICON_X - 6, ICON_Y + 1, ICON_SIZE, ICON_SIZE);
      graphics.item(icon, ICON_X, ICON_Y + 7);
   }

   private static Identifier gradeIcon(Identifier advancementId, DisplayInfo display) {
      int roll = Math.floorMod(seed(advancementId, display), 100);
      if (roll < 2) {
         return PLATINUM;
      }

      if (roll < 10) {
         return GOLD;
      }

      if (roll < 30) {
         return SILVER;
      }

      return BRONZE;
   }

   private static int seed(Identifier advancementId, DisplayInfo display) {
      if (advancementId != null) {
         return advancementId.toString().hashCode();
      }

      return body(display).hashCode();
   }

   private static String body(DisplayInfo display) {
      return display.getTitle().getString();
   }

   private static String fit(String text, int maxWidth, int size) {
      if (TEXT.width(text, size) <= maxWidth) {
         return text;
      }

      String ellipsis = "...";
      String value = text;
      while (!value.isEmpty() && TEXT.width(value + ellipsis, size) > maxWidth) {
         int end = value.offsetByCodePoints(value.length(), -1);
         value = value.substring(0, end);
      }
      return value + ellipsis;
   }

   private static int fade(int color, float progress) {
      int alpha = Math.round((color >>> 24 & 0xFF) * clamp(progress, 0.0F, 1.0F));
      return alpha << 24 | color & 0xFFFFFF;
   }

   private static int clamp(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }

   private static float clamp(float value, float min, float max) {
      return Math.max(min, Math.min(max, value));
   }

   private static float ease(float value) {
      float clamped = clamp(value, 0.0F, 1.0F);
      float inverse = 1.0F - clamped;
      return 1.0F - inverse * inverse * inverse;
   }
}
