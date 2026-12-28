package creepereater.l4jaddons.client.features.legacycontrols.screen;

import creepereater.l4jaddons.client.config.ControllerDiagramMode;
import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.features.legacycontrols.ControllerLayouts;
import creepereater.l4jaddons.client.features.legacycontrols.ControlsScreens;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.11
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import wily.factoryapi.base.client.FactoryGuiGraphics;
import wily.legacy.client.CommonColor;
import wily.legacy.client.LegacyOptions;
import wily.legacy.client.controller.ControllerBinding;
import wily.legacy.client.screen.LegacyScreen;
import wily.legacy.client.screen.TickBox;
import wily.legacy.util.LegacySprites;
import wily.legacy.util.client.LegacyFontUtil;

public final class ControllerLayoutScreen extends LegacyScreen {
   private static final int SCENE_WIDTH = 1280;
   private static final int SCENE_HEIGHT = 720;
   private static final int PANEL_SHIFT_Y = 4;
   private static final int PANEL_WIDTH = 480;
   private static final int PANEL_HEIGHT = 128;
   private static final int PANEL_X = (SCENE_WIDTH - PANEL_WIDTH) / 2;
   private static final int PANEL_Y = 194 + PANEL_SHIFT_Y;
   private static final int PANEL_TITLE_Y = PANEL_Y + 18;
   private static final int PANEL_BUTTON_WIDTH = 140;
   private static final int PANEL_BUTTON_HEIGHT = 40;
   private static final int PANEL_BUTTON_GAP = 10;
   private static final int PANEL_BUTTONS_WIDTH = PANEL_BUTTON_WIDTH * 3 + PANEL_BUTTON_GAP * 2;
   private static final int PANEL_BUTTON_X = PANEL_X + (PANEL_WIDTH - PANEL_BUTTONS_WIDTH) / 2;
   private static final int PANEL_BUTTON_Y = PANEL_Y + 40;
   private static final int OPTION_Y = PANEL_Y + 92;
   private static final int INVERT_X = PANEL_X + 22;
   private static final int SOUTHPAW_X = PANEL_X + 246;
   private static final int CONTROLLER_X = 448;
   private static final int CONTROLLER_Y = PANEL_Y + 144;
   private static final int CONTROLLER_WIDTH = 400;
   private static final int CONTROLLER_HEIGHT = 270;
   private static final int STEAM_DECK_WIDTH = 399;
   private static final int STEAM_DECK_HEIGHT = 186;
   private static final int STEAM_DECK_Y = CONTROLLER_Y + (CONTROLLER_HEIGHT - STEAM_DECK_HEIGHT) / 2;
   private static final int CONTROL_X_OFFSET = CONTROLLER_X - 448;
   private static final int CONTROL_Y_OFFSET = CONTROLLER_Y - 338;
   private static final int LINE_FILL = -1324273;
   private static final float TITLE_SCALE = 1.00F;
   private static final float LABEL_SCALE = 1.00F;
   private static final float BUTTON_TEXT_SCALE = 1.00F;
   private static final Identifier XBOX_360_CONTROLLER = Identifier.fromNamespaceAndPath("l4jaddons", "textures/gui/controls/controller.png");
   private static final Identifier XBOX_ONE_CONTROLLER = Identifier.fromNamespaceAndPath("l4jaddons", "textures/gui/controls/controller_xbox_one.png");
   private static final Identifier PS3_CONTROLLER = Identifier.fromNamespaceAndPath("l4jaddons", "textures/gui/controls/controller_ps3.png");
   private static final Identifier PS4_CONTROLLER = Identifier.fromNamespaceAndPath("l4jaddons", "textures/gui/controls/controller_ps4.png");
   private static final Identifier STEAM_DECK_CONTROLLER = Identifier.fromNamespaceAndPath("l4jaddons", "textures/gui/controls/controller-deck.png");
   private final List<ControllerLayoutScreen.LayoutButton> layoutButtons = new ArrayList<>();
   private ControllerLayouts.Layout layout = ControllerLayouts.detectLayout();
   private TickBox invertBox;
   private TickBox southpawBox;
   private float scale;
   private int originX;
   private int originY;

   public ControllerLayoutScreen(Screen parent) {
      super(parent, Component.translatable("controls.title"));
   }

   protected void init() {
      super.init();
      this.layoutButtons.clear();
      this.updateScene();
      this.addLayoutButton(ControllerLayouts.Layout.ONE, 0);
      this.addLayoutButton(ControllerLayouts.Layout.TWO, 1);
      this.addLayoutButton(ControllerLayouts.Layout.THREE, 2);
      this.invertBox = (TickBox)this.addRenderableWidget(
         new TickBox(
            this.sceneX(INVERT_X),
            this.sceneY(OPTION_Y),
            this.sceneSize(174),
            (Boolean)LegacyOptions.invertYController.get(),
            b -> Component.translatable("legacy.options.invertYController"),
            b -> null,
            box -> {
               LegacyOptions.invertYController.set(box.selected);
               LegacyOptions.CLIENT_STORAGE.save();
            }
         )
      );
      this.southpawBox = (TickBox)this.addRenderableWidget(
         new TickBox(
            this.sceneX(SOUTHPAW_X),
            this.sceneY(OPTION_Y),
            this.sceneSize(170),
            ControllerLayouts.isSouthpaw(),
            b -> Component.translatable("l4jaddons.southpaw"),
            b -> null,
            box -> ControllerLayouts.applySouthpaw(box.selected)
         )
      );
      this.setInitialFocus((GuiEventListener)this.layoutButtons.get(this.layout.ordinal()));
   }

   public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
      //? if <1.21.11
      //this.renderBackground(graphics, mouseX, mouseY, delta);
      ControllerLayouts.Layout preview = this.previewLayout(mouseX, mouseY);
      this.renderScene(graphics, preview, this.southpawBox != null && this.southpawBox.selected);
      //? if >=1.21.11 {
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      //?} else
      //creepereater.l4jaddons.compat.GuiCompat.renderWidgets(this, graphics, mouseX, mouseY, delta);
   }

   //? if <1.21.11 {
   /*@Override
   public boolean keyPressed(int key, int scancode, int modifiers) {
      return this.keyPressed(new KeyEvent(key, scancode, modifiers));
   }
   *///?}

   public boolean keyPressed(KeyEvent keyEvent) {
      if (keyEvent.key() == 79) {
         ControlsScreens.openLegacyControls(this.minecraft, this);
         return true;
      } else {
         //? if >=1.21.11 {
         return super.keyPressed(keyEvent);
         //?} else {
         /*return super.keyPressed(keyEvent.key(), keyEvent.scancode(), keyEvent.modifiers());
         *///?}
      }
   }

   private void updateScene() {
      this.scale = Math.min(1.0F, Math.min((float)this.width / SCENE_WIDTH, (float)this.height / SCENE_HEIGHT));
      this.originX = Math.round((this.width - SCENE_WIDTH * this.scale) * 0.5F);
      this.originY = Math.round((this.height - SCENE_HEIGHT * this.scale) * 0.5F);
   }

   private void addLayoutButton(ControllerLayouts.Layout layout, int index) {
      int x = PANEL_BUTTON_X + index * (PANEL_BUTTON_WIDTH + PANEL_BUTTON_GAP);
      ControllerLayoutScreen.LayoutButton button = (ControllerLayoutScreen.LayoutButton)this.addRenderableWidget(
         new ControllerLayoutScreen.LayoutButton(
            layout, this.sceneX(x), this.sceneY(PANEL_BUTTON_Y), this.sceneSize(PANEL_BUTTON_WIDTH), this.sceneSize(PANEL_BUTTON_HEIGHT)
         )
      );
      this.layoutButtons.add(button);
   }

   private void renderScene(GuiGraphicsExtractor graphics, ControllerLayouts.Layout preview, boolean southpaw) {
      ControllerDiagramMode diagram = L4JAddonsConfig.controllerDiagram();
      this.drawPanel(graphics, PANEL_X, PANEL_Y, PANEL_WIDTH, PANEL_HEIGHT);
      if (diagram == ControllerDiagramMode.STEAM_DECK) {
         this.drawTexture(graphics, textureFor(diagram), CONTROLLER_X, STEAM_DECK_Y, STEAM_DECK_WIDTH, STEAM_DECK_HEIGHT, 798, 372);
      } else {
         this.drawTexture(graphics, textureFor(diagram), CONTROLLER_X, CONTROLLER_Y, CONTROLLER_WIDTH, CONTROLLER_HEIGHT, 400, 270);
      }
      this.drawPanelTextCentered(
         graphics,
         Component.translatable("l4jaddons.current_layout_format", new Object[]{this.layout.title()}),
         SCENE_WIDTH / 2,
         PANEL_TITLE_Y
      );
      EnumMap<ControllerLayoutScreen.Slot, Component> labels = this.buildLabels(preview, southpaw);

      for (ControllerLayoutScreen.Slot slot : ControllerLayoutScreen.Slot.values()) {
         Component text = labels.get(slot);
         if (text != null) {
            this.drawSlot(graphics, slot, text, diagram);
         }
      }
   }

   private static Identifier textureFor(ControllerDiagramMode diagram) {
      return switch (diagram) {
         case PS3 -> PS3_CONTROLLER;
         case PS4 -> PS4_CONTROLLER;
         case XBOX_ONE -> XBOX_ONE_CONTROLLER;
         case STEAM_DECK -> STEAM_DECK_CONTROLLER;
         default -> XBOX_360_CONTROLLER;
      };
   }

   private EnumMap<ControllerLayoutScreen.Slot, Component> buildLabels(ControllerLayouts.Layout preview, boolean southpaw) {
      EnumMap<ControllerLayoutScreen.Slot, Component> labels = new EnumMap<>(ControllerLayoutScreen.Slot.class);
      boolean creative = this.isCreativeFly();
      this.put(labels, this.slotOf(preview.use()), Component.translatable("l4jaddons.use"));
      this.put(labels, this.slotOf(preview.action()), Component.translatable("l4jaddons.action"));
      this.put(labels, this.slotOf(preview.cycleLeft()), Component.translatable("l4jaddons.held_item"));
      this.put(labels, this.slotOf(preview.cycleRight()), Component.translatable("l4jaddons.held_item"));
      this.put(labels, this.slotOf(preview.sneak()), Component.translatable(creative ? "l4jaddons.sneak_fly" : "l4jaddons.sneak"));
      this.put(labels, this.slotOf(preview.jump()), Component.translatable(creative ? "l4jaddons.jump_fly" : "l4jaddons.jump"));
      this.put(labels, this.slotOf(preview.thirdPerson()), Component.translatable("l4jaddons.third_person"));
      this.put(labels, ControllerLayoutScreen.Slot.Y, Component.translatable("l4jaddons.inventory"));
      this.put(labels, ControllerLayoutScreen.Slot.X, Component.translatable("l4jaddons.crafting"));
      this.put(labels, ControllerLayoutScreen.Slot.B, Component.translatable("l4jaddons.drop"));
      this.put(labels, ControllerLayoutScreen.Slot.BACK, Component.translatable("l4jaddons.players"));
      this.put(labels, ControllerLayoutScreen.Slot.START, Component.translatable("l4jaddons.pause"));
      this.put(labels, southpaw ? ControllerLayoutScreen.Slot.LS2 : ControllerLayoutScreen.Slot.RS2, Component.translatable("l4jaddons.look"));
      this.put(labels, southpaw ? ControllerLayoutScreen.Slot.RS2 : ControllerLayoutScreen.Slot.LS2, Component.translatable("l4jaddons.move"));
      if (creative && preview.showsDpadFly()) {
         this.put(labels, ControllerLayoutScreen.Slot.DPAD_CENTER, Component.translatable("l4jaddons.dpad_fly"));
      }

      return labels;
   }

   private boolean isCreativeFly() {
      return this.minecraft.player != null && this.minecraft.player.getAbilities().mayfly;
   }

   private void drawSlot(GuiGraphicsExtractor graphics, ControllerLayoutScreen.Slot slot, Component text, ControllerDiagramMode diagram) {
      ControllerLayoutScreen.SlotGeometry geometry = slot.geometry(diagram);
      for (ControllerLayoutScreen.SceneRect line : geometry.lines()) {
         this.drawLine(graphics, line.x + CONTROL_X_OFFSET, line.y + CONTROL_Y_OFFSET, line.width, line.height);
      }

      this.drawLabel(graphics, geometry, text);
   }

   private void drawLabel(GuiGraphicsExtractor graphics, ControllerLayoutScreen.SlotGeometry geometry, Component text) {
      int width = Math.max(1, Math.round(geometry.width() / LABEL_SCALE));
      List<FormattedCharSequence> lines = this.font.split(text, width);
      int lineHeight = 9;
      int totalHeight = Math.round(lines.size() * lineHeight * LABEL_SCALE);
      int startY = this.sceneY(geometry.centerY() + CONTROL_Y_OFFSET) - totalHeight / 2;

      for (int i = 0; i < lines.size(); i++) {
         FormattedCharSequence line = lines.get(i);
         int x = this.sceneX(geometry.labelX() + CONTROL_X_OFFSET);
         int y = startY + Math.round(i * lineHeight * LABEL_SCALE);
         if (geometry.side() == ControllerLayoutScreen.LabelSide.RIGHT) {
            x += this.sceneSize(geometry.width()) - Math.round(this.font.width(line) * LABEL_SCALE);
         }

         this.drawScaled(graphics, line, x, y, CommonColor.WIDGET_TEXT.get(), LABEL_SCALE);
      }
   }

   private void drawPanel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
      FactoryGuiGraphics.of(graphics).blitSprite(LegacySprites.PANEL, this.sceneX(x), this.sceneY(y), this.sceneSize(width), this.sceneSize(height));
   }

   private void drawLine(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
      int sx = this.sceneX(x);
      int sy = this.sceneY(y);
      int sw = this.sceneSize(width);
      int sh = this.sceneSize(height);
      graphics.fill(sx, sy, sx + sw, sy + sh, LINE_FILL);
   }

   private void drawBorder(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
      graphics.fill(x, y, x + width, y + 1, color);
      graphics.fill(x, y + height - 1, x + width, y + height, color);
      graphics.fill(x, y + 1, x + 1, y + height - 1, color);
      graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
   }

   private void drawTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height, int texWidth, int texHeight) {
      graphics.blit(
         RenderPipelines.GUI_TEXTURED,
         texture,
         this.sceneX(x),
         this.sceneY(y),
         0.0F,
         0.0F,
         this.sceneSize(width),
         this.sceneSize(height),
         texWidth,
         texHeight,
         texWidth,
         texHeight
      );
   }

   private void drawPanelTextCentered(GuiGraphicsExtractor graphics, Component text, int centerX, int y) {
      FormattedCharSequence line = text.getVisualOrderText();
      int x = this.sceneX(centerX) - Math.round(this.font.width(line) * TITLE_SCALE * 0.5F);
      int sy = this.sceneY(y);
      LegacyFontUtil.applySDFont(sd -> {
         graphics.pose().pushMatrix();
         graphics.pose().translate(x, sy);
         graphics.pose().scale(TITLE_SCALE, TITLE_SCALE);
         graphics.text(this.font, line, 0, 0, (Integer)CommonColor.GRAY_TEXT.get(), false);
         graphics.pose().popMatrix();
      });
   }

   private void drawScaled(GuiGraphicsExtractor graphics, FormattedCharSequence text, int x, int y, int color, float textScale) {
      graphics.pose().pushMatrix();
      graphics.pose().translate(x, y);
      graphics.pose().scale(textScale, textScale);
      graphics.text(this.font, text, 0, 0, color, false);
      graphics.pose().popMatrix();
   }

   private int sceneX(int x) {
      return this.originX + Math.round(x * this.scale);
   }

   private int sceneY(int y) {
      return this.originY + Math.round(y * this.scale);
   }

   private int sceneSize(int value) {
      return Math.max(1, Math.round(value * this.scale));
   }

   private ControllerLayouts.Layout previewLayout(int mouseX, int mouseY) {
      for (ControllerLayoutScreen.LayoutButton button : this.layoutButtons) {
         if (button.isFocused() || button.isMouseOver(mouseX, mouseY)) {
            return button.layout;
         }
      }

      return this.layout;
   }

   private void applyLayout(ControllerLayouts.Layout layout) {
      this.layout = layout;
      ControllerLayouts.applyLayout(layout, this.southpawBox != null && this.southpawBox.selected);
   }

   private void put(EnumMap<ControllerLayoutScreen.Slot, Component> labels, ControllerLayoutScreen.Slot slot, Component text) {
      if (slot != null && text != null) {
         labels.put(slot, text);
      }
   }

   private ControllerLayoutScreen.Slot slotOf(ControllerBinding<?> binding) {
      if (binding == null) {
         return null;
      } else if (binding == ControllerBinding.BACK) {
         return ControllerLayoutScreen.Slot.BACK;
      } else if (binding == ControllerBinding.START) {
         return ControllerLayoutScreen.Slot.START;
      } else if (binding == ControllerBinding.LEFT_TRIGGER) {
         return ControllerLayoutScreen.Slot.LT;
      } else if (binding == ControllerBinding.RIGHT_TRIGGER) {
         return ControllerLayoutScreen.Slot.RT;
      } else if (binding == ControllerBinding.LEFT_BUMPER) {
         return ControllerLayoutScreen.Slot.LB;
      } else if (binding == ControllerBinding.RIGHT_BUMPER) {
         return ControllerLayoutScreen.Slot.RB;
      } else if (binding == ControllerBinding.LEFT_STICK_BUTTON) {
         return ControllerLayoutScreen.Slot.LS1;
      } else if (binding == ControllerBinding.RIGHT_STICK_BUTTON) {
         return ControllerLayoutScreen.Slot.RS1;
      } else if (binding == ControllerBinding.DPAD_LEFT) {
         return ControllerLayoutScreen.Slot.DPAD_LEFT;
      } else if (binding == ControllerBinding.DPAD_RIGHT) {
         return ControllerLayoutScreen.Slot.DPAD_RIGHT;
      } else if (binding == ControllerBinding.DOWN_BUTTON) {
         return ControllerLayoutScreen.Slot.A;
      } else if (binding == ControllerBinding.RIGHT_BUTTON) {
         return ControllerLayoutScreen.Slot.B;
      } else if (binding == ControllerBinding.LEFT_BUTTON) {
         return ControllerLayoutScreen.Slot.X;
      } else {
         return binding == ControllerBinding.UP_BUTTON ? ControllerLayoutScreen.Slot.Y : null;
      }
   }

   private static enum LabelSide {
      LEFT,
      RIGHT;
   }

   private final class LayoutButton extends AbstractButton {
      private final ControllerLayouts.Layout layout;

      private LayoutButton(ControllerLayouts.Layout layout, int x, int y, int width, int height) {
         super(x, y, width, height, Component.literal(Integer.toString(layout.ordinal() + 1)));
         this.layout = layout;
      }

      //? if >=1.21.11 {
      public void onPress(InputWithModifiers input) {
      //?} else {
      /*public void onPress() {
      *///?}
         ControllerLayoutScreen.this.applyLayout(this.layout);
      }

      protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
         boolean selected = this.layout == ControllerLayoutScreen.this.layout;
         boolean active = selected || this.isFocused() || this.isMouseOver(mouseX, mouseY);
         FactoryGuiGraphics.of(graphics).blitSprite(active ? LegacySprites.BUTTON_HIGHLIGHTED : LegacySprites.BUTTON, this.getX(), this.getY(), this.width, this.height);
         if (selected) {
            ControllerLayoutScreen.this.drawBorder(graphics, this.getX() - 1, this.getY() - 1, this.width + 2, this.height + 2, CommonColor.HIGHLIGHTED_WIDGET_TEXT.get());
         }

         int color = selected ? CommonColor.HIGHLIGHTED_WIDGET_TEXT.get() : CommonColor.WIDGET_TEXT.get();
         ControllerLayoutScreen.this.drawScaled(
            graphics,
            this.getMessage().getVisualOrderText(),
            this.getX() + (this.width / 2 - Math.round(ControllerLayoutScreen.this.font.width(this.getMessage()) * BUTTON_TEXT_SCALE * 0.5F)) + 1,
            this.getY() + ((this.height - Math.round(9.0F * BUTTON_TEXT_SCALE)) / 2) + 1,
            color,
            BUTTON_TEXT_SCALE
         );
      }

      protected void updateWidgetNarration(NarrationElementOutput narration) {
         narration.add(NarratedElementType.TITLE, Component.translatable("l4jaddons.current_layout_format", new Object[]{this.layout.title()}));
      }
   }

   private record SceneRect(int x, int y, int width, int height) {
   }

   private record SlotGeometry(
      ControllerLayoutScreen.LabelSide side, int labelX, int centerY, int width, ControllerLayoutScreen.SceneRect[] lines
   ) {
   }

   // TODO - make this data driven
   private static final EnumMap<ControllerLayoutScreen.Slot, ControllerLayoutScreen.SlotGeometry> XBOX_GEOMETRY = geometries("BACK:R,198,341,205,432,341,170,4,599,341,4,130;LT:R,218,370,185,432,370,110,4;LB:R,218,399,185,432,399,100,4;DPAD_RIGHT:R,150,590,253,432,590,140,4,569,522,4,72;DPAD_CENTER:R,150,606,253,432,606,155,4,584,525,4,85;DPAD_LEFT:R,150,620,253,432,620,170,4,599,522,4,102;LS1:R,198,526,205,432,526,105,4,533,500,4,30;LS2:R,198,496,205,432,496,105,4,533,470,4,30;START:L,878,341,205,677,341,173,4,677,341,4,130;RT:L,878,370,190,738,370,112,4;RB:L,878,399,190,750,399,100,4;Y:L,878,436,190,750,436,100,4;B:L,878,466,190,780,466,70,4;A:L,878,496,190,750,496,100,4;X:L,878,526,190,719,526,131,4,719,466,4,63;RS1:L,878,620,205,690,620,160,4,690,594,4,30;RS2:L,878,590,205,690,590,160,4,690,529,4,65");
   private static final EnumMap<ControllerLayoutScreen.Slot, ControllerLayoutScreen.SlotGeometry> SONY_GEOMETRY = geometries("BACK:R,198,341,205,432,341,178,4,607,341,4,108;LT:R,218,370,185,432,370,120,4;LB:R,218,399,185,432,399,100,4;DPAD_RIGHT:R,150,590,253,432,590,120,4,549,476,4,118;DPAD_CENTER:R,150,606,253,432,606,96,4,525,476,4,134;DPAD_LEFT:R,150,620,253,432,620,70,4,499,476,4,148;LS1:R,198,526,205,432,526,146,4,575,500,4,30;LS2:R,198,496,205,432,496,146,4,575,496,4,60;START:L,878,341,205,677,341,173,4,677,341,4,108;RT:L,878,370,190,738,370,112,4;RB:L,878,399,190,750,399,100,4;Y:L,878,436,190,764,436,86,4;B:L,878,466,190,792,466,58,4;A:L,878,496,190,764,496,86,4;X:L,878,526,190,736,526,114,4,736,466,4,64;RS1:L,878,620,205,717,620,133,4,717,526,4,98;RS2:L,878,590,205,717,590,133,4,717,526,4,68");
   private static final EnumMap<ControllerLayoutScreen.Slot, ControllerLayoutScreen.SlotGeometry> STEAM_DECK_GEOMETRY = geometries("BACK:R,198,341,205,432,341,72,4,500,341,4,75;LT:R,218,370,185,432,370,38,4,466,370,4,20;LB:R,218,399,185,432,399,61,4,489,399,4,5;DPAD_RIGHT:R,150,590,253,432,590,53,4,481,437,4,157;DPAD_CENTER:R,150,606,253,432,606,42,4,470,437,4,173;DPAD_LEFT:R,150,620,253,432,620,31,4,459,437,4,187;LS1:R,198,526,205,432,526,84,4,512,441,4,89;LS2:R,198,496,205,432,496,84,4,512,441,4,59;START:L,878,341,205,790,341,60,4,790,341,4,75;RT:L,878,370,190,825,370,25,4,825,370,4,20;RB:L,878,399,190,802,399,48,4,802,399,4,5;Y:L,878,436,190,814,436,36,4,814,425,4,15;B:L,878,466,190,830,466,20,4,830,437,4,33;A:L,878,496,190,814,496,36,4,814,450,4,50;X:L,878,526,190,798,526,52,4,798,437,4,93;RS1:L,878,620,205,775,620,75,4,775,441,4,183;RS2:L,878,590,205,775,590,75,4,775,441,4,153");

   private static EnumMap<ControllerLayoutScreen.Slot, ControllerLayoutScreen.SlotGeometry> geometries(String spec) {
      EnumMap<ControllerLayoutScreen.Slot, ControllerLayoutScreen.SlotGeometry> geometries = new EnumMap<>(ControllerLayoutScreen.Slot.class);
      for (String entry : spec.split(";")) {
         String[] parts = entry.split(":");
         String[] values = parts[1].split(",");
         ControllerLayoutScreen.SceneRect[] lines = new ControllerLayoutScreen.SceneRect[(values.length - 4) / 4];
         for (int i = 0; i < lines.length; i++) {
            int offset = 4 + i * 4;
            lines[i] = new ControllerLayoutScreen.SceneRect(intValue(values[offset]), intValue(values[offset + 1]), intValue(values[offset + 2]), intValue(values[offset + 3]));
         }
         geometries.put(ControllerLayoutScreen.Slot.valueOf(parts[0]), new ControllerLayoutScreen.SlotGeometry(values[0].equals("L") ? ControllerLayoutScreen.LabelSide.LEFT : ControllerLayoutScreen.LabelSide.RIGHT, intValue(values[1]), intValue(values[2]), intValue(values[3]), lines));
      }
      return geometries;
   }

   private static int intValue(String value) {
      return Integer.parseInt(value);
   }

   private static enum Slot {
      BACK,
      LT,
      LB,
      DPAD_RIGHT,
      DPAD_CENTER,
      DPAD_LEFT,
      LS1,
      LS2,
      START,
      RT,
      RB,
      Y,
      B,
      A,
      X,
      RS1,
      RS2;

      private ControllerLayoutScreen.SlotGeometry geometry(ControllerDiagramMode diagram) {
         return switch (diagram) {
            case PS3, PS4 -> SONY_GEOMETRY.get(this);
            case STEAM_DECK -> STEAM_DECK_GEOMETRY.get(this);
            default -> XBOX_GEOMETRY.get(this);
         };
      }
   }
}

