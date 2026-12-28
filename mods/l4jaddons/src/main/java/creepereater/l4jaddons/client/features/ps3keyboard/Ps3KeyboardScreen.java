package creepereater.l4jaddons.client.features.ps3keyboard;

import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardFrame;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPage;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardPredictor;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardRect;
import creepereater.l4jaddons.client.features.sharedkeyboard.KeyboardSlot;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

public final class Ps3KeyboardScreen extends Ps3KeyboardSkin {
   private static final int SLOT_SYMBOLS = MAIN_ROWS * MAIN_COLS;
   private static final int SLOT_ACCENTS = SLOT_SYMBOLS + 1;
   private static final int SLOT_CAPS = SLOT_ACCENTS + 1;
   private static final int SLOT_BACKSPACE = SLOT_CAPS + 1;
   private static final int SLOT_SPACE = SLOT_BACKSPACE + 1;
   private static final int SLOT_NAV_UP = SLOT_SPACE + 1;
   private static final int SLOT_NAV_DOWN = SLOT_NAV_UP + 1;
   private static final int SLOT_NAV_LEFT = SLOT_NAV_DOWN + 1;
   private static final int SLOT_NAV_RIGHT = SLOT_NAV_LEFT + 1;
   private static final int SLOT_MODE = SLOT_NAV_RIGHT + 1;
   private static final int SLOT_ENTER = SLOT_MODE + 1;
   private static final Ps3KeyboardKey[] UTILITY_ORDER = {
      Ps3KeyboardKey.SYMBOLS,
      Ps3KeyboardKey.ACCENTS,
      Ps3KeyboardKey.CAPS,
      Ps3KeyboardKey.BACKSPACE,
      Ps3KeyboardKey.SPACE
   };
   private static final Ps3KeyboardKey[] NAVIGATION_ORDER = {
      Ps3KeyboardKey.NAV_UP,
      Ps3KeyboardKey.NAV_DOWN,
      Ps3KeyboardKey.NAV_LEFT,
      Ps3KeyboardKey.NAV_RIGHT,
      Ps3KeyboardKey.MODE,
      Ps3KeyboardKey.ENTER
   };
   private static final int[] UTILITY_SLOTS = {
      SLOT_SYMBOLS,
      SLOT_SYMBOLS,
      SLOT_ACCENTS,
      SLOT_CAPS,
      SLOT_BACKSPACE,
      SLOT_BACKSPACE,
      SLOT_SPACE,
      SLOT_SPACE,
      SLOT_SPACE
   };
   private static final int[] NAVIGATION_SLOTS = {
      SLOT_NAV_UP,
      SLOT_NAV_DOWN,
      SLOT_NAV_LEFT,
      SLOT_NAV_RIGHT,
      SLOT_MODE,
      SLOT_MODE,
      SLOT_MODE,
      SLOT_MODE,
      SLOT_ENTER
   };

   private Ps3KeyboardScreen(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      super(parent, listenerSupplier);
   }

   public static Ps3KeyboardScreen create(Screen parent, Supplier<GuiEventListener> listenerSupplier) {
      return new Ps3KeyboardScreen(parent, listenerSupplier);
   }

   public boolean keyPressed(KeyEvent keyEvent) {
      if (!this.canInteract()) {
         return true;
      }

      if (keyEvent.key() == 258) {
         return this.acceptPrediction(this.selectedPrediction >= 0 ? this.selectedPrediction : 0);
      }

      return this.handleCommonKeyPressed(keyEvent) || super.keyPressed(keyEvent);
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean bl) {
      if (!this.canInteract()) {
         return true;
      } else if (event.button() == 1) {
         this.closeKeyboard();
         return true;
      } else if (event.button() != 0) {
         return super.mouseClicked(event, bl);
      } else {
         int prediction = this.predictionAt(event.x(), event.y());
         if (prediction >= 0) {
            this.selectedPrediction = prediction;
            return this.acceptPrediction(prediction);
         }

         int index = this.slotAt(event.x(), event.y());
         if (index < 0) {
            return super.mouseClicked(event, bl);
         } else {
            this.selected = index;
            this.selectedPrediction = -1;
            this.activate(this.slots.get(index));
            return true;
         }
      }
   }

   protected boolean moveSelection(int dx, int dy) {
      this.normalizeSelection();
      if (this.selectedPrediction >= 0) {
         return this.movePredictionSelection(dx, dy);
      }

      if (dx != 0) {
         return this.moveKeyHorizontal(dx);
      }

      return dy != 0 ? this.moveKeyVertical(dy) : true;
   }

   private boolean movePredictionSelection(int dx, int dy) {
      int count = this.visiblePredictionCount();
      if (count == 0) {
         this.selectedPrediction = -1;
         return this.moveSelection(dx, dy);
      } else if (dy < 0) {
         return this.focusPrediction(this.selectedPrediction - 1);
      } else if (dy > 0) {
         return this.focusPrediction(this.selectedPrediction + 1);
      } else if (dx < 0) {
         return this.focusSlot(this.nearestSlotForPrediction(this.selectedPrediction));
      } else {
         return true;
      }
   }

   private boolean moveKeyHorizontal(int step) {
      KeyboardSlot<Ps3KeyboardKey> slot = this.slots.get(this.selected);
      if (slot.kind == Ps3KeyboardKey.CHAR) {
         if (step < 0) {
            return slot.col > 0 ? this.focusSlot(this.charIndex(slot.row, slot.col - 1)) : true;
         }

         return slot.col < MAIN_COLS - 1 ? this.focusSlot(this.charIndex(slot.row, slot.col + 1)) : this.focusPredictionNear(slot);
      }

      if (slot.kind.isUtility()) {
         if (step > 0 && slot.kind == Ps3KeyboardKey.SPACE) {
            return this.focusPredictionNear(slot);
         }

         return this.focusKind(this.stepKind(slot.kind, UTILITY_ORDER, step));
      }

      if (step < 0 && slot.kind == Ps3KeyboardKey.NAV_UP) {
         return true;
      }

      if (step > 0 && slot.kind == Ps3KeyboardKey.ENTER) {
         return true;
      }

      return this.focusKind(this.stepKind(slot.kind, NAVIGATION_ORDER, step));
   }

   private boolean moveKeyVertical(int step) {
      KeyboardSlot<Ps3KeyboardKey> slot = this.slots.get(this.selected);
      if (slot.kind == Ps3KeyboardKey.CHAR) {
         if (step < 0) {
            return slot.row > 0 ? this.focusSlot(this.charIndex(slot.row - 1, slot.col)) : true;
         }

         return slot.row < MAIN_ROWS - 1 ? this.focusSlot(this.charIndex(slot.row + 1, slot.col)) : this.focusSlot(UTILITY_SLOTS[slot.col]);
      }

      if (step < 0) {
         return slot.kind.isUtility()
            ? this.focusSlot(this.charIndex(MAIN_ROWS - 1, slot.kind.utilityColumn()))
            : this.focusSlot(UTILITY_SLOTS[slot.kind.navigationColumn()]);
      }

      return slot.kind.isUtility() ? this.focusSlot(NAVIGATION_SLOTS[slot.kind.utilityColumn()]) : true;
   }

   protected boolean activateSelected() {
      this.normalizeSelection();
      if (this.selectedPrediction >= 0) {
         return this.acceptPrediction(this.selectedPrediction);
      } else {
         this.activate(this.slots.get(this.selected));
         return true;
      }
   }

   private void activate(KeyboardSlot<Ps3KeyboardKey> slot) {
      switch (slot.kind) {
         case CHAR -> this.typeText(this.keyLabel(slot.row, slot.col));
         case SYMBOLS -> this.togglePage(KeyboardPage.SYMBOLS);
         case ACCENTS -> this.togglePage(KeyboardPage.ACCENTS);
         case CAPS -> this.toggleCaps();
         case BACKSPACE -> this.backspace();
         case SPACE -> this.typeText(" ");
         case NAV_UP -> this.sendKey(265);
         case NAV_DOWN -> this.sendKey(264);
         case NAV_LEFT -> this.sendKey(263);
         case NAV_RIGHT -> this.sendKey(262);
         case MODE -> this.cyclePage();
         case ENTER -> this.closeKeyboard();
      }
   }

   protected void normalizeSelection() {
      this.selected = Math.max(0, Math.min(this.selected, this.slots.size() - 1));
      int count = this.visiblePredictionCount();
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

      boolean changed = this.selectedPrediction >= 0 || this.selected != index;
      this.selected = index;
      this.selectedPrediction = -1;
      if (changed) {
         this.playFocus();
      }

      return true;
   }

   private boolean focusPrediction(int index) {
      int count = this.visiblePredictionCount();
      if (count == 0) {
         this.selectedPrediction = -1;
         return true;
      }

      int next = Math.max(0, Math.min(index, count - 1));
      boolean changed = this.selectedPrediction != next;
      this.selectedPrediction = next;
      if (changed) {
         this.playFocus();
      }

      return true;
   }

   private boolean focusPredictionNear(KeyboardSlot<Ps3KeyboardKey> from) {
      KeyboardPredictor.PredictionSet predictions = this.currentPredictions();
      if (predictions.isEmpty()) {
         return true;
      }

      KeyboardFrame layout = this.layout();
      KeyboardRect window = this.scale(layout, PREDICTION_X, PREDICTION_Y, PREDICTION_WIDTH, PREDICTION_HEIGHT);
      KeyboardRect rect = this.scale(layout, from);
      int fromCenterY = rect.y + rect.height / 2;
      int size = this.predictionTextSize(layout);
      int count = this.visiblePredictionCount(layout, window, predictions.suggestions().size(), size);
      if (count == 0) {
         return true;
      }

      int best = 0;
      int bestDistance = Integer.MAX_VALUE;

      for (int i = 0; i < count; i++) {
         KeyboardRect row = this.predictionRow(layout, window, i, size);
         int distance = Math.abs(row.y + row.height / 2 - fromCenterY);
         if (distance < bestDistance) {
            bestDistance = distance;
            best = i;
         }
      }

      return this.focusPrediction(best);
   }

   private int visiblePredictionCount() {
      KeyboardPredictor.PredictionSet predictions = this.currentPredictions();
      if (predictions.isEmpty()) {
         return 0;
      }

      KeyboardFrame layout = this.layout();
      KeyboardRect window = this.scale(layout, PREDICTION_X, PREDICTION_Y, PREDICTION_WIDTH, PREDICTION_HEIGHT);
      int size = this.predictionTextSize(layout);
      return this.visiblePredictionCount(layout, window, predictions.suggestions().size(), size);
   }

   private int nearestSlotForPrediction(int prediction) {
      KeyboardFrame layout = this.layout();
      KeyboardRect window = this.scale(layout, PREDICTION_X, PREDICTION_Y, PREDICTION_WIDTH, PREDICTION_HEIGHT);
      int size = this.predictionTextSize(layout);
      KeyboardRect row = this.predictionRow(layout, window, prediction, size);
      int rowCenterY = row.y + row.height / 2;
      double bestScore = Double.MAX_VALUE;
      int best = this.selected;

      for (int i = 0; i < this.slots.size(); i++) {
         KeyboardRect rect = this.scale(layout, this.slots.get(i));
         if (rect.x >= row.x) {
            continue;
         }

         int centerX = rect.x + rect.width / 2;
         int centerY = rect.y + rect.height / 2;
         double score = Math.abs(centerY - rowCenterY) * 1000.0 + Math.abs(centerX - row.x);
         if (score < bestScore) {
            bestScore = score;
            best = i;
         }
      }

      return best;
   }

   private int charIndex(int row, int col) {
      return row * MAIN_COLS + col;
   }

   private boolean focusKind(Ps3KeyboardKey kind) {
      return this.focusSlot(this.slotIndex(kind));
   }

   private int slotIndex(Ps3KeyboardKey kind) {
      return switch (kind) {
         case SYMBOLS -> SLOT_SYMBOLS;
         case ACCENTS -> SLOT_ACCENTS;
         case CAPS -> SLOT_CAPS;
         case BACKSPACE -> SLOT_BACKSPACE;
         case SPACE -> SLOT_SPACE;
         case NAV_UP -> SLOT_NAV_UP;
         case NAV_DOWN -> SLOT_NAV_DOWN;
         case NAV_LEFT -> SLOT_NAV_LEFT;
         case NAV_RIGHT -> SLOT_NAV_RIGHT;
         case MODE -> SLOT_MODE;
         case ENTER -> SLOT_ENTER;
         default -> this.selected;
      };
   }

   private Ps3KeyboardKey stepKind(Ps3KeyboardKey current, Ps3KeyboardKey[] order, int step) {
      int delta = Integer.signum(step);
      for (int i = 0; i < order.length; i++) {
         if (order[i] == current) {
            return order[Math.max(0, Math.min(i + delta, order.length - 1))];
         }
      }

      return current;
   }

}
