package creepereater.l4jaddons.client.features.vitakeyboard;

import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardFrame;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardInput;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardLayout;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPage;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPredictor;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPromptResolver;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardRect;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSlot;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSoundSet;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardTransition;
import creepereater.l4jaddons.client.features.sharedkeyboard.PredictiveKeyboardScreen;
import creepereater.l4jaddons.client.features.sharedkeyboard.SmoothTextRenderer;
import creepereater.l4jaddons.sound.L4JAddonsSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import wily.factoryapi.FactoryAPI;

abstract class VitaKeyboardSkin extends PredictiveKeyboardScreen<VitaKeyboardKey> {
   private static final long OPEN_DURATION = 190L;
   private static final long CLOSE_DURATION = 150L;
   private static final double BASE_WIDTH = 960.0;
   private static final double BASE_HEIGHT = 544.0;
   private static final double INPUT_X = 20.0;
   private static final double INPUT_Y = 128.0;
   private static final double INPUT_WIDTH = 920.0;
   private static final double INPUT_HEIGHT = 54.0;
   private static final double SUGGESTION_BAR_X = 0.0;
   private static final double SUGGESTION_BAR_Y = 227.0;
   private static final double SUGGESTION_BAR_WIDTH = 960.0;
   private static final double SUGGESTION_BAR_HEIGHT = 68.0;
   private static final double SUGGESTION_BAR_CONTENT_WIDTH = 890.0;
   private static final double SYMBOL_BACKGROUND_Y = 237.0;
   private static final double SYMBOL_BACKGROUND_HEIGHT = 307.0;
   private static final double ROW_ONE_Y = 305.0;
   private static final double ROW_TWO_Y = 364.0;
   private static final double ROW_THREE_Y = 420.0;
   private static final double BOTTOM_Y = 479.0;
   private static final double KEY_WIDTH = 94.0;
   private static final double KEY_HEIGHT = 58.0;
   private static final double KEY_STEP = 94.0;
   private static final double[] ROW_X = {9.0, 56.0, 150.0};
   private static final double[] ROW_Y = {ROW_ONE_Y, ROW_TWO_Y, ROW_THREE_Y};
   private static final int[] ROW_COUNTS = {10, 9, 7};
   private static final double[] SYMBOL_ROW_Y = {305.0, 363.0, 421.0};
   private static final double[] NUMBER_X = {576.0, 654.0, 732.0, 810.0, 878.0};
   private static final double[] NUMBER_WIDTH = {76.0, 76.0, 76.0, 68.0, 71.0};
   private static final String[][][] SYMBOL_PAGES = {
      {
         {"!", "?", "\"", "'", "#", "%"},
         {"(", ")", "*", "+", ",", ";"},
         {"=", "_", "~", "&", "<", ">"}
      },
      {
         {"[", "]", "{", "}", "\\", "|"},
         {"^", "`", "$", "€", "£", "¥"},
         {"¢", "¤", "§", "°", "±", "÷"}
      },
      {
         {"¡", "¿", "«", "»", "‹", "›"},
         {"‘", "’", "“", "”", "‚", "„"},
         {"¹", "²", "³", "¼", "½", "¾"}
      },
      {
         {"©", "®", "™", "¬", "µ", "·"},
         {"ª", "º", "×", "₩", "№", "¦"},
         {"…", "•", "–", "—", "←", "→"}
      }
   };
   private static final String[][] NUMBER_KEYS = {
      {"7", "8", "9", "-", "/"},
      {"4", "5", "6", ":", "@"},
      {"1", "2", "3"},
      {"0", "."}
   };
   private static final List<String> RECENT_SYMBOLS = new ArrayList<>(List.of(".", "!", "+", ")", "("));
   private static final Identifier VITA_FONT = id("vita_rodin");
   private static final Identifier VITA_BOLD_FONT = id("vita_rodin_bold");
   private static final Identifier KEY_WHITE = id("textures/gui/keyboard/vita/key_white.png");
   private static final Identifier KEY_WHITE_SELECTED = id("textures/gui/keyboard/vita/key_white_selected.png");
   private static final Identifier KEY_PURPLE = id("textures/gui/keyboard/vita/key_purple.png");
   private static final Identifier KEY_PURPLE_SELECTED = id("textures/gui/keyboard/vita/key_purple_selected.png");
   private static final Identifier KEY_GREEN = id("textures/gui/keyboard/vita/key_green.png");
   private static final Identifier KEY_GREEN_SELECTED = id("textures/gui/keyboard/vita/key_green_selected.png");
   private static final Identifier KEY_BLACK = id("textures/gui/keyboard/vita/key_black.png");
   private static final Identifier BACKGROUND = id("textures/gui/keyboard/vita/background.png");
   private static final Identifier SYMBOL_BACKGROUND = id("textures/gui/keyboard/vita/symbol_background.png");
   private static final Identifier DIALOG_BACKGROUND = id("textures/gui/keyboard/vita/dialog_background.png");
   private static final Identifier DIALOG_HEADER = id("textures/gui/keyboard/vita/dialog_header.png");
   private static final Identifier DIALOG_CLOSE = id("textures/gui/keyboard/vita/dialog_close.png");
   private static final Identifier INPUT = id("textures/gui/keyboard/vita/input.png");
   private static final Identifier SUGGESTION_BAR_BACKGROUND = id("textures/gui/keyboard/vita/suggestion_bar_background.png");
   private static final Identifier SUGGESTION_SELECTION_BACKGROUND = id("textures/gui/keyboard/vita/suggestion_selection_background.png");
   private static final Identifier SUGGESTION_EXPAND_ARROW = id("textures/gui/keyboard/vita/suggestion_expand_arrow.png");
   private static final Identifier SUGGESTION_BAR_BOTTOM_BORDER = id("textures/gui/keyboard/vita/suggestion_bar_bottom_border.png");
   private static final Identifier SUGGESTION_SEPARATOR = id("textures/gui/keyboard/vita/suggestion_separator.png");
   private static final Identifier ICON_BACKSPACE = id("textures/gui/keyboard/vita/backspace.png");
   private static final Identifier ICON_CLOSE = id("textures/gui/keyboard/vita/close.png");
   private static final Identifier ICON_CURSOR_LEFT = id("textures/gui/keyboard/vita/cursor_left.png");
   private static final Identifier ICON_CURSOR_RIGHT = id("textures/gui/keyboard/vita/cursor_right.png");
   private static final Identifier ICON_SHIFT = id("textures/gui/keyboard/vita/shift.png");
   private static final Identifier ICON_SHIFT_ACTIVE = id("textures/gui/keyboard/vita/shift_status_active.png");
   private static final Identifier ICON_ENTER = id("textures/gui/keyboard/vita/enter.png");
   private static final Identifier ICON_PAGE_UP = id("textures/gui/keyboard/vita/page_up.png");
   private static final Identifier ICON_PAGE_DOWN = id("textures/gui/keyboard/vita/page_down.png");
   private static final KeyboardSoundSet SOUNDS = new KeyboardSoundSet(
      L4JAddonsSounds.VITA_KEYBOARD_FOCUS,
      L4JAddonsSounds.VITA_KEYBOARD_SELECT,
      L4JAddonsSounds.VITA_KEYBOARD_BACK,
      L4JAddonsSounds.VITA_KEYBOARD_TOGGLE
   );
   private final SmoothTextRenderer keyText = new SmoothTextRenderer(VITA_BOLD_FONT);
   protected int symbolPage;

   protected VitaKeyboardSkin(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      super(
         parent,
         listenerSupplier,
         KeyboardLayout.PS_VITA,
         new SmoothTextRenderer(VITA_FONT),
         SOUNDS,
         OPEN_DURATION,
         CLOSE_DURATION,
         BASE_WIDTH,
         BASE_HEIGHT
      );
   }

   private static Identifier id(String path) {
      return FactoryAPI.createLocation("l4jaddons", path);
   }

   protected abstract void normalizeSelection();

   protected void buildSlots() {
      if (this.page == KeyboardPage.SYMBOLS) {
         this.buildSymbolSlots();
      } else {
         this.buildLetterSlots();
      }
   }

   private void buildLetterSlots() {
      for (int row = 0; row < ROW_COUNTS.length; row++) {
         if (row == 2) {
            this.addKey(9.0, ROW_THREE_Y, 140.0, VitaKeyboardKey.SHIFT);
         }

         for (int col = 0; col < ROW_COUNTS[row]; col++) {
            this.addKey(ROW_X[row] + col * KEY_STEP, ROW_Y[row], KEY_WIDTH, VitaKeyboardKey.CHAR, row, col);
         }

         if (row == 2) {
            this.addKey(808.0, ROW_THREE_Y, 141.0, VitaKeyboardKey.BACKSPACE);
         }
      }

      this.addKey(10.0, BOTTOM_Y, 55.0, VitaKeyboardKey.CLOSE);
      this.addKey(73.0, BOTTOM_Y, 140.0, VitaKeyboardKey.SYMBOLS);
      this.addKey(214.0, BOTTOM_Y, 60.0, VitaKeyboardKey.QUESTION);
      this.addKey(276.0, BOTTOM_Y, 62.0, VitaKeyboardKey.CURSOR_LEFT);
      this.addKey(339.0, BOTTOM_Y, 282.0, VitaKeyboardKey.SPACE);
      this.addKey(621.0, BOTTOM_Y, 62.0, VitaKeyboardKey.CURSOR_RIGHT);
      this.addKey(684.0, BOTTOM_Y, 62.0, VitaKeyboardKey.EXCLAMATION);
      this.addKey(746.0, BOTTOM_Y, 62.0, VitaKeyboardKey.ACCENTS);
      this.addKey(809.0, BOTTOM_Y, 140.0, VitaKeyboardKey.ENTER);
   }

   private void buildSymbolSlots() {
      for (int row = 0; row < SYMBOL_ROW_Y.length; row++) {
         for (int col = 0; col < SYMBOL_PAGES[this.symbolPage][row].length; col++) {
            this.addKey(9.0 + col * KEY_STEP, SYMBOL_ROW_Y[row], KEY_WIDTH, VitaKeyboardKey.SYMBOL_CHAR, row, col);
         }

         for (int col = 0; col < NUMBER_KEYS[row].length; col++) {
            this.addKey(NUMBER_X[col], SYMBOL_ROW_Y[row], NUMBER_WIDTH[col], VitaKeyboardKey.NUMBER_CHAR, row, col);
         }
      }

      this.addKey(810.0, SYMBOL_ROW_Y[2], 139.0, VitaKeyboardKey.BACKSPACE);
      this.addKey(10.0, BOTTOM_Y, 55.0, VitaKeyboardKey.CLOSE);
      this.addKey(73.0, BOTTOM_Y, 140.0, VitaKeyboardKey.SYMBOLS);
      this.addKey(385.0, BOTTOM_Y, 94.0, VitaKeyboardKey.PAGE_UP);
      this.addKey(479.0, BOTTOM_Y, 94.0, VitaKeyboardKey.PAGE_DOWN);
      this.addKey(576.0, BOTTOM_Y, 154.0, VitaKeyboardKey.NUMBER_CHAR, 3, 0);
      this.addKey(732.0, BOTTOM_Y, 76.0, VitaKeyboardKey.NUMBER_CHAR, 3, 1);
      this.addKey(810.0, BOTTOM_Y, 139.0, VitaKeyboardKey.ENTER);
   }

   private void addKey(double x, double y, double width, VitaKeyboardKey key) {
      this.addKey(x, y, width, key, -1, -1);
   }

   private void addKey(double x, double y, double width, VitaKeyboardKey key, int row, int col) {
      this.slots.add(new KeyboardSlot<>(x, y, width, KEY_HEIGHT, key, row, col));
   }

   protected void preloadStaticAssets() {
      this.preloadIcon(ICON_BACKSPACE);
      this.preloadIcon(ICON_CLOSE);
      this.preloadIcon(ICON_CURSOR_LEFT);
      this.preloadIcon(ICON_CURSOR_RIGHT);
      this.preloadIcon(ICON_SHIFT);
      this.preloadIcon(ICON_SHIFT_ACTIVE);
      this.preloadIcon(ICON_ENTER);
      this.preloadIcon(ICON_PAGE_UP);
      this.preloadIcon(ICON_PAGE_DOWN);
      this.preloadIcon(DIALOG_CLOSE);
   }

   public void renderBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      this.renderDefaultBackground(graphics, mouseX, mouseY, delta);
   }

   public void renderDefaultBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      graphics.fill(0, 0, this.width, this.height, 0xFFF0F1EA);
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
         this.renderDialog(graphics, layout, transition.uiAlpha());
         this.renderKeys(graphics, layout, transition.uiAlpha());
         this.renderSuggestionBar(graphics, layout, transition.uiAlpha());
      }

      //? if >=1.21.11 {
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      //?} else
      //creepereater.l4jaddons.compat.GuiCompat.renderWidgets(this, graphics, mouseX, mouseY, delta);
   }

   private void renderDialog(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      this.renderTexture(graphics, DIALOG_BACKGROUND, this.scale(layout, 0.0, 0.0, BASE_WIDTH, BASE_HEIGHT), 512, 1);
      this.renderTexture(graphics, DIALOG_HEADER, this.scale(layout, 0.0, 0.0, BASE_WIDTH, 78.0), 1, 78);

      KeyboardPromptResolver.Prompt prompt = KeyboardPromptResolver.resolve(this.parent, this.target());
      int titleSize = Math.max(20, this.scaleHeight(layout, 32.0));
      KeyboardRect title = this.scale(layout, 70.0, 0.0, 820.0, 63.0);
      this.drawCentered(graphics, this.trimEnd(prompt.title(), title.width, titleSize), title, 0xFF080808, titleSize, alpha);

      KeyboardRect input = this.scale(layout, INPUT_X, INPUT_Y, INPUT_WIDTH, INPUT_HEIGHT);
      this.renderThreeSlice(graphics, INPUT, input, 40, 54, 19);
      this.renderInput(graphics, layout, this.inset(input, Math.max(1, this.scaleWidth(layout, 1.0))), alpha);

      KeyboardRect close = this.dialogCloseRect(layout);
      this.renderThreeSlice(graphics, KEY_BLACK, this.inset(close, Math.max(1, this.scaleWidth(layout, 4.0))), 46, 58, 15);
      this.renderTexture(graphics, DIALOG_CLOSE, close, 60, 60);
   }

   private void renderInput(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect input, float alpha) {
      int size = Math.max(16, this.scaleHeight(layout, 24.0));
      int padding = this.scaleWidth(layout, 12.0);
      KeyboardInput.InputView view = this.stableInputView(input.width - padding * 2, size);
      int x = input.x + padding;
      int y = this.centeredTextY(input, size);
      this.drawStableText(graphics, view.text(), x, y, 0xFF202225, size, alpha);
      if (System.currentTimeMillis() / 500L % 2L == 0L) {
         int cursor = Math.max(0, Math.min(view.cursor(), view.text().length()));
         int caretX = Math.min(x + this.stableTextAdvance(view.text().substring(0, cursor), size), input.x + input.width - padding);
         int caretWidth = Math.max(1, this.scaleWidth(layout, 2.0));
         int caretHeight = Math.max(size, this.scaleHeight(layout, 25.0));
         int caretY = input.y + (input.height - caretHeight) / 2;
         graphics.fill(caretX, caretY, caretX + caretWidth, caretY + caretHeight, this.withAlpha(0xFF5F6265, alpha));
      }
   }

   private void renderSuggestionBar(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      int count = this.visibleSuggestionCount();
      if (count == 0) {
         return;
      }

      this.renderTexture(
         graphics,
         SUGGESTION_BAR_BACKGROUND,
         this.scale(layout, SUGGESTION_BAR_X, SUGGESTION_BAR_Y, SUGGESTION_BAR_WIDTH, SUGGESTION_BAR_HEIGHT),
         1,
         68
      );
      int size = Math.max(13, this.scaleHeight(layout, this.page == KeyboardPage.SYMBOLS ? 24.0 : 18.0));
      for (int i = 0; i < count; i++) {
         KeyboardRect rect = this.suggestionRect(layout, i, count);
         if (i == this.selectedPrediction) {
            this.renderTexture(graphics, SUGGESTION_SELECTION_BACKGROUND, rect, 1, 68);
         }

         if (i > 0) {
            KeyboardRect separator = new KeyboardRect(
               rect.x - this.scaleWidth(layout, 2.0),
               this.scaleY(layout, SUGGESTION_BAR_Y + 4.0),
               this.scaleWidth(layout, 5.0),
               this.scaleHeight(layout, 60.0)
            );
            this.renderTexture(graphics, SUGGESTION_SEPARATOR, separator, 5, 60);
         }

         String suggestion = this.suggestionLabel(i);
         String label = this.trimEnd(suggestion, rect.width - this.scaleWidth(layout, 16.0), size);
         this.drawCentered(graphics, label, rect, 0xFFFFFFFF, size, alpha);
      }

      if (this.page != KeyboardPage.SYMBOLS) {
         this.renderTexture(
            graphics,
            SUGGESTION_EXPAND_ARROW,
            this.scale(layout, 890.0, SUGGESTION_BAR_Y + 4.0, 70.0, 60.0),
            70,
            60
         );
      }

      this.renderTexture(
         graphics,
         SUGGESTION_BAR_BOTTOM_BORDER,
         this.scale(layout, 0.0, SUGGESTION_BAR_Y + 66.0, 960.0, 2.0),
         960,
         2
      );
   }

   private void renderKeys(GuiGraphicsExtractor graphics, KeyboardFrame layout, float alpha) {
      if (this.page == KeyboardPage.SYMBOLS) {
         this.renderTexture(graphics, SYMBOL_BACKGROUND, this.scale(layout, 0.0, SYMBOL_BACKGROUND_Y, BASE_WIDTH, SYMBOL_BACKGROUND_HEIGHT), 1, 307);
      } else {
         this.renderTexture(graphics, BACKGROUND, this.scale(layout, 0.0, 289.0, BASE_WIDTH, 253.0), 1, 253);
      }

      if (alpha < 0.82F) {
         return;
      }

      if (this.page == KeyboardPage.SYMBOLS) {
         KeyboardRect indicator = this.scale(layout, 291.0, BOTTOM_Y, 94.0, KEY_HEIGHT);
         int size = Math.max(13, this.scaleHeight(layout, 20.0));
         this.drawCentered(graphics, (this.symbolPage + 1) + "/" + SYMBOL_PAGES.length, indicator, 0xFFFFFFFF, size, alpha);
      }

      for (int i = 0; i < this.slots.size(); i++) {
         KeyboardSlot<VitaKeyboardKey> slot = this.slots.get(i);
         KeyboardRect rect = this.scale(layout, slot);
         boolean selected = this.selectedPrediction < 0 && i == this.selected;
         this.renderThreeSlice(graphics, this.keyTexture(slot.kind, selected), rect, 46, 58, 15);
         this.renderKeyContent(graphics, layout, rect, slot, selected, alpha);
      }
   }

   private Identifier keyTexture(VitaKeyboardKey key, boolean selected) {
      return switch (key) {
         case CHAR, NUMBER_CHAR, QUESTION, EXCLAMATION -> selected ? KEY_WHITE_SELECTED : KEY_WHITE;
         case CLOSE -> KEY_BLACK;
         case ENTER -> selected ? KEY_GREEN_SELECTED : KEY_GREEN;
         default -> selected ? KEY_PURPLE_SELECTED : KEY_PURPLE;
      };
   }

   private void renderKeyContent(
      GuiGraphicsExtractor graphics,
      KeyboardFrame layout,
      KeyboardRect rect,
      KeyboardSlot<VitaKeyboardKey> slot,
      boolean selected,
      float alpha
   ) {
      int keySize = Math.max(17, this.scaleHeight(layout, 28.0));
      int functionSize = Math.max(13, this.scaleHeight(layout, 20.0));
      int dark = selected ? 0xFF102D35 : 0xFF414143;
      switch (slot.kind) {
         case CHAR -> this.drawKeyText(graphics, this.keyLabel(slot.row, slot.col), rect, dark, keySize, alpha);
         case SYMBOL_CHAR -> this.drawKeyText(graphics, this.symbol(slot), rect, 0xFFFFFFFF, keySize, alpha);
         case NUMBER_CHAR -> this.drawKeyText(graphics, this.number(slot), rect, dark, keySize, alpha);
         case SHIFT -> this.renderShift(graphics, layout, rect);
         case BACKSPACE -> this.drawKeyIcon(graphics, ICON_BACKSPACE, layout, rect, 50.0, 26.0);
         case CLOSE -> this.drawKeyIcon(graphics, ICON_CLOSE, layout, rect, 34.0, 35.0);
         case SYMBOLS -> this.drawKeyText(graphics, this.page == KeyboardPage.SYMBOLS ? "ABC" : "@123", rect, 0xFFFFFFFF, functionSize, alpha);
         case QUESTION -> this.drawKeyText(graphics, "?", rect, dark, keySize, alpha);
         case CURSOR_LEFT -> this.drawKeyIcon(graphics, ICON_CURSOR_LEFT, layout, rect, 17.0, 21.0);
         case SPACE -> this.drawKeyText(graphics, "Space", rect, 0xFFFFFFFF, functionSize, alpha);
         case CURSOR_RIGHT -> this.drawKeyIcon(graphics, ICON_CURSOR_RIGHT, layout, rect, 16.0, 21.0);
         case EXCLAMATION -> this.drawKeyText(graphics, "!", rect, dark, keySize, alpha);
         case ACCENTS -> this.drawKeyText(graphics, "á", rect, 0xFFFFFFFF, Math.max(16, this.scaleHeight(layout, 25.0)), alpha);
         case ENTER -> this.drawKeyIcon(graphics, ICON_ENTER, layout, rect, 58.0, 31.0);
         case PAGE_UP -> this.drawKeyIcon(graphics, ICON_PAGE_UP, layout, rect, 70.0, 60.0);
         case PAGE_DOWN -> this.drawKeyIcon(graphics, ICON_PAGE_DOWN, layout, rect, 70.0, 60.0);
      }
   }

   private void drawKeyText(GuiGraphicsExtractor graphics, String value, KeyboardRect rect, int color, int size, float alpha) {
      if (alpha < 0.92F) {
         return;
      }

      int x = rect.x + (rect.width - this.keyText.width(value, size)) / 2;
      int y = rect.y + (rect.height - this.keyText.height(value, size)) / 2;
      this.keyText.draw(graphics, value, x, y, color, size);
   }

   private void renderShift(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardRect rect) {
      this.drawKeyIcon(graphics, ICON_SHIFT, layout, rect, 54.0, 54.0);
      if (!this.caps) {
         return;
      }

      int width = this.scaleWidth(layout, 16.0);
      int height = this.scaleHeight(layout, 16.0);
      int x = rect.x + rect.width - this.scaleWidth(layout, 30.0);
      int y = rect.y + this.scaleHeight(layout, 8.0);
      this.blit(graphics, ICON_SHIFT_ACTIVE, x, y, width, height, 64, 64);
   }

   private void drawKeyIcon(
      GuiGraphicsExtractor graphics,
      Identifier texture,
      KeyboardFrame layout,
      KeyboardRect rect,
      double width,
      double height
   ) {
      int drawWidth = this.scaleWidth(layout, width);
      int drawHeight = this.scaleHeight(layout, height);
      this.drawIcon(graphics, texture, rect.x + (rect.width - drawWidth) / 2, rect.y + (rect.height - drawHeight) / 2, drawWidth, drawHeight);
   }

   private void renderThreeSlice(
      GuiGraphicsExtractor graphics,
      Identifier texture,
      KeyboardRect rect,
      int sourceWidth,
      int sourceHeight,
      int sourceCap
   ) {
      int cap = Math.min(rect.width / 2, Math.max(1, Math.round((float)sourceCap * rect.height / sourceHeight)));
      int middle = Math.max(0, rect.width - cap * 2);
      int sourceMiddle = sourceWidth - sourceCap * 2;
      this.blitSlice(graphics, texture, rect.x, rect.y, cap, rect.height, 0, sourceCap, sourceWidth, sourceHeight);
      if (middle > 0) {
         this.blitSlice(graphics, texture, rect.x + cap, rect.y, middle, rect.height, sourceCap, sourceMiddle, sourceWidth, sourceHeight);
      }

      this.blitSlice(graphics, texture, rect.x + rect.width - cap, rect.y, cap, rect.height, sourceWidth - sourceCap, sourceCap, sourceWidth, sourceHeight);
   }

   private void blitSlice(
      GuiGraphicsExtractor graphics,
      Identifier texture,
      int x,
      int y,
      int width,
      int height,
      int sourceX,
      int sourceSliceWidth,
      int sourceWidth,
      int sourceHeight
   ) {
      graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, (float)sourceX, 0.0F, width, height, sourceSliceWidth, sourceHeight, sourceWidth, sourceHeight);
   }

   private void renderTexture(GuiGraphicsExtractor graphics, Identifier texture, KeyboardRect rect, int sourceWidth, int sourceHeight) {
      this.blit(graphics, texture, rect.x, rect.y, rect.width, rect.height, sourceWidth, sourceHeight);
   }

   protected final String symbol(KeyboardSlot<VitaKeyboardKey> slot) {
      return SYMBOL_PAGES[this.symbolPage][slot.row][slot.col];
   }

   protected final String number(KeyboardSlot<VitaKeyboardKey> slot) {
      return NUMBER_KEYS[slot.row][slot.col];
   }

   protected final int symbolPageCount() {
      return SYMBOL_PAGES.length;
   }

   protected final int visibleSuggestionCount() {
      return this.page == KeyboardPage.SYMBOLS
         ? Math.min(MAX_PREDICTIONS, RECENT_SYMBOLS.size())
         : Math.min(MAX_PREDICTIONS, this.currentPredictions().suggestions().size());
   }

   protected final boolean acceptSuggestion(int index) {
      if (this.page != KeyboardPage.SYMBOLS) {
         return this.acceptPrediction(index);
      }

      if (index < 0 || index >= RECENT_SYMBOLS.size()) {
         return true;
      }

      this.selectedPrediction = -1;
      return this.typeSymbol(RECENT_SYMBOLS.get(index));
   }

   protected final boolean typeSymbol(String value) {
      if (value.codePoints().noneMatch(Character::isLetterOrDigit)) {
         RECENT_SYMBOLS.remove(value);
         RECENT_SYMBOLS.add(0, value);
         if (RECENT_SYMBOLS.size() > MAX_PREDICTIONS) {
            RECENT_SYMBOLS.remove(RECENT_SYMBOLS.size() - 1);
         }
      }

      return this.typeText(value);
   }

   protected final int suggestionAt(double mouseX, double mouseY) {
      int count = this.visibleSuggestionCount();
      KeyboardFrame layout = this.layout();
      for (int i = 0; i < count; i++) {
         if (this.contains(this.suggestionRect(layout, i, count), mouseX, mouseY)) {
            return i;
         }
      }

      return -1;
   }

   protected final double suggestionCenterX(int index, int count) {
      double width = this.suggestionContentWidth() / count;
      return SUGGESTION_BAR_X + width * index + width / 2.0;
   }

   protected final int suggestionIndexNear(double x, int count) {
      double width = this.suggestionContentWidth() / count;
      return Math.max(0, Math.min(count - 1, (int)((x - SUGGESTION_BAR_X) / width)));
   }

   protected final boolean dialogCloseAt(double mouseX, double mouseY) {
      return this.contains(this.dialogCloseRect(this.layout()), mouseX, mouseY);
   }

   private KeyboardRect suggestionRect(KeyboardFrame layout, int index, int count) {
      KeyboardRect bar = this.scale(layout, SUGGESTION_BAR_X, SUGGESTION_BAR_Y, this.suggestionContentWidth(), SUGGESTION_BAR_HEIGHT);
      int left = bar.x + Math.round((float)bar.width * index / count);
      int right = index == count - 1 ? bar.x + bar.width : bar.x + Math.round((float)bar.width * (index + 1) / count);
      return new KeyboardRect(left, bar.y, right - left, bar.height);
   }

   private String suggestionLabel(int index) {
      return this.page == KeyboardPage.SYMBOLS ? RECENT_SYMBOLS.get(index) : this.currentPredictions().suggestions().get(index);
   }

   private double suggestionContentWidth() {
      return this.page == KeyboardPage.SYMBOLS ? SUGGESTION_BAR_WIDTH : SUGGESTION_BAR_CONTENT_WIDTH;
   }

   private KeyboardRect dialogCloseRect(KeyboardFrame layout) {
      return this.scale(layout, 0.0, 0.0, 60.0, 60.0);
   }

   private boolean contains(KeyboardRect rect, double x, double y) {
      return x >= rect.x && x < rect.x + rect.width && y >= rect.y && y < rect.y + rect.height;
   }

   private void renderTransitionBox(GuiGraphicsExtractor graphics, KeyboardFrame layout, KeyboardTransition transition) {
      KeyboardRect panel = this.scale(layout, 0.0, 0.0, BASE_WIDTH, BASE_HEIGHT);
      this.fillRect(graphics, this.scaleCentered(panel, transition.boxScale()), 0xFFF0F1EA, transition.overlayAlpha());
   }
}
