package creepereater.l4jaddons.client.features.xboxachievement;

import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothIconRenderer;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothTextRenderer;
import creepereater.l4jaddons.client.features.toasts.SmoothToastShapes;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import wily.legacy.client.LegacyOptions;

public final class XboxAchievementToast {
   public static final int HEIGHT = 35;
   private static final int MIN_WIDTH = 35;
   private static final int MAX_WIDTH = 320;
   private static final int TEXT_X = 37;
   private static final int TEXT_RIGHT_PADDING = 12;
   private static final int TEXT_SIZE = 11;
   private static final int ICON_CENTER_X = 18;
   private static final int ICON_CENTER_Y = 18;
   private static final int QUADRANT_SIZE = 32;
   private static final int LOGO_SIZE = 26;
   private static final int BADGE_SIZE = 26;
   private static final long FIRST_SWITCH_TIME = 900L;
   private static final long ICON_PHASE_TIME = 2200L;
   private static final long PULSE_TIME = 280L;
   private static final SmoothTextRenderer TEXT = new SmoothTextRenderer();
   private static final SmoothIconRenderer ICONS = new SmoothIconRenderer(16);
   private static final SmoothToastShapes SHAPES = new SmoothToastShapes();
   private static final Component TITLE = Component.translatable("l4jaddons.toast.achievement.unlocked").withStyle(ChatFormatting.BOLD);
   private static final Identifier TROPHY_BADGE = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/xbox360_trophy_badge.png");
   private static final Identifier LOGO = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/xbox360_logo.png");
   private static final Identifier QUADRANTS = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/gui/toasts/xbox360_quadrants.png");

   private XboxAchievementToast() {
   }

   public static int width(Font font, DisplayInfo display) {
      int textWidth = Math.max(TEXT.width(TITLE.getString(), TEXT_SIZE), TEXT.width(body(display), TEXT_SIZE));
      return clamp(TEXT_X + textWidth + TEXT_RIGHT_PADDING, MIN_WIDTH, MAX_WIDTH);
   }

   public static float y(int firstSlotIndex) {
      return (LegacyOptions.getUIMode().isSD() ? 20.0F : 33.0F) + firstSlotIndex * 32.0F;
   }

   public static void render(GuiGraphicsExtractor graphics, Font font, DisplayInfo display, int width, long time, float visiblePortion) {
      float progress = ease(visiblePortion);
      int currentWidth = Math.round(width * progress);
      if (currentWidth <= 0) {
         return;
      }

      graphics.enableScissor(0, 0, currentWidth, HEIGHT);
      SHAPES.capsule(graphics, 0, 0, currentWidth, HEIGHT, 0xB8D8DFDF);
      SHAPES.capsule(graphics, 1, 1, currentWidth - 2, HEIGHT - 2, 0xE01B1D1E);
      drawIcon(graphics, progress, time);
      drawText(graphics, display, width, progress);
      graphics.disableScissor();
   }

   private static void drawIcon(GuiGraphicsExtractor graphics, float progress, long time) {
      float pulse = 1.0F + pulse(time) * 0.12F;
      graphics.pose().pushMatrix();
      graphics.pose().translate(ICON_CENTER_X, ICON_CENTER_Y);
      graphics.pose().scale(pulse, pulse);
      graphics.pose().translate(-ICON_CENTER_X, -ICON_CENTER_Y);
      int quadrantX = ICON_CENTER_X - QUADRANT_SIZE / 2;
      int quadrantY = ICON_CENTER_Y - QUADRANT_SIZE / 2;
      ICONS.draw(graphics, QUADRANTS, quadrantX, quadrantY, QUADRANT_SIZE, QUADRANT_SIZE);
      if (showLogo(progress, time)) {
         int logoX = ICON_CENTER_X - LOGO_SIZE / 2;
         int logoY = ICON_CENTER_Y - LOGO_SIZE / 2;
         ICONS.draw(graphics, LOGO, logoX, logoY, LOGO_SIZE, LOGO_SIZE);
         graphics.pose().popMatrix();
         return;
      }

      int badgeX = ICON_CENTER_X - BADGE_SIZE / 2;
      int badgeY = ICON_CENTER_Y - BADGE_SIZE / 2;
      ICONS.draw(graphics, TROPHY_BADGE, badgeX, badgeY, BADGE_SIZE, BADGE_SIZE);
      graphics.pose().popMatrix();
   }

   private static void drawText(GuiGraphicsExtractor graphics, DisplayInfo display, int width, float progress) {
      int alpha = Math.round(clamp((int)((progress - 0.35F) / 0.25F * 255.0F), 0, 255));
      if (alpha <= 0) {
         return;
      }

      int color = alpha << 24 | 0xFFFFFF;
      int maxWidth = width - TEXT_X - TEXT_RIGHT_PADDING;
      graphics.pose().pushMatrix();
      graphics.pose().translate(TEXT_X, 9.0F);
      TEXT.draw(graphics, TITLE.getString(), 0, 0, color, TEXT_SIZE);
      TEXT.draw(graphics, fit(body(display), maxWidth, TEXT_SIZE), 0, 9, color, TEXT_SIZE);
      graphics.pose().popMatrix();
   }

   private static String body(DisplayInfo display) {
      return score(display) + "G - " + display.getTitle().getString();
   }

   private static int score(DisplayInfo display) {
      AdvancementType type = display.getType();
      if (type == AdvancementType.CHALLENGE) {
         return 30;
      }

      if (type == AdvancementType.GOAL) {
         return 20;
      }

      return 10;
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

   private static int clamp(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }

   private static float ease(float value) {
      float clamped = Math.max(0.0F, Math.min(1.0F, value));
      float inverse = 1.0F - clamped;
      return 1.0F - inverse * inverse * inverse;
   }

   private static boolean showLogo(float progress, long time) {
      if (progress < 1.0F || time < FIRST_SWITCH_TIME) {
         return true;
      }

      long cycle = (time - FIRST_SWITCH_TIME) / ICON_PHASE_TIME;
      return cycle % 2L == 1L;
   }

   private static float pulse(long time) {
      if (time < FIRST_SWITCH_TIME) {
         return 0.0F;
      }

      long phaseTime = (time - FIRST_SWITCH_TIME) % ICON_PHASE_TIME;
      if (phaseTime >= PULSE_TIME) {
         return 0.0F;
      }

      return (float)Math.sin(Math.PI * phaseTime / PULSE_TIME);
   }

}
