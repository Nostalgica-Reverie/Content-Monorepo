package creepereater.l4jaddons.client.features.sharedkeyboard;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11
import net.minecraft.client.input.KeyEvent;

public abstract class PredictiveKeyboardScreen<T> extends SkinnedKeyboardScreen<T> {
   private static final int BACKSPACE_KEY = 259;
   protected static final int MAX_PREDICTIONS = 5;
   protected int selectedPrediction = -1;
   private String cachedText = "";
   private int cachedCursor = -1;
   private KeyboardPredictor.PredictionSet cachedPredictions = KeyboardPredictor.PredictionSet.EMPTY;
   private boolean predictorReady;

   protected PredictiveKeyboardScreen(
      Screen parent,
      Supplier<GuiEventListener> listenerSupplier,
      KeyboardLayout keyLayout,
      SmoothTextRenderer text,
      KeyboardSoundSet sounds,
      long openDuration,
      long closeDuration,
      double baseWidth,
      double baseHeight
   ) {
      super(parent, listenerSupplier, keyLayout, text, sounds, openDuration, closeDuration, baseWidth, baseHeight);
   }

   protected final void beforeBuildSlots() {
      KeyboardPredictor.warm();
   }

   protected final KeyboardPredictor.PredictionSet currentPredictions() {
      KeyboardInput.InputState state = this.input.read();
      boolean ready = KeyboardPredictor.ready();
      if (!ready) {
         this.predictorReady = false;
         this.cachedPredictions = KeyboardPredictor.PredictionSet.EMPTY;
         return this.cachedPredictions;
      }

      if (!this.predictorReady || this.cachedCursor != state.cursor() || !this.cachedText.equals(state.text())) {
         this.predictorReady = true;
         this.cachedText = state.text();
         this.cachedCursor = state.cursor();
         this.cachedPredictions = KeyboardPredictor.suggest(state.text(), state.cursor());
      }

      return this.cachedPredictions;
   }

   protected final int selectedPrediction() {
      return this.selectedPrediction;
   }

   protected final boolean acceptPrediction(int index) {
      KeyboardPredictor.PredictionSet predictions = this.currentPredictions();
      if (predictions.isEmpty() || index < 0 || index >= predictions.suggestions().size()) {
         return true;
      }

      GuiEventListener target = this.target();
      if (target == null) {
         return true;
      }

      String current = predictions.text().substring(predictions.start(), predictions.cursor());
      String suggestion = this.matchSuggestionCase(current, predictions.suggestions().get(index));
      if (suggestion.equals(current)) {
         return true;
      }

      this.input.focusTarget(target);
      int length = predictions.cursor() - predictions.start();
      for (int i = 0; i < length; i++) {
         //? if >=1.21.11 {
         target.keyPressed(new KeyEvent(BACKSPACE_KEY, 0, 0));
         //?} else {
         /*target.keyPressed(BACKSPACE_KEY, 0, 0);
         *///?}
      }

      this.input.setShadow(new KeyboardInput.InputState(
         predictions.text().substring(0, predictions.start()) + predictions.text().substring(predictions.cursor()),
         predictions.start()
      ));
      this.selectedPrediction = -1;
      return this.typeText(suggestion);
   }

   protected final String matchSuggestionCase(String current, String suggestion) {
      if (current.isEmpty()) {
         return suggestion;
      }

      if (current.equals(current.toUpperCase(Locale.ROOT))) {
         return suggestion.toUpperCase(Locale.ROOT);
      }

      if (Character.isUpperCase(current.charAt(0)) && current.substring(1).equals(current.substring(1).toLowerCase(Locale.ROOT))) {
         return suggestion.substring(0, 1).toUpperCase(Locale.ROOT) + suggestion.substring(1);
      }

      return suggestion;
   }
}
