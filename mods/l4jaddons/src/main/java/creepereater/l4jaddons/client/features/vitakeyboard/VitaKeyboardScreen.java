package creepereater.l4jaddons.client.features.vitakeyboard;

import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPage;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSlot;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

public final class VitaKeyboardScreen extends VitaKeyboardSkin {
   private static final int TAB_KEY = 258;
   private static final int LEFT_KEY = 263;
   private static final int RIGHT_KEY = 262;
   private static final long CAPS_LOCK_INTERVAL = 360L;
   private static final double HORIZONTAL_ROW_TOLERANCE = 0.7;
   private static final double CROSS_AXIS_WEIGHT = 3.5;
   private boolean capsLock;
   private long lastCapsActivation;

   private VitaKeyboardScreen(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      super(parent, listenerSupplier);
   }

   public static VitaKeyboardScreen create(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      return new VitaKeyboardScreen(parent, listenerSupplier);
   }

   public boolean keyPressed(KeyEvent keyEvent) {
      if (!this.canInteract()) {
         return true;
      }

      if (keyEvent.key() == TAB_KEY && this.page != KeyboardPage.SYMBOLS) {
         return this.acceptSuggestion(this.selectedPrediction >= 0 ? this.selectedPrediction : 0);
      }

      return this.handleCommonKeyPressed(keyEvent) || super.keyPressed(keyEvent);
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean bl) {
      if (!this.canInteract()) {
         return true;
      }

      if (event.button() == 1) {
         return this.closeKeyboard();
      }

      if (event.button() != 0) {
         return super.mouseClicked(event, bl);
      }

      if (this.dialogCloseAt(event.x(), event.y())) {
         return this.closeKeyboard();
      }

      int suggestion = this.suggestionAt(event.x(), event.y());
      if (suggestion >= 0) {
         return this.acceptSuggestion(suggestion);
      }

      int index = this.slotAt(event.x(), event.y());
      if (index < 0) {
         return super.mouseClicked(event, bl);
      }

      this.selected = index;
      this.selectedPrediction = -1;
      this.activate(this.slots.get(index));
      return true;
   }

   protected boolean moveSelection(int dx, int dy) {
      this.normalizeSelection();
      if (this.selectedPrediction >= 0) {
         return this.movePredictionSelection(dx, dy);
      }

      if (this.slots.isEmpty()) {
         return true;
      }

      KeyboardSlot<VitaKeyboardKey> current = this.slots.get(this.selected);
      boolean movingToPredictions = dy < 0
         && current.row == 0
         && this.visibleSuggestionCount() > 0;
      if (movingToPredictions) {
         return this.focusPredictionNear(this.centerX(current));
      }

      int next = this.findDirectionalSlot(current, dx, dy);
      return next < 0 ? true : this.focusSlot(next);
   }

   private boolean movePredictionSelection(int dx, int dy) {
      int count = this.visibleSuggestionCount();
      if (count == 0) {
         this.selectedPrediction = -1;
         return this.moveSelection(dx, dy);
      }

      if (dx != 0) {
         int next = Math.max(0, Math.min(count - 1, this.selectedPrediction + Integer.signum(dx)));
         return this.focusPrediction(next);
      }

      if (dy > 0) {
         return this.focusSlot(this.nearestTopSlot(this.suggestionCenterX(this.selectedPrediction, count)));
      }

      return true;
   }

   private int findDirectionalSlot(KeyboardSlot<VitaKeyboardKey> current, int dx, int dy) {
      if (dx == 0 && dy == 0) {
         return -1;
      }

      double currentX = this.centerX(current);
      double currentY = this.centerY(current);
      double bestScore = Double.MAX_VALUE;
      int bestIndex = -1;

      for (int i = 0; i < this.slots.size(); i++) {
         if (i == this.selected) {
            continue;
         }

         KeyboardSlot<VitaKeyboardKey> candidate = this.slots.get(i);
         double deltaX = this.centerX(candidate) - currentX;
         double deltaY = this.centerY(candidate) - currentY;
         double primary;
         double secondary;
         if (dx != 0) {
            primary = deltaX * Integer.signum(dx);
            secondary = Math.abs(deltaY);
            if (primary <= 0.0 || secondary > Math.max(current.height, candidate.height) * HORIZONTAL_ROW_TOLERANCE) {
               continue;
            }
         } else {
            primary = deltaY * Integer.signum(dy);
            secondary = Math.abs(deltaX);
            if (primary <= 0.0) {
               continue;
            }
         }

         double score = primary + secondary * CROSS_AXIS_WEIGHT;
         if (score < bestScore) {
            bestScore = score;
            bestIndex = i;
         }
      }

      return bestIndex;
   }

   protected boolean activateSelected() {
      this.normalizeSelection();
      if (this.selectedPrediction >= 0) {
         return this.acceptSuggestion(this.selectedPrediction);
      }

      this.activate(this.slots.get(this.selected));
      return true;
   }

   private void activate(KeyboardSlot<VitaKeyboardKey> slot) {
      switch (slot.kind) {
         case CHAR -> this.typeCharacter(this.keyLabel(slot.row, slot.col));
         case SYMBOL_CHAR -> this.typeSymbol(this.symbol(slot));
         case NUMBER_CHAR -> this.typeSymbol(this.number(slot));
         case SHIFT -> this.toggleCaps();
         case BACKSPACE -> this.backspace();
         case CLOSE, ENTER -> this.closeKeyboard();
         case SYMBOLS -> this.togglePage(KeyboardPage.SYMBOLS);
         case QUESTION -> this.typeSymbol("?");
         case CURSOR_LEFT -> this.sendKey(LEFT_KEY);
         case SPACE -> this.typeText(" ");
         case CURSOR_RIGHT -> this.sendKey(RIGHT_KEY);
         case EXCLAMATION -> this.typeSymbol("!");
         case ACCENTS -> this.togglePage(KeyboardPage.ACCENTS);
         case PAGE_UP -> this.changeSymbolPage(-1);
         case PAGE_DOWN -> this.changeSymbolPage(1);
      }
   }

   private void changeSymbolPage(int amount) {
      this.symbolPage = Math.floorMod(this.symbolPage + amount, this.symbolPageCount());
      this.playAction();
   }

   protected void setPage(KeyboardPage page) {
      boolean rebuild = (this.page == KeyboardPage.SYMBOLS) != (page == KeyboardPage.SYMBOLS);
      super.setPage(page);
      if (!rebuild) {
         return;
      }

      this.slots.clear();
      this.buildSlots();
      this.selectedPrediction = -1;
      this.selected = this.slotForKey(VitaKeyboardKey.SYMBOLS);
   }

   private int slotForKey(VitaKeyboardKey key) {
      for (int i = 0; i < this.slots.size(); i++) {
         if (this.slots.get(i).kind == key) {
            return i;
         }
      }

      return 0;
   }

   private boolean typeCharacter(String value) {
      boolean typed = this.typeText(value);
      if (this.caps && !this.capsLock) {
         this.caps = false;
      }

      return typed;
   }

   protected boolean toggleCaps() {
      long now = System.currentTimeMillis();
      if (this.capsLock) {
         this.capsLock = false;
         this.lastCapsActivation = 0L;
         return super.toggleCaps();
      }

      if (this.caps && now - this.lastCapsActivation <= CAPS_LOCK_INTERVAL) {
         this.capsLock = true;
         this.playAction();
         return true;
      }

      this.lastCapsActivation = now;
      return super.toggleCaps();
   }

   protected void normalizeSelection() {
      this.selected = Math.max(0, Math.min(this.selected, this.slots.size() - 1));
      int count = this.visibleSuggestionCount();
      if (count == 0) {
         this.selectedPrediction = -1;
      } else if (this.selectedPrediction >= count) {
         this.selectedPrediction = count - 1;
      }
   }

   private boolean focusSlot(int index) {
      if (index < 0 || index >= this.slots.size()) {
         return true;
      }

      boolean changed = this.selected != index || this.selectedPrediction >= 0;
      this.selected = index;
      this.selectedPrediction = -1;
      if (changed) {
         this.playFocus();
      }

      return true;
   }

   private boolean focusPrediction(int index) {
      int count = this.visibleSuggestionCount();
      if (index < 0 || index >= count) {
         return true;
      }

      if (this.selectedPrediction != index) {
         this.selectedPrediction = index;
         this.playFocus();
      }

      return true;
   }

   private boolean focusPredictionNear(double x) {
      int count = this.visibleSuggestionCount();
      if (count == 0) {
         return true;
      }

      return this.focusPrediction(this.suggestionIndexNear(x, count));
   }

   private int nearestTopSlot(double x) {
      int nearest = 0;
      double nearestDistance = Double.MAX_VALUE;
      for (int i = 0; i < this.slots.size(); i++) {
         KeyboardSlot<VitaKeyboardKey> slot = this.slots.get(i);
         if (slot.row != 0) {
            continue;
         }

         double distance = Math.abs(this.centerX(slot) - x);
         if (distance < nearestDistance) {
            nearestDistance = distance;
            nearest = i;
         }
      }

      return nearest;
   }

   private double centerX(KeyboardSlot<VitaKeyboardKey> slot) {
      return slot.x + slot.width / 2.0;
   }

   private double centerY(KeyboardSlot<VitaKeyboardKey> slot) {
      return slot.y + slot.height / 2.0;
   }
}
