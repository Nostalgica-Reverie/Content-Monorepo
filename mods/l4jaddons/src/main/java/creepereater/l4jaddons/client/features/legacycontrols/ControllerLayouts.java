package creepereater.l4jaddons.client.features.legacycontrols;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import wily.legacy.Legacy4JClient;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.controller.ControllerBinding;
import wily.legacy.client.controller.LegacyKeyMapping;

public final class ControllerLayouts {
   private ControllerLayouts() {
   }

   public static ControllerLayouts.Layout detectLayout() {
      for (ControllerLayouts.Layout layout : ControllerLayouts.Layout.values()) {
         if (layout.matches()) {
            return layout;
         }
      }

      return ControllerLayouts.Layout.ONE;
   }

   public static boolean isSouthpaw() {
      Minecraft minecraft = Minecraft.getInstance();
      return has(minecraft.options.keyUp, ControllerBinding.RIGHT_STICK_UP)
         && has(minecraft.options.keyDown, ControllerBinding.RIGHT_STICK_DOWN)
         && has(minecraft.options.keyLeft, ControllerBinding.RIGHT_STICK_LEFT)
         && has(minecraft.options.keyRight, ControllerBinding.RIGHT_STICK_RIGHT);
   }

   public static void applyLayout(ControllerLayouts.Layout layout, boolean southpaw) {
      layout.apply();
      applySouthpaw(southpaw);
      KeyMapping.resetMapping();
   }

   public static void applySouthpaw(boolean southpaw) {
      Minecraft minecraft = Minecraft.getInstance();
      set(minecraft.options.keyUp, southpaw ? ControllerBinding.RIGHT_STICK_UP : ControllerBinding.LEFT_STICK_UP);
      set(minecraft.options.keyDown, southpaw ? ControllerBinding.RIGHT_STICK_DOWN : ControllerBinding.LEFT_STICK_DOWN);
      set(minecraft.options.keyLeft, southpaw ? ControllerBinding.RIGHT_STICK_LEFT : ControllerBinding.LEFT_STICK_LEFT);
      set(minecraft.options.keyRight, southpaw ? ControllerBinding.RIGHT_STICK_RIGHT : ControllerBinding.LEFT_STICK_RIGHT);
      save();
      KeyMapping.resetMapping();
   }

   private static boolean has(KeyMapping keyMapping, ControllerBinding<?> binding) {
      return LegacyKeyMapping.of(keyMapping).getBinding() == binding;
   }

   private static void set(KeyMapping keyMapping, ControllerBinding<?> binding) {
      LegacyKeyMapping.of(keyMapping).setBinding(binding);
   }

   private static void save() {
      LegacyOptions.CLIENT_STORAGE.save();
   }

   public static enum Layout {
      ONE(
         "l4jaddons.layout_1",
         ControllerBinding.DOWN_BUTTON,
         ControllerBinding.LEFT_TRIGGER,
         ControllerBinding.RIGHT_TRIGGER,
         ControllerBinding.LEFT_BUMPER,
         ControllerBinding.RIGHT_BUMPER,
         ControllerBinding.RIGHT_STICK_BUTTON,
         ControllerBinding.LEFT_STICK_BUTTON,
         ControllerBinding.DPAD_UP,
         ControllerBinding.DPAD_DOWN,
         ControllerBinding.DPAD_LEFT,
         ControllerBinding.DPAD_RIGHT
      ),
      TWO(
         "l4jaddons.layout_2",
         ControllerBinding.RIGHT_TRIGGER,
         ControllerBinding.RIGHT_BUMPER,
         ControllerBinding.LEFT_BUMPER,
         ControllerBinding.DPAD_LEFT,
         ControllerBinding.DPAD_RIGHT,
         ControllerBinding.LEFT_STICK_BUTTON,
         ControllerBinding.RIGHT_STICK_BUTTON,
         null,
         null,
         null,
         null
      ),
      THREE(
         "l4jaddons.layout_3",
         ControllerBinding.LEFT_BUMPER,
         ControllerBinding.RIGHT_BUMPER,
         ControllerBinding.DOWN_BUTTON,
         ControllerBinding.DPAD_LEFT,
         ControllerBinding.DPAD_RIGHT,
         ControllerBinding.LEFT_TRIGGER,
         ControllerBinding.LEFT_STICK_BUTTON,
         null,
         null,
         null,
         null
      );

      private final String key;
      private final ControllerBinding<?> jump;
      private final ControllerBinding<?> use;
      private final ControllerBinding<?> action;
      private final ControllerBinding<?> cycleLeft;
      private final ControllerBinding<?> cycleRight;
      private final ControllerBinding<?> sneak;
      private final ControllerBinding<?> thirdPerson;
      private final ControllerBinding<?> flyUp;
      private final ControllerBinding<?> flyDown;
      private final ControllerBinding<?> flyLeft;
      private final ControllerBinding<?> flyRight;

      private Layout(
         String key,
         ControllerBinding<?> jump,
         ControllerBinding<?> use,
         ControllerBinding<?> action,
         ControllerBinding<?> cycleLeft,
         ControllerBinding<?> cycleRight,
         ControllerBinding<?> sneak,
         ControllerBinding<?> thirdPerson,
         ControllerBinding<?> flyUp,
         ControllerBinding<?> flyDown,
         ControllerBinding<?> flyLeft,
         ControllerBinding<?> flyRight
      ) {
         this.key = key;
         this.jump = jump;
         this.use = use;
         this.action = action;
         this.cycleLeft = cycleLeft;
         this.cycleRight = cycleRight;
         this.sneak = sneak;
         this.thirdPerson = thirdPerson;
         this.flyUp = flyUp;
         this.flyDown = flyDown;
         this.flyLeft = flyLeft;
         this.flyRight = flyRight;
      }

      public Component title() {
         return Component.translatable(this.key);
      }

      public ControllerBinding<?> jump() {
         return this.jump;
      }

      public ControllerBinding<?> use() {
         return this.use;
      }

      public ControllerBinding<?> action() {
         return this.action;
      }

      public ControllerBinding<?> cycleLeft() {
         return this.cycleLeft;
      }

      public ControllerBinding<?> cycleRight() {
         return this.cycleRight;
      }

      public ControllerBinding<?> sneak() {
         return this.sneak;
      }

      public ControllerBinding<?> thirdPerson() {
         return this.thirdPerson;
      }

      public boolean showsDpadFly() {
         return this.flyUp != null && this.flyDown != null && this.flyLeft != null && this.flyRight != null;
      }

      public boolean matches() {
         Minecraft minecraft = Minecraft.getInstance();
         return ControllerLayouts.has(minecraft.options.keyJump, this.jump)
            && ControllerLayouts.has(minecraft.options.keyUse, this.use)
            && ControllerLayouts.has(minecraft.options.keyAttack, this.action)
            && ControllerLayouts.has(minecraft.options.keyShift, this.sneak)
            && ControllerLayouts.has(minecraft.options.keyTogglePerspective, this.thirdPerson)
            && ControllerLayouts.has(minecraft.options.keyDrop, ControllerBinding.RIGHT_BUTTON)
            && ControllerLayouts.has(minecraft.options.keyInventory, ControllerBinding.UP_BUTTON)
            && ControllerLayouts.has(Legacy4JClient.keyCrafting, ControllerBinding.LEFT_BUTTON)
            && ControllerLayouts.has(Legacy4JClient.keyHostOptions, ControllerBinding.BACK)
            && ControllerLayouts.has(Legacy4JClient.keyCycleHeldLeft, this.cycleLeft)
            && ControllerLayouts.has(Legacy4JClient.keyCycleHeldRight, this.cycleRight)
            && ControllerLayouts.has(Legacy4JClient.keyFlyUp, this.flyUp)
            && ControllerLayouts.has(Legacy4JClient.keyFlyDown, this.flyDown)
            && ControllerLayouts.has(Legacy4JClient.keyFlyLeft, this.flyLeft)
            && ControllerLayouts.has(Legacy4JClient.keyFlyRight, this.flyRight);
      }

      public void apply() {
         Minecraft minecraft = Minecraft.getInstance();
         ControllerLayouts.set(minecraft.options.keyJump, this.jump);
         ControllerLayouts.set(minecraft.options.keyUse, this.use);
         ControllerLayouts.set(minecraft.options.keyAttack, this.action);
         ControllerLayouts.set(minecraft.options.keyShift, this.sneak);
         ControllerLayouts.set(minecraft.options.keyTogglePerspective, this.thirdPerson);
         ControllerLayouts.set(minecraft.options.keyDrop, ControllerBinding.RIGHT_BUTTON);
         ControllerLayouts.set(minecraft.options.keyInventory, ControllerBinding.UP_BUTTON);
         ControllerLayouts.set(Legacy4JClient.keyCrafting, ControllerBinding.LEFT_BUTTON);
         ControllerLayouts.set(Legacy4JClient.keyHostOptions, ControllerBinding.BACK);
         ControllerLayouts.set(Legacy4JClient.keyCycleHeldLeft, this.cycleLeft);
         ControllerLayouts.set(Legacy4JClient.keyCycleHeldRight, this.cycleRight);
         ControllerLayouts.set(Legacy4JClient.keyFlyUp, this.flyUp);
         ControllerLayouts.set(Legacy4JClient.keyFlyDown, this.flyDown);
         ControllerLayouts.set(Legacy4JClient.keyFlyLeft, this.flyLeft);
         ControllerLayouts.set(Legacy4JClient.keyFlyRight, this.flyRight);
         ControllerLayouts.save();
      }
   }
}
