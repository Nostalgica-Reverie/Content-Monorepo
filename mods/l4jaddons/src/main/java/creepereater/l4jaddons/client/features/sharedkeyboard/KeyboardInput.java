package creepereater.l4jaddons.client.features.sharedkeyboard;

import creepereater.l4jaddons.client.mixin.keyboard.AbstractSignEditScreenAccessor;
import creepereater.l4jaddons.client.mixin.keyboard.TextFieldHelperAccessor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
//? if >=1.21.11
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
//? if >=1.21.11
import net.minecraft.client.input.CharacterEvent;
//? if >=1.21.11
import net.minecraft.client.input.KeyEvent;

public final class KeyboardInput {
   private final Supplier<GuiEventListener> targetSupplier;
   private final Supplier<Screen> parentSupplier;
   private InputState shadow;

   public KeyboardInput(Supplier<GuiEventListener> targetSupplier, Supplier<Screen> parentSupplier) {
      this.targetSupplier = targetSupplier;
      this.parentSupplier = parentSupplier;
   }

   public GuiEventListener target() {
      return this.targetSupplier.get();
   }

   public void focusTarget(GuiEventListener target) {
      Screen parent = this.parentSupplier.get();
      if (parent != null) {
         parent.setFocused(target);
      }

      target.setFocused(true);
   }

   public boolean type(String text) {
      if (text.isEmpty()) {
         return true;
      }

      GuiEventListener target = this.target();
      if (target == null) {
         return false;
      }

      InputState state = this.read();
      this.focusTarget(target);
      //? if >=1.21.11 {
      text.codePoints().forEach(codepoint -> target.charTyped(new CharacterEvent(codepoint)));
      //?} else {
      /*text.chars().forEach(character -> target.charTyped((char)character, 0));
      *///?}
      this.updateShadowInsert(text, state);
      return true;
   }

   public boolean sendTargetKey(int key) {
      GuiEventListener target = this.target();
      if (target == null) {
         return false;
      }

      InputState state = this.read();
      this.focusTarget(target);
      //? if >=1.21.11 {
      target.keyPressed(new KeyEvent(key, 0, 0));
      //?} else {
      /*target.keyPressed(key, 0, 0);
      *///?}
      this.updateShadowFor(key, state);
      return true;
   }

   public boolean sendKey(int key) {
      GuiEventListener target = this.target();
      Screen parent = this.parentSupplier.get();
      if (target == null && parent == null) {
         return false;
      }

      InputState state = this.read();
      //? if >=1.21.11
      KeyEvent event = new KeyEvent(key, 0, 0);
      boolean handled = false;
      if (target != null) {
         this.focusTarget(target);
         //? if >=1.21.11 {
         handled = target.keyPressed(event);
         //?} else {
         /*handled = target.keyPressed(key, 0, 0);
         *///?}
      }

      if (!handled && parent != null) {
         //? if >=1.21.11 {
         parent.keyPressed(event);
         //?} else {
         /*parent.keyPressed(key, 0, 0);
         *///?}
      }

      this.updateShadowFor(key, state);
      return true;
   }

   public String readTargetText() {
      GuiEventListener target = this.target();
      if (target == null) {
         return "";
      }

      if (target instanceof EditBox editBox) {
         return editBox.getValue();
      }

      return target instanceof MultiLineEditBox editBox ? this.invokeTextGetter(editBox) : this.invokeTextGetter(target);
   }

   public InputState read() {
      InputState state = this.readBase();
      if (this.shadow == null) {
         return state;
      }

      if (!this.shadow.text().equals(state.text())) {
         this.shadow = null;
         return state;
      }

      return new InputState(state.text(), this.clampCursor(this.shadow.cursor(), state.text()));
   }

   public InputView view(int maxWidth, int size, TextMeasurer measurer) {
      InputState state = this.read();
      String value = state.text().replace('\n', ' ');
      int cursor = Math.max(0, Math.min(state.cursor(), value.length()));
      int start = 0;

      while (cursor > start && measurer.advance(value.substring(start, cursor), size) > maxWidth) {
         start++;
      }

      int end = start;
      while (end < value.length() && measurer.advance(value.substring(start, end + 1), size) <= maxWidth) {
         end++;
      }

      return new InputView(value.substring(start, end), Math.max(0, cursor - start));
   }

   public void setShadow(InputState shadow) {
      this.shadow = shadow;
   }

   public void updateShadowCursor(int delta) {
      this.updateShadowCursor(delta, this.read());
   }

   private void updateShadowCursor(int delta, InputState state) {
      this.shadow = new InputState(state.text(), this.clampCursor(state.cursor() + delta, state.text()));
   }

   public void updateShadowInsert(String value) {
      this.updateShadowInsert(value, this.read());
   }

   private void updateShadowInsert(String value, InputState state) {
      int cursor = this.clampCursor(state.cursor(), state.text());
      String text = state.text();
      this.shadow = new InputState(text.substring(0, cursor) + value + text.substring(cursor), cursor + value.length());
   }

   public void updateShadowBackspace() {
      this.updateShadowBackspace(this.read());
   }

   private void updateShadowBackspace(InputState state) {
      int cursor = this.clampCursor(state.cursor(), state.text());
      if (cursor > 0 && !state.text().isEmpty()) {
         String text = state.text();
         this.shadow = new InputState(text.substring(0, cursor - 1) + text.substring(cursor), cursor - 1);
      } else {
         this.shadow = state;
      }
   }

   private void updateShadowFor(int key) {
      this.updateShadowFor(key, this.read());
   }

   private void updateShadowFor(int key, InputState state) {
      if (key == 262 || key == 263) {
         this.updateShadowCursor(key == 263 ? -1 : 1, state);
      } else if (key == 259) {
         this.updateShadowBackspace(state);
      }
   }

   public int clampCursor(int cursor, String text) {
      int length = text == null ? 0 : text.replace('\n', ' ').length();
      return Math.max(0, Math.min(cursor, length));
   }

   private InputState readBase() {
      InputState parentState = this.readParentInput();
      if (parentState != null) {
         return parentState;
      }

      GuiEventListener target = this.target();
      if (target != null) {
         String text = this.readTargetText();
         Integer cursor = this.readTargetCursor(target);
         if (cursor != null) {
            return new InputState(text, this.clampCursor(cursor, text));
         }

         if (!text.isEmpty()) {
            return new InputState(text, text.length());
         }
      }

      return new InputState("", 0);
   }

   private Integer readTargetCursor(GuiEventListener target) {
      Integer cursor = this.invokeIntGetter(target, "getCursorPosition", "getCursorPos", "getCursor");
      if (cursor != null) {
         return this.clampCursor(cursor, this.readTargetText());
      }

      cursor = this.invokeIntField(target, "cursorPos", "cursorPosition", "cursor");
      return cursor == null ? null : this.clampCursor(cursor, this.readTargetText());
   }

   private InputState readParentInput() {
      Screen parent = this.parentSupplier.get();
      if (parent instanceof AbstractSignEditScreen signScreen) {
         return this.readSignInput(signScreen);
      }

      //? if >=1.21.11 {
      if (parent instanceof BookSignScreen bookSignScreen) {
         return this.readBookSignInput(bookSignScreen);
      }
      //?}

      return parent instanceof BookEditScreen bookEditScreen ? this.readBookPageInput(bookEditScreen) : null;
   }

   private InputState readSignInput(AbstractSignEditScreen screen) {
      AbstractSignEditScreenAccessor accessor = (AbstractSignEditScreenAccessor)screen;
      TextFieldHelper helper = accessor.l4jaddons$getSignField();
      String text = helper == null ? null : ((TextFieldHelperAccessor)helper).l4jaddons$getMessageFn().get();
      Integer cursor = helper == null ? null : helper.getCursorPos();
      if (text != null) {
         return new InputState(text, this.clampCursor(cursor == null ? text.length() : cursor, text));
      }

      String[] messages = accessor.l4jaddons$getMessages();
      int line = accessor.l4jaddons$getLine();
      if (messages != null && line >= 0 && line < messages.length) {
         text = messages[line] == null ? "" : messages[line];
         return new InputState(text, this.clampCursor(cursor == null ? text.length() : cursor, text));
      }

      return null;
   }

   //? if >=1.21.11 {
   private InputState readBookSignInput(BookSignScreen screen) {
      EditBox titleBox = this.invokeField(screen, EditBox.class, "titleBox");
      if (titleBox != null) {
         String text = titleBox.getValue();
         return new InputState(text, this.clampCursor(titleBox.getCursorPosition(), text));
      }

      String text = this.invokeField(screen, String.class, "titleValue");
      return text == null ? null : new InputState(text, text.length());
   }

   private InputState readBookPageInput(BookEditScreen screen) {
      MultiLineEditBox page = this.invokeField(screen, MultiLineEditBox.class, "page");
      if (page == null) {
         return null;
      }

      String text = this.invokeTextGetter(page);
      Integer cursor = this.invokeIntGetter(page, "getCursorPosition", "getCursorPos", "getCursor");
      if (cursor == null) {
         cursor = this.invokeIntField(page, "cursorPos", "cursorPosition", "cursor");
      }

      return new InputState(text, this.clampCursor(cursor == null ? text.length() : cursor, text));
   }
   //?} else {
   /*private InputState readBookPageInput(BookEditScreen screen) {
      boolean signing = Boolean.TRUE.equals(this.invokeField(screen, Boolean.class, "isSigning"));
      TextFieldHelper helper = this.invokeField(screen, TextFieldHelper.class, signing ? "titleEdit" : "pageEdit");
      if (helper == null) {
         return null;
      }

      String text = ((TextFieldHelperAccessor)helper).l4jaddons$getMessageFn().get();
      return new InputState(text, this.clampCursor(helper.getCursorPos(), text));
   }
   *///?}

   private String invokeTextGetter(Object target) {
      try {
         Method method = target.getClass().getMethod("getValue");
         return method.invoke(target) instanceof String text ? text : "";
      } catch (ReflectiveOperationException ignored) {
         return "";
      }
   }

   private Integer invokeIntGetter(Object target, String... names) {
      for (String name : names) {
         try {
            Method method = target.getClass().getMethod(name);
            if (method.invoke(target) instanceof Number number) {
               return number.intValue();
            }
         } catch (ReflectiveOperationException ignored) {
         }
      }

      return null;
   }

   private Integer invokeIntField(Object target, String... names) {
      for (String name : names) {
         try {
            Field field = findField(target.getClass(), name);
            if (field != null) {
               field.setAccessible(true);
               if (field.get(target) instanceof Number number) {
                  return number.intValue();
               }
            }
         } catch (ReflectiveOperationException ignored) {
         }
      }

      return null;
   }

   private <T> T invokeField(Object target, Class<T> type, String name) {
      try {
         Field field = findField(target.getClass(), name);
         if (field == null) {
            return null;
         }

         field.setAccessible(true);
         Object value = field.get(target);
         return type.isInstance(value) ? type.cast(value) : null;
      } catch (ReflectiveOperationException ignored) {
         return null;
      }
   }

   private static Field findField(Class<?> type, String name) {
      for (Class<?> current = type; current != null; current = current.getSuperclass()) {
         try {
            return current.getDeclaredField(name);
         } catch (NoSuchFieldException ignored) {
         }
      }

      return null;
   }

   public interface TextMeasurer {
      int advance(String value, int size);
   }

   public record InputState(String text, int cursor) {
   }

   public record InputView(String text, int cursor) {
   }
}
