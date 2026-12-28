package creepereater.l4jaddons.client.features.ps3keyboard;

import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardFrame;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardInput;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardLayout;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPage;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPredictor;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPromptResolver;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardRect;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSoundSet;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSlot;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardTransition;
import creepereater.l4jaddons.client.features.sharedkeyboard.PredictiveKeyboardScreen;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothTextRenderer;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import wily.factoryapi.FactoryAPI;

abstract class Ps3KeyboardSkin extends PredictiveKeyboardScreen<Ps3KeyboardKey> {
   protected static final int DARK_TEXT = 0xFF000000;
   protected static final long OPEN_DURATION = 220L;
   protected static final long CLOSE_DURATION = 170L;
   protected static final Identifier PS3_FONT = id("ps3_rodin");
   protected static final Identifier OSK_ICON = id("textures/gui/keyboard/ps3/osk_icon.png");
   protected static final Identifier KEY_WHITE = id("textures/gui/keyboard/ps3/key_white.png");
   protected static final Identifier KEY_WIDE_BLUE = id("textures/gui/keyboard/ps3/key_wide_blue.png");
   protected static final Identifier KEY_SMALL_BLUE = id("textures/gui/keyboard/ps3/key_small_blue.png");
   protected static final Identifier KEY_WIDE_GRAY = id("textures/gui/keyboard/ps3/key_wide_gray.png");
   protected static final Identifier KEY_YELLOW = id("textures/gui/keyboard/ps3/key_yellow.png");
   protected static final Identifier KEY_WIDE_GREEN = id("textures/gui/keyboard/ps3/key_wide_green.png");
   protected static final Identifier KEY_MINT = id("textures/gui/keyboard/ps3/key_mint.png");
   protected static final Identifier KEY_FOCUS_SHORT = id("textures/gui/keyboard/ps3/key_focus_short.png");
   protected static final Identifier KEY_FOCUS_LONG = id("textures/gui/keyboard/ps3/key_focus_long.png");
   protected static final Identifier NAV_ARROW = id("textures/gui/keyboard/ps3/nav_arrow.png");
   protected static final Identifier LABEL_L1 = id("textures/gui/keyboard/ps3/label_l1.png");
   protected static final Identifier LABEL_L2 = id("textures/gui/keyboard/ps3/label_l2.png");
   protected static final Identifier LABEL_R1 = id("textures/gui/keyboard/ps3/label_r1.png");
   protected static final Identifier LABEL_R2 = id("textures/gui/keyboard/ps3/label_r2.png");
   protected static final Identifier LABEL_SELECT = id("textures/gui/keyboard/ps3/label_select.png");
   protected static final Identifier LABEL_SQUARE = id("textures/gui/keyboard/ps3/label_square.png");
   protected static final Identifier LABEL_CIRCLE = id("textures/gui/keyboard/ps3/label_circle.png");
   protected static final Identifier LABEL_START = id("textures/gui/keyboard/ps3/label_start.png");
   protected static final Identifier LABEL_TRIANGLE = id("textures/gui/keyboard/ps3/label_triangle.png");
   protected static final Identifier PREDICTION_FOOTER = id("textures/gui/keyboard/ps3/prediction_footer.png");
   protected static final Identifier PANEL_TOP_LEFT = id("textures/gui/keyboard/ps3/panel_top_left.png");
   protected static final Identifier PANEL_TOP_MID = id("textures/gui/keyboard/ps3/panel_top_fill.png");
   protected static final Identifier PANEL_TOP_RIGHT = id("textures/gui/keyboard/ps3/panel_top_right.png");
   protected static final Identifier PANEL_MID_LEFT = id("textures/gui/keyboard/ps3/panel_body_left.png");
   protected static final Identifier PANEL_MID_LEFT_FILL = id("textures/gui/keyboard/ps3/panel_body_left_fill.png");
   protected static final Identifier PANEL_MID_RIGHT_FILL = id("textures/gui/keyboard/ps3/panel_body_right_fill.png");
   protected static final Identifier PANEL_MID_RIGHT = id("textures/gui/keyboard/ps3/panel_body_right.png");
   protected static final Identifier PANEL_BOTTOM_LEFT = id("textures/gui/keyboard/ps3/panel_bottom_left.png");
   protected static final Identifier PANEL_BOTTOM_MID = id("textures/gui/keyboard/ps3/panel_bottom_fill.png");
   protected static final Identifier PANEL_BOTTOM_RIGHT = id("textures/gui/keyboard/ps3/panel_bottom_right.png");
   protected static final Identifier PREDICTION_TOP_LEFT = id("textures/gui/keyboard/ps3/prediction_top_left.png");
   protected static final Identifier PREDICTION_TOP_FILL = id("textures/gui/keyboard/ps3/prediction_top_fill.png");
   protected static final Identifier PREDICTION_TOP_RIGHT = id("textures/gui/keyboard/ps3/prediction_top_right.png");
   protected static final Identifier PREDICTION_BODY_LEFT = id("textures/gui/keyboard/ps3/prediction_body_left.png");
   protected static final Identifier PREDICTION_BODY_FILL = id("textures/gui/keyboard/ps3/prediction_body_fill.png");
   protected static final Identifier PREDICTION_BODY_RIGHT = id("textures/gui/keyboard/ps3/prediction_body_right.png");
   protected static final Identifier PREDICTION_BOTTOM_LEFT = id("textures/gui/keyboard/ps3/prediction_bottom_left.png");
   protected static final Identifier PREDICTION_BOTTOM_FILL = id("textures/gui/keyboard/ps3/prediction_bottom_fill.png");
   protected static final Identifier PREDICTION_BOTTOM_RIGHT = id("textures/gui/keyboard/ps3/prediction_bottom_right.png");
   protected static final double BASE_WIDTH = 1280.0;
   protected static final double BASE_HEIGHT = 720.0;
   protected static final double MODAL_X = 255.0;
   protected static final double LABEL_Y = 110.0;
   protected static final double FIELD_X = 258.0;
   protected static final double FIELD_Y = 142.0;
   protected static final double PANEL_Y = 188.0;
   protected static final double CONTROL_RIGHT = 1000.0;
   protected static final double PANEL_RIGHT_PAD = 13.0;
   protected static final double PANEL_RIGHT = CONTROL_RIGHT + PANEL_RIGHT_PAD;
   protected static final double PANEL_WIDTH = PANEL_RIGHT - MODAL_X;
   protected static final double FIELD_RIGHT = CONTROL_RIGHT;
   protected static final double FIELD_WIDTH = FIELD_RIGHT - FIELD_X;
   protected static final double PANEL_TOP_HEIGHT = 15.0;
   protected static final double PANEL_BODY_HEIGHT = 260.0;
   protected static final double PANEL_BOTTOM_HEIGHT = 62.0;
   protected static final double PANEL_HEIGHT = PANEL_TOP_HEIGHT + PANEL_BODY_HEIGHT + PANEL_BOTTOM_HEIGHT;
   protected static final double FIELD_HEIGHT = 44.0;
   protected static final double GRID_X = 258.0;
   protected static final double GRID_Y = 198.0;
   protected static final double KEY_WIDTH = 56.0;
   protected static final double KEY_HEIGHT = 34.0;
   protected static final double KEY_GAP_X = 2.0;
   protected static final double KEY_GAP_Y = 9.0;
   protected static final double KEY_STEP_X = KEY_WIDTH + KEY_GAP_X;
   protected static final double KEY_STEP_Y = KEY_HEIGHT + KEY_GAP_Y;
   protected static final double DOUBLE_KEY_WIDTH = KEY_WIDTH * 2.0 + KEY_GAP_X;
   protected static final double GRID_DOT_SIZE = 3.0;
   protected static final double GRID_DOT_STEP = 8.0;
   protected static final double UTIL_Y = GRID_Y + KEY_STEP_Y * 4.0;
   protected static final double UTIL_HEIGHT = KEY_HEIGHT;
   protected static final double NAV_Y = GRID_Y + KEY_STEP_Y * 5.0;
   protected static final double NAV_SIZE = KEY_WIDTH;
   protected static final double NAV_HEIGHT = KEY_HEIGHT;
   protected static final double PREDICTION_GAP = 10.0;
   protected static final double PREDICTION_X = GRID_X + KEY_STEP_X * 8.0 + DOUBLE_KEY_WIDTH + PREDICTION_GAP;
   protected static final double FOOTER_RIGHT = CONTROL_RIGHT;
   protected static final double FOOTER_X = PREDICTION_X;
   protected static final double FOOTER_WIDTH = FOOTER_RIGHT - FOOTER_X;
   protected static final double PREDICTION_WIDTH = FOOTER_WIDTH;
   protected static final double PREDICTION_HEIGHT = 212.0;
   protected static final double PREDICTION_Y = 201.0;
   protected static final double BACKDROP_TOP_LINE_Y = 82.0;
   protected static final double BACKDROP_BOTTOM_LINE_Y = 569.0;
   protected static final double HINT_EDIT_CENTER_X = 538.0;
   protected static final double HINT_BACK_CENTER_X = 742.0;
   protected static final double HINTS_Y = 587.0;
   protected static final int PREDICTION_FOOTER_WIDTH = 62;
   protected static final int PREDICTION_FOOTER_HEIGHT = 30;
   protected static final KeyboardLayout KEY_LAYOUT = KeyboardLayout.PS3;
   protected static final KeyboardSoundSet SOUNDS = new KeyboardSoundSet(
      L4JAddonsSounds.PS3_KEYBOARD_FOCUS,
      L4JAddonsSounds.PS3_KEYBOARD_SELECT,
      L4JAddonsSounds.PS3_KEYBOARD_BACK,
      L4JAddonsSounds.PS3_KEYBOARD_TOGGLE
   );
   protected static final int MAIN_ROWS = KEY_LAYOUT.rows();
   protected static final int MAIN_COLS = KEY_LAYOUT.columns();

   protected Ps3KeyboardSkin(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      super(parent, listenerSupplier, KeyboardLayout.PS3, new SmoothTextRenderer(PS3_FONT), SOUNDS, OPEN_DURATION, CLOSE_DURATION, BASE_WIDTH, BASE_HEIGHT);
   }

   private static Identifier id(String path) {
      return FactoryAPI.createLocation("l4jaddons", path);
   }

   protected abstract void normalizeSelection();

   protected void buildSlots() {
      for (int row = 0; row < MAIN_ROWS; row++) {
         for (int col = 0; col < MAIN_COLS; col++) {
            double x = GRID_X + col * KEY_STEP_X;
            double y = GRID_Y + row * KEY_STEP_Y;
            this.slots.add(new KeyboardSlot<>(x, y, KEY_WIDTH, KEY_HEIGHT, Ps3KeyboardKey.CHAR, row, col));
         }
      }

      this.slots.add(new KeyboardSlot<>(GRID_X, UTIL_Y, KEY_WIDTH, UTIL_HEIGHT, Ps3KeyboardKey.SYMBOLS, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 2.0, UTIL_Y, KEY_WIDTH, UTIL_HEIGHT, Ps3KeyboardKey.ACCENTS, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 3.0, UTIL_Y, KEY_WIDTH, UTIL_HEIGHT, Ps3KeyboardKey.CAPS, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 4.0, UTIL_Y, DOUBLE_KEY_WIDTH, UTIL_HEIGHT, Ps3KeyboardKey.BACKSPACE, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 6.0, UTIL_Y, DOUBLE_KEY_WIDTH, UTIL_HEIGHT, Ps3KeyboardKey.SPACE, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X, NAV_Y, NAV_SIZE, NAV_HEIGHT, Ps3KeyboardKey.NAV_UP, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X, NAV_Y, NAV_SIZE, NAV_HEIGHT, Ps3KeyboardKey.NAV_DOWN, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 2.0, NAV_Y, NAV_SIZE, NAV_HEIGHT, Ps3KeyboardKey.NAV_LEFT, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 3.0, NAV_Y, NAV_SIZE, NAV_HEIGHT, Ps3KeyboardKey.NAV_RIGHT, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 6.0, NAV_Y, DOUBLE_KEY_WIDTH, NAV_HEIGHT, Ps3KeyboardKey.MODE, -1, -1));
      this.slots.add(new KeyboardSlot<>(GRID_X + KEY_STEP_X * 8.0, NAV_Y, DOUBLE_KEY_WIDTH, NAV_HEIGHT, Ps3KeyboardKey.ENTER, -1, -1));
   }

   protected void preloadStaticAssets() {
      this.preloadIcon(OSK_ICON);
      this.preloadIcon(NAV_ARROW);
      this.preloadIcon(LABEL_L1);
      this.preloadIcon(LABEL_L2);
      this.preloadIcon(LABEL_R1);
      this.preloadIcon(LABEL_R2);
      this.preloadIcon(LABEL_SELECT);
      this.preloadIcon(LABEL_SQUARE);
      this.preloadIcon(LABEL_CIRCLE);
      this.preloadIcon(LABEL_START);
      this.preloadIcon(LABEL_TRIANGLE);
   }

   public void renderBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      this.renderDefaultBackground(graphics, mouseX, mouseY, delta);
   }

   public void renderDefaultBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      graphics.fill(0, 0, this.width, this.height, 0xA40C0A0E);
      int topLineY = this.scaleScreenY(BACKDROP_TOP_LINE_Y);
      int bottomLineY = this.scaleScreenY(BACKDROP_BOTTOM_LINE_Y);
      int thickness = this.scaleScreenHeight(1.0);
      graphics.fill(0, topLineY, this.width, topLineY + thickness, 0x78787076);
      graphics.fill(0, bottomLineY, this.width, bottomLineY + thickness, 0x78787076);
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      this.renderBackground(graphics, mouseX, mouseY, delta);
      KeyboardFrame layout = this.layout();
      this.normalizeSelection();
      KeyboardTransition transition = this.transition();
      if (transition.overlayAlpha() > 0.01F) {
         this.renderTransitionBox(graphics, layout, transition);
      }

      if (transition.uiAlpha() > 0.01F) {
         this.renderPanel(graphics, layout);
         this.renderHeader(graphics, layout, transition.uiAlpha());
         this.renderInputBox(graphics, layout, transition.uiAlpha());
         this.renderInput(graphics, layout, transition.uiAlpha());
         this.renderCandidatePanel(graphics, layout, transition.uiAlpha());
         this.renderKeys(graphics, layout, transition.uiAlpha());
         this.renderStaticButtons(graphics, layout, transition.uiAlpha());
         this.renderHints(graphics, layout, transition.uiAlpha());
      }

      //? if >=1.21.11 {
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      //?} else
      //creepereater.l4jaddons.compat.GuiCompat.renderWidgets(this, graphics, mouseX, mouseY, delta);
   }

   private void renderPanel(GuiGraphicsExtractor graphics, KeyboardFrame layout) {
      this.renderThreeSlice(
         graphics,
         PANEL_TOP_LEFT,
         10,
         (int)PANEL_TOP_HEIGHT,
         PANEL_TOP_MID,
         1,
         (int)PANEL_TOP_HEIGHT,
         PANEL_TOP_RIGHT,
         20,
         (int)PANEL_TOP_HEIGHT,
         layout,
         MODAL_X,
         PANEL_Y,
         PANEL_WIDTH
      );
      this.renderFourSlice(
         graphics,
         PANEL_MID_LEFT,
         10,
         (int)PANEL_BODY_HEIGHT,
         PANEL_MID_LEFT_FILL,
         1,
         (int)PANEL_BODY_HEIGHT,
         PANEL_MID_RIGHT_FILL,
         1,
         (int)PANEL_BODY_HEIGHT,
         PANEL_MID_RIGHT,
         20,
         (int)PANEL_BODY_HEIGHT,
         layout,
         MODAL_X,
         PANEL_Y + PANEL_TOP_HEIGHT,
         PANEL_WIDTH
      );
      this.renderThreeSlice(
         graphics,
         PANEL_BOTTOM_LEFT,
         10,
         (int)PANEL_BOTTOM_HEIGHT,
         PANEL_BOTTOM_MID,
         1,
         (int)PANEL_BOTTOM_HEIGHT,
         PANEL_BOTTOM_RIGHT,
         20,
         (int)PANEL_BOTTOM_HEIGHT,
         layout,
         MODAL_X,
         PANEL_Y + PANEL_TOP_HEIGHT + PANEL_BODY_HEIGHT,
         PANEL_WIDTH
      );
   }

   private void renderHeader(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      KeyboardPromptResolver.Prompt prompt = KeyboardPromptResolver.resolve(this.parent, this.target());
      String title = this.trimEnd(this.headerText(prompt), this.scaleWidth(layout, 700.0), this.titleTextSize(layout));
      this.drawIcon(graphics, OSK_ICON, this.scaleX(layout, 258.0), this.scaleY(layout, 111.0), this.scaleWidth(layout, 18.0), this.scaleHeight(layout, 20.0));
      this.drawText(graphics, title, this.scaleX(layout, 286.0), this.scaleY(layout, LABEL_Y + 1.0), -65794, this.titleTextSize(layout), alpha);
   }

   private void renderInputBox(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      KeyboardRect back = this.scale(layout, FIELD_X, FIELD_Y, FIELD_WIDTH, PANEL_Y - FIELD_Y + 8.0);
      this.fillVerticalGradient(graphics, back, 0xFF66666A, 0xFF505055, alpha);
      KeyboardRect field = this.scale(layout, FIELD_X, FIELD_Y, FIELD_WIDTH, FIELD_HEIGHT);
      this.fillVerticalGradient(graphics, field, 0xFF5A5A5D, 0xFF313135, alpha);
   }

   private void renderInput(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      int size = this.inputTextSize(layout);
      KeyboardRect field = this.scale(layout, FIELD_X, FIELD_Y, FIELD_WIDTH, FIELD_HEIGHT);
      KeyboardInput.InputView view = this.inputView(field.width - this.scaleWidth(layout, 31.0), size);
      int textX = field.x + this.scaleWidth(layout, 13.0);
      int textY = this.centeredTextY(field, size);
      this.drawText(graphics, view.text(), textX, textY, -460552, size, alpha);
      this.renderCaret(graphics, layout, field, textX, view, size, alpha);
   }

   private void renderCaret(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect field, int textX, KeyboardInput.InputView view, int size, float alpha) {
      int cursor = Math.max(0, Math.min(view.cursor(), view.text().length()));
      int caretX = textX + this.textAdvance(view.text().substring(0, cursor), size);
      int padding = Math.max(4, this.scaleHeight(layout, 7.0));
      int caretTop = field.y + padding;
      int caretBottom = field.y + field.height - padding;
      if (System.currentTimeMillis() / 500L % 2L == 0L) {
         int width = Math.max(2, this.scaleWidth(layout, 2.0));
         graphics.fill(caretX, caretTop, caretX + width, caretBottom, this.withAlpha(0xFF8CD900, alpha));
      }
   }

   private void renderCandidatePanel(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      KeyboardPredictor.PredictionSet predictions = this.currentPredictions();
      KeyboardRect window = this.scale(layout, PREDICTION_X, PREDICTION_Y, PREDICTION_WIDTH, PREDICTION_HEIGHT);
      this.renderNineSlice(graphics, layout, window);
      this.renderPredictions(graphics, layout, window, predictions, alpha);
      KeyboardRect footer = this.scale(layout, FOOTER_X, UTIL_Y, FOOTER_WIDTH, UTIL_HEIGHT);
      this.fillGlossBar(graphics, footer, alpha);
      int size = this.smallTextSize(layout);
      int textY = footer.y + footer.height - this.textHeight("Prediction", size) - this.scaleHeight(layout, 5.0);
      int right = this.scaleX(layout, FOOTER_RIGHT);
      String count = Integer.toString(predictions.suggestions().size());
      int zeroX = right - this.textWidth(count, size) - this.scaleWidth(layout, 8.0);
      String mode = this.caps ? "A" : "a";
      int modeX = zeroX - this.textWidth(mode, size) - this.scaleWidth(layout, 20.0);
      int labelX = footer.x + this.scaleWidth(layout, 8.0);
      int labelWidth = Math.max(0, modeX - labelX - this.scaleWidth(layout, 8.0));
      String label = this.trimEnd("Prediction", labelWidth, size);
      this.drawText(graphics, label, labelX, textY, -65794, size, alpha);
      this.drawText(graphics, mode, modeX, textY, -65794, size, alpha);
      this.drawText(graphics, count, zeroX, textY, -65794, size, alpha);
   }

   private void renderPredictions(
      GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect window, KeyboardPredictor.PredictionSet predictions, float alpha
   ) {
      if (predictions.isEmpty()) {
         return;
      }

      int size = this.predictionTextSize(layout);
      String current = predictions.text().substring(predictions.start(), predictions.cursor());
      int count = this.visiblePredictionCount(layout, window, predictions.suggestions().size(), size);

      for (int i = 0; i < count; i++) {
         KeyboardRect row = this.predictionRow(layout, window, i, size);
         if (i == this.selectedPrediction()) {
            this.renderPredictionFocus(graphics, layout, row, alpha);
         }

         String value = this.matchSuggestionCase(current, predictions.suggestions().get(i));
         String text = this.trimEnd(value, row.width, size);
         int y = row.y + Math.max(0, (row.height - this.textHeight(text, size)) / 2);
         int color = i == this.selectedPrediction() || this.selectedPrediction() < 0 && i == 0 ? -1 : -65794;
         this.drawText(graphics, text, row.x, y, color, size, alpha);
      }
   }

   private void renderKeys(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      for (int i = 0; i < this.slots.size(); i++) {
         KeyboardSlot<Ps3KeyboardKey> slot = this.slots.get(i);
         KeyboardRect rect = this.scale(layout, slot);
         boolean selected = this.selectedPrediction() < 0 && i == this.selected;
         switch (slot.kind) {
            case CHAR -> this.renderCharKey(graphics, layout, rect, selected, this.keyLabel(slot.row, slot.col), alpha);
            case SYMBOLS -> this.renderColorButton(graphics, layout, rect, KEY_YELLOW, 72, 54, "@#:", selected || this.isActive(slot.kind), DARK_TEXT, alpha);
            case ACCENTS -> this.renderColorButton(graphics, layout, rect, KEY_YELLOW, 72, 54, "a/a", selected || this.isActive(slot.kind), DARK_TEXT, alpha);
            case CAPS -> this.renderColorButton(graphics, layout, rect, KEY_YELLOW, 72, 54, "a/A", selected || this.isActive(slot.kind), DARK_TEXT, alpha);
            case BACKSPACE -> this.renderColorButton(graphics, layout, rect, KEY_WIDE_BLUE, 144, 54, "Backspace", selected, DARK_TEXT, alpha);
            case SPACE -> this.renderColorButton(graphics, layout, rect, KEY_WIDE_BLUE, 144, 54, "Space", selected, DARK_TEXT, alpha);
            case NAV_UP -> this.renderArrowButton(graphics, layout, rect, 0.0F, selected, alpha);
            case NAV_DOWN -> this.renderArrowButton(graphics, layout, rect, 180.0F, selected, alpha);
            case NAV_LEFT -> this.renderArrowButton(graphics, layout, rect, 90.0F, selected, alpha);
            case NAV_RIGHT -> this.renderArrowButton(graphics, layout, rect, 270.0F, selected, alpha);
            case MODE -> this.renderColorButton(graphics, layout, rect, KEY_WIDE_GREEN, 144, 54, "Input Mode", selected, DARK_TEXT, alpha);
            case ENTER -> this.renderColorButton(graphics, layout, rect, KEY_WIDE_GREEN, 144, 54, "Enter", selected, DARK_TEXT, alpha);
         }
      }

      this.renderControllerLabels(graphics, layout);
   }

   private void renderStaticButtons(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      KeyboardRect utilBlank = this.scale(layout, GRID_X + KEY_STEP_X, UTIL_Y, KEY_WIDTH, UTIL_HEIGHT);
      this.blit(graphics, KEY_YELLOW, utilBlank.x, utilBlank.y, utilBlank.width, utilBlank.height, 72, 54);
      KeyboardRect utilRight = this.scale(layout, GRID_X + KEY_STEP_X * 8.0, UTIL_Y, DOUBLE_KEY_WIDTH, UTIL_HEIGHT);
      this.blit(graphics, KEY_WIDE_BLUE, utilRight.x, utilRight.y, utilRight.width, utilRight.height, 144, 54);
      KeyboardRect grid = this.scale(layout, GRID_X + KEY_STEP_X * 4.0, NAV_Y, NAV_SIZE, NAV_HEIGHT);
      this.blit(graphics, KEY_MINT, grid.x, grid.y, grid.width, grid.height, 72, 54);
      int cellColor = this.withAlpha(0xFF173941, alpha);
      int dotSize = Math.max(1, Math.min(this.scaleWidth(layout, GRID_DOT_SIZE), this.scaleHeight(layout, GRID_DOT_SIZE)));
      int dotStep = Math.max(dotSize + 3, this.scaleWidth(layout, GRID_DOT_STEP));
      double centerX = grid.x + grid.width / 2.0;
      double centerY = grid.y + grid.height / 2.0;

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 3; col++) {
            int x = (int)Math.round(centerX + (col - 1) * dotStep - dotSize / 2.0);
            int y = (int)Math.round(centerY + (row - 1) * dotStep - dotSize / 2.0);
            graphics.fill(x, y, x + dotSize, y + dotSize, cellColor);
         }
      }

      KeyboardRect blank = this.scale(layout, GRID_X + KEY_STEP_X * 5.0, NAV_Y, NAV_SIZE, NAV_HEIGHT);
      this.blit(graphics, KEY_WIDE_GREEN, blank.x, blank.y, blank.width, blank.height, 144, 54);
      KeyboardRect ret = this.scale(layout, 844.0, NAV_Y, NAV_SIZE, NAV_HEIGHT);
      this.blit(graphics, KEY_SMALL_BLUE, ret.x, ret.y, ret.width, ret.height, 72, 54);
      KeyboardRect home = this.scale(layout, CONTROL_RIGHT - NAV_SIZE, NAV_Y, NAV_SIZE, NAV_HEIGHT);
      this.blit(graphics, KEY_WIDE_GRAY, home.x, home.y, home.width, home.height, 144, 54);
   }

   private void renderHints(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      int size = this.hintTextSize(layout);
      String edit = "\u00D7 Edit";
      String back = "Back";
      int y = this.scaleY(layout, HINTS_Y);
      int editX = this.scaleX(layout, HINT_EDIT_CENTER_X) - this.textWidth(edit, size) / 2;
      int circle = Math.max(8, this.scaleHeight(layout, 12.0));
      int gap = this.scaleWidth(layout, 5.0);
      int backWidth = circle + gap + this.textWidth(back, size);
      int backX = this.scaleX(layout, HINT_BACK_CENTER_X) - backWidth / 2;
      int circleY = y + Math.max(0, (this.textHeight(back, size) - circle) / 2);
      this.drawText(graphics, edit, editX, y, -5524810, size, alpha);
      this.drawIcon(graphics, LABEL_CIRCLE, backX, circleY, circle, circle);
      this.drawText(graphics, back, backX + circle + gap, y, -5524810, size, alpha);
   }

   protected int predictionAt(double mouseX, double mouseY) {
      KeyboardPredictor.PredictionSet predictions = this.currentPredictions();
      if (predictions.isEmpty()) {
         return -1;
      }

      KeyboardFrame layout = this.layout();
      KeyboardRect window = this.scale(layout, PREDICTION_X, PREDICTION_Y, PREDICTION_WIDTH, PREDICTION_HEIGHT);
      int size = this.predictionTextSize(layout);
      int count = this.visiblePredictionCount(layout, window, predictions.suggestions().size(), size);

      for (int i = 0; i < count; i++) {
         if (this.contains(this.predictionRow(layout, window, i, size), mouseX, mouseY)) {
            return i;
         }
      }

      return -1;
   }

   protected KeyboardRect predictionRow(KeyboardFrame layout, KeyboardRect window, int index, int size) {
      int x = window.x + this.scaleWidth(layout, 12.0);
      int top = window.y + this.scaleHeight(layout, 16.0);
      int height = Math.max(this.scaleHeight(layout, 18.0), this.textHeight("Ay", size) + this.scaleHeight(layout, 6.0));
      int gap = this.scaleHeight(layout, 6.0);
      int y = top + index * (height + gap);
      int width = window.width - this.scaleWidth(layout, 26.0);
      return new KeyboardRect(x, y, width, height);
   }

   protected int visiblePredictionCount(KeyboardFrame layout, KeyboardRect window, int count, int size) {
      int visible = 0;
      int bottom = window.y + window.height - this.scaleHeight(layout, 8.0);
      while (visible < count) {
         KeyboardRect row = this.predictionRow(layout, window, visible, size);
         if (row.y + row.height > bottom) {
            break;
         }

         visible++;
      }

      return visible;
   }

   protected int predictionTextSize(KeyboardFrame layout) {
      return Math.max(7, this.scaleHeight(layout, 8.0));
   }

   private void renderPredictionFocus(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect, float alpha) {
      int left = rect.x - this.scaleWidth(layout, 6.0);
      int top = rect.y - this.scaleHeight(layout, 2.0);
      int right = rect.x + rect.width + this.scaleWidth(layout, 4.0);
      int bottom = rect.y + rect.height + this.scaleHeight(layout, 2.0);
      KeyboardRect focus = new KeyboardRect(left, top, right - left, bottom - top);
      this.fillVerticalGradient(graphics, focus, 0x66E7F8FF, 0x338AB8D0, alpha);
      int edge = Math.max(1, this.scaleHeight(layout, 1.0));
      graphics.fill(focus.x, focus.y, focus.x + focus.width, focus.y + edge, this.withAlpha(0xA0FFFFFF, alpha));
      graphics.fill(focus.x, focus.y + focus.height - edge, focus.x + focus.width, focus.y + focus.height, this.withAlpha(0x604A6676, alpha));
   }

   protected boolean contains(KeyboardRect rect, double x, double y) {
      return x >= (double)rect.x && x < (double)(rect.x + rect.width) && y >= (double)rect.y && y < (double)(rect.y + rect.height);
   }

   private boolean isActive(Ps3KeyboardKey kind) {
      return switch (kind) {
         case SYMBOLS -> this.page == KeyboardPage.SYMBOLS;
         case ACCENTS -> this.page == KeyboardPage.ACCENTS;
         case CAPS -> this.caps;
         default -> false;
      };
   }

   private void renderCharKey(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect, boolean selected, String label, float alpha) {
      this.blit(graphics, KEY_WHITE, rect.x, rect.y, rect.width, rect.height, 144, 54);
      if (selected) {
         this.renderFocus(graphics, layout, rect);
      }

      int size = this.keyTextSize(layout);
      int x = rect.x + rect.width - this.textWidth(label, size) - this.scaleWidth(layout, 10.0);
      int y = rect.y + rect.height - this.textHeight(label, size) - this.scaleHeight(layout, 5.0);
      this.drawText(graphics, label, x, y, DARK_TEXT, size, alpha);
   }

   private void renderColorButton(
      GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect, Identifier texture, int srcWidth, int srcHeight, String text, boolean focused, int color, float alpha
   ) {
      this.blit(graphics, texture, rect.x, rect.y, rect.width, rect.height, srcWidth, srcHeight);
      if (focused) {
         this.renderFocus(graphics, layout, rect);
      }

      int maxWidth = Math.max(1, rect.width - this.scaleWidth(layout, 10.0));
      int minSize = Math.max(5, this.scaleHeight(layout, 6.0));
      int size = this.fitTextSize(text, maxWidth, this.buttonTextSize(layout, rect.width), minSize);
      String label = this.trimEnd(text, maxWidth, size);
      int x = rect.x + rect.width - this.textWidth(label, size) - this.scaleWidth(layout, 9.0);
      int y = rect.y + rect.height - this.textHeight(label, size) - this.scaleHeight(layout, 4.0);
      this.drawText(graphics, label, x, y, color, size, alpha);
   }

   private void renderArrowButton(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect, float rotation, boolean selected, float alpha) {
      this.blit(graphics, KEY_WIDE_GRAY, rect.x, rect.y, rect.width, rect.height, 144, 54);
      if (selected) {
         this.renderFocus(graphics, layout, rect);
      }

      int width = Math.max(1, this.scaleWidth(layout, 18.0));
      int height = Math.max(1, this.scaleHeight(layout, 14.0));
      this.drawIconRotated(graphics, NAV_ARROW, rect.x + rect.width / 2, rect.y + rect.height / 2 + this.scaleHeight(layout, 1.0), width, height, rotation);
   }

   private void renderControllerLabels(GuiGraphicsExtractor graphics, KeyboardFrame layout) {
      this.drawLabel(graphics, LABEL_L2, layout, 396.0, UTIL_Y + 8.0, 54.0, 20.0);
      this.drawLabel(graphics, LABEL_R2, layout, 454.0, UTIL_Y + 8.0, 54.0, 20.0);
      this.drawLabel(graphics, LABEL_SQUARE, layout, 510.0, UTIL_Y + 8.0, 40.0, 18.0);
      this.drawLabel(graphics, LABEL_TRIANGLE, layout, 624.0, UTIL_Y + 8.0, 40.0, 18.0);
      this.drawLabel(graphics, LABEL_L1, layout, 395.0, NAV_Y + 8.0, 54.0, 20.0);
      this.drawLabel(graphics, LABEL_R1, layout, 453.0, NAV_Y + 8.0, 54.0, 20.0);
      this.drawLabel(graphics, LABEL_SELECT, layout, 635.0, NAV_Y - 2.0, 58.0, 22.0);
      this.drawLabel(graphics, LABEL_START, layout, 747.0, NAV_Y - 2.0, 58.0, 22.0);
   }

   private void renderFocus(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect) {
      boolean wide = rect.width >= this.scaleWidth(layout, DOUBLE_KEY_WIDTH - 2.0);
      Identifier texture = wide ? KEY_FOCUS_LONG : KEY_FOCUS_SHORT;
      int srcWidth = wide ? 166 : 84;
      int srcHeight = 66;
      int leftOutset = Math.max(0, this.scaleWidth(layout, wide ? 3.0 : 3.0));
      int rightOutset = Math.max(0, this.scaleWidth(layout, wide ? 8.0 : 7.0));
      int outsetY = Math.max(0, this.scaleHeight(layout, 2.0));
      int x = rect.x - leftOutset;
      int y = rect.y - outsetY;
      int width = rect.width + leftOutset + rightOutset;
      int height = rect.height + outsetY * 2;
      this.fillVerticalGradient(graphics, new KeyboardRect(x, y, width, height), 0x14F6FBFF, 0x0A9BBBCD, 1.0F);
      this.blit(graphics, texture, x, y, width, height, srcWidth, srcHeight);
   }

   private void drawLabel(GuiGraphicsExtractor graphics, Identifier texture, KeyboardFrame layout, double centerX, double centerY, double width, double height) {
      int drawWidth = this.scaleWidth(layout, width);
      int drawHeight = this.scaleHeight(layout, height);
      int x = this.scaleX(layout, centerX) - drawWidth / 2;
      int y = this.scaleY(layout, centerY) - drawHeight / 2;
      this.drawIcon(graphics, texture, x, y, drawWidth, drawHeight);
   }

   private void renderThreeSlice(
      GuiGraphicsExtractor graphics,
      Identifier leftTexture,
      int leftWidth,
      int height,
      Identifier midTexture,
      int midWidth,
      int midHeight,
      Identifier rightTexture,
      int rightWidth,
      int rightHeight,
      KeyboardFrame layout,
      double x,
      double y,
      double width
   ) {
      KeyboardRect rect = this.scale(layout, x, y, width, height);
      int left = this.scaleWidth(layout, leftWidth);
      int right = this.scaleWidth(layout, rightWidth);
      int middle = Math.max(0, rect.width - left - right);
      this.blit(graphics, leftTexture, rect.x, rect.y, left, rect.height, leftWidth, height);
      if (middle > 0) {
         this.blit(graphics, midTexture, rect.x + left, rect.y, middle, rect.height, midWidth, midHeight);
      }

      this.blit(graphics, rightTexture, rect.x + rect.width - right, rect.y, right, rect.height, rightWidth, rightHeight);
   }

   private void renderFourSlice(
      GuiGraphicsExtractor graphics,
      Identifier leftTexture,
      int leftWidth,
      int height,
      Identifier leftFillTexture,
      int leftFillWidth,
      int leftFillHeight,
      Identifier rightFillTexture,
      int rightFillWidth,
      int rightFillHeight,
      Identifier rightTexture,
      int rightWidth,
      int rightHeight,
      KeyboardFrame layout,
      double x,
      double y,
      double width
   ) {
      KeyboardRect rect = this.scale(layout, x, y, width, height);
      int left = this.scaleWidth(layout, leftWidth);
      int right = this.scaleWidth(layout, rightWidth);
      int middle = Math.max(0, rect.width - left - right);
      int leftFill = middle / 2;
      int rightFill = middle - leftFill;
      this.blit(graphics, leftTexture, rect.x, rect.y, left, rect.height, leftWidth, height);
      if (leftFill > 0) {
         this.blit(graphics, leftFillTexture, rect.x + left, rect.y, leftFill, rect.height, leftFillWidth, leftFillHeight);
      }

      if (rightFill > 0) {
         this.blit(graphics, rightFillTexture, rect.x + left + leftFill, rect.y, rightFill, rect.height, rightFillWidth, rightFillHeight);
      }

      this.blit(graphics, rightTexture, rect.x + rect.width - right, rect.y, right, rect.height, rightWidth, rightHeight);
   }

   private void renderNineSlice(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect) {
      int left = this.scaleWidth(layout, 10.0);
      int top = this.scaleHeight(layout, 9.0);
      int right = this.scaleWidth(layout, 19.0);
      int bottom = this.scaleHeight(layout, 18.0);
      int middleWidth = Math.max(0, rect.width - left - right);
      int middleHeight = Math.max(0, rect.height - top - bottom);
      this.blit(graphics, PREDICTION_TOP_LEFT, rect.x, rect.y, left, top, 10, 9);
      this.blit(graphics, PREDICTION_TOP_FILL, rect.x + left, rect.y, middleWidth, top, 1, 9);
      this.blit(graphics, PREDICTION_TOP_RIGHT, rect.x + rect.width - right, rect.y, right, top, 19, 9);
      this.blit(graphics, PREDICTION_BODY_LEFT, rect.x, rect.y + top, left, middleHeight, 10, 1);
      this.blit(graphics, PREDICTION_BODY_FILL, rect.x + left, rect.y + top, middleWidth, middleHeight, 1, 1);
      this.blit(graphics, PREDICTION_BODY_RIGHT, rect.x + rect.width - right, rect.y + top, right, middleHeight, 19, 1);
      this.blit(graphics, PREDICTION_BOTTOM_LEFT, rect.x, rect.y + rect.height - bottom, left, bottom, 10, 18);
      this.blit(graphics, PREDICTION_BOTTOM_FILL, rect.x + left, rect.y + rect.height - bottom, middleWidth, bottom, 1, 18);
      this.blit(graphics, PREDICTION_BOTTOM_RIGHT, rect.x + rect.width - right, rect.y + rect.height - bottom, right, bottom, 19, 18);
   }

   private void drawIconRotated(GuiGraphicsExtractor graphics, Identifier texture, int centerX, int centerY, int width, int height, float rotation) {
      graphics.pose().pushMatrix();
      graphics.pose().translate((float)centerX, (float)centerY);
      //? if >=1.21.11 {
      graphics.pose().rotate((float)Math.toRadians(rotation));
      //?} else {
      /*graphics.pose().<com.mojang.blaze3d.vertex.PoseStack>getNative().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rotation));
      *///?}
      this.drawIcon(graphics, texture, -width / 2, -height / 2, width, height);
      graphics.pose().popMatrix();
   }

   private void fillGlossBar(GuiGraphicsExtractor graphics, KeyboardRect rect, float alpha) {
      this.blit(graphics, PREDICTION_FOOTER, rect.x, rect.y, rect.width, rect.height, PREDICTION_FOOTER_WIDTH, PREDICTION_FOOTER_HEIGHT);
      graphics.fill(rect.x, rect.y, rect.x + rect.width, rect.y + 1, this.withAlpha(0xC64A4A4E, alpha));
      graphics.fill(rect.x, rect.y + rect.height - 1, rect.x + rect.width, rect.y + rect.height, this.withAlpha(0xA5202023, alpha));
   }

   private int titleTextSize(KeyboardFrame layout) {
      return Math.max(8, this.scaleHeight(layout, 10.0));
   }

   private int inputTextSize(KeyboardFrame layout) {
      return Math.max(11, this.scaleHeight(layout, 12.0));
   }

   private int keyTextSize(KeyboardFrame layout) {
      return Math.max(6, this.scaleHeight(layout, 8.0));
   }

   private int buttonTextSize(KeyboardFrame layout, int width) {
      return width < this.scaleWidth(layout, 90.0) ? Math.max(6, this.scaleHeight(layout, 6.0)) : Math.max(6, this.scaleHeight(layout, 7.0));
   }

   private int smallTextSize(KeyboardFrame layout) {
      return Math.max(6, this.scaleHeight(layout, 7.0));
   }

   private int hintTextSize(KeyboardFrame layout) {
      return Math.max(8, this.scaleHeight(layout, 9.0));
   }

   private void renderTransitionBox(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardTransition transition) {
      KeyboardRect box = this.scale(layout, MODAL_X, LABEL_Y, PANEL_WIDTH, PANEL_Y + PANEL_HEIGHT - LABEL_Y);
      KeyboardRect scaled = this.scaleCentered(box, transition.boxScale());
      this.fillRect(graphics, scaled, this.withAlpha(0xFF111114, transition.overlayAlpha()));
      this.drawOutline(graphics, scaled, this.withAlpha(0x90FFFFFF, transition.overlayAlpha()), Math.max(1, this.scaleHeight(layout, 1.0)));
   }

   private String headerText(KeyboardPromptResolver.Prompt prompt) {
      String title = prompt.title().trim();
      return title.isEmpty() ? "Text Entry" : title;
   }


}

