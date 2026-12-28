package creepereater.l4jaddons.client.mixin.rekindledmenus;

import creepereater.l4jaddons.client.features.rekindledmenus.RekindledDifficulty;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledMenus;
import creepereater.l4jaddons.client.features.rekindledmenus.RekindledWorldMoreOptionsScreen;
import creepereater.l4jaddons.client.features.rekindledmenus.layout.RekindledLayout;
import creepereater.l4jaddons.client.features.rekindledmenus.profile.RekindledMenuProfiles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.factoryapi.base.client.FactoryGuiGraphics;
import wily.factoryapi.base.client.UIAccessor;
import wily.legacy.client.CommonColor;
import wily.legacy.client.screen.LegacyButton;
import wily.legacy.client.screen.LegacySliderButton;
import wily.legacy.client.screen.LoadSaveScreen;
import wily.legacy.client.screen.Panel;
import wily.legacy.client.screen.SaveRenderableList;
import wily.legacy.client.screen.TickBox;
import wily.legacy.util.LegacySprites;
import wily.legacy.util.client.LegacyRenderUtil;

@Mixin(value = LoadSaveScreen.class, priority = 910)
public abstract class LoadSaveScreenMixin extends Screen {
   @Unique
   private static final RekindledLayout L4JADDONS$LAYOUT = new RekindledLayout(150, 190, 135, 18, 7, 5, 10, 14);
   @Unique
   private static final RekindledLayout L4JADDONS$TU1_LAYOUT = new RekindledLayout(150, 224, 155, 20, 7, 5, 10, 14);
   @Unique
   private static final RekindledLayout L4JADDONS$FRIENDS_LAYOUT = new RekindledLayout(150, 224, 181, 46, 7, 5, 10, 14);
   @Unique
   private static final RekindledLayout L4JADDONS$TU5_LAYOUT = new RekindledLayout(150, 224, 221, 37, 7, 5, 10, 14);
   @Shadow
   @Final
   public LevelSummary summary;
   @Shadow
   @Final
   protected LevelStorageSource.LevelStorageAccess access;
   @Shadow
   protected Difficulty difficulty;
   @Shadow
   @Final
   protected TickBox onlineTickBox;
   @Shadow
   @Final
   protected LegacySliderButton<GameType> gameTypeSlider;
   @Unique
   private TickBox l4jaddons$inviteTickBox;
   @Unique
   private TickBox l4jaddons$friendsTickBox;
   @Unique
   private LegacySliderButton<Difficulty> l4jaddons$difficultyButton;
   @Unique
   private LegacyButton l4jaddons$moreOptionsButton;
   @Unique
   private LegacyButton l4jaddons$loadButton;
   @Unique
   private String l4jaddons$seedText = "Seed: ";

   protected LoadSaveScreenMixin(Component title) {
      super(title);
   }

   @Shadow
   public abstract void onLoad();

   @Inject(method = "init", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$init(CallbackInfo ci) {
      if (!RekindledMenus.active()) {
         return;
      }

      ci.cancel();
      clearWidgets();
      Panel panel = l4jaddons$panel();
      panel.init();
      addRenderableOnly(panel);
      onlineTickBox.selected = false;
      onlineTickBox.active = !l4jaddons$usesTu5Layout();
      l4jaddons$inviteTickBox = l4jaddons$disabledTickBox(Component.translatable("legacy.menu.online.invite_only"));
      l4jaddons$friendsTickBox = l4jaddons$disabledTickBox(Component.translatable("legacy.menu.online.allow_friends_of_friends"), l4jaddons$usesCheckedFriendsLayout());
      l4jaddons$seedText = l4jaddons$loadSeedText();
      l4jaddons$difficultyButton = new LegacySliderButton<>(
         0,
         0,
         1,
         1,
         slider -> slider.getDefaultMessage(Component.translatable("options.difficulty"), RekindledDifficulty.name(slider.getObjectValue())),
         slider -> Tooltip.create(RekindledDifficulty.info(slider.getObjectValue())),
         difficulty,
         () -> Arrays.asList(Difficulty.values()),
         slider -> difficulty = slider.getObjectValue()
      );
      l4jaddons$moreOptionsButton = new LegacyButton(0, 0, 1, 1, Component.translatable("createWorld.tab.more.title"), button -> Minecraft.getInstance().setScreen(new RekindledWorldMoreOptionsScreen((LoadSaveScreen)(Object)this)));
      l4jaddons$loadButton = new LegacyButton(0, 0, 1, 1, Component.translatable("legacy.menu.load_save.load"), button -> onLoad());
      l4jaddons$addWidget(onlineTickBox);
      l4jaddons$addWidget(l4jaddons$inviteTickBox);
      if (l4jaddons$usesFriendsLayout()) {
         l4jaddons$addWidget(l4jaddons$friendsTickBox);
      }
      if (l4jaddons$usesTu5Layout()) {
         l4jaddons$addWidget(gameTypeSlider);
      }
      l4jaddons$addWidget(l4jaddons$difficultyButton);
      if (l4jaddons$usesTu5Layout()) {
         l4jaddons$addWidget(l4jaddons$moreOptionsButton);
      }
      l4jaddons$addWidget(l4jaddons$loadButton);
      setInitialFocus(l4jaddons$loadButton);
      l4jaddons$applyLayout();
   }

   @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
   private void l4jaddons$extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
      if (!RekindledMenus.active()) {
         return;
      }

      ci.cancel();
      onlineTickBox.updateValue();
      l4jaddons$applyLayout();
      LegacyRenderUtil.renderDefaultBackground(UIAccessor.of(this), graphics, false);
      super.extractRenderState(graphics, mouseX, mouseY, delta);
      l4jaddons$renderSaveHeader(graphics);
   }

   @Unique
   private void l4jaddons$applyLayout() {
      if (!RekindledMenus.active()) {
         return;
      }

      Panel panel = l4jaddons$panel();
      l4jaddons$layout().applyPanel(this, panel);
      if (l4jaddons$usesTu5Layout()) {
         int x = panel.x + 12;
         l4jaddons$place(onlineTickBox, x, panel.y + 63, 200, 10);
         l4jaddons$place(l4jaddons$inviteTickBox, x, panel.y + 82, 200, 10);
         l4jaddons$place(l4jaddons$friendsTickBox, x, panel.y + 101, 200, 10);
         l4jaddons$place(gameTypeSlider, x, panel.y + 118, 200, 20);
         l4jaddons$place(l4jaddons$difficultyButton, x, panel.y + 144, 200, 16);
         l4jaddons$place(l4jaddons$moreOptionsButton, x, panel.y + 165, 200, 20);
         l4jaddons$place(l4jaddons$loadButton, x, panel.y + 190, 200, 20);
      } else if (l4jaddons$usesFriendsLayout()) {
         int x = panel.x + 12;
         l4jaddons$place(onlineTickBox, x, panel.y + 64, 200, 10);
         l4jaddons$place(l4jaddons$inviteTickBox, x, panel.y + 83, 200, 10);
         l4jaddons$place(l4jaddons$friendsTickBox, x, panel.y + 102, 200, 10);
         l4jaddons$place(l4jaddons$difficultyButton, x, panel.y + 121, 200, 16);
         l4jaddons$place(l4jaddons$loadButton, x, panel.y + 148, 200, 20);
      } else if (l4jaddons$usesTu1Layout()) {
         int x = panel.x + 12;
         l4jaddons$place(onlineTickBox, x, panel.y + 55, 206, 10);
         l4jaddons$place(l4jaddons$inviteTickBox, x, panel.y + 74, 206, 10);
         l4jaddons$place(l4jaddons$difficultyButton, x, panel.y + 96, 200, 16);
         l4jaddons$place(l4jaddons$loadButton, x, panel.y + 122, 200, 20);
      } else {
         int x = panel.x + 11;
         l4jaddons$place(onlineTickBox, x, panel.y + 50, 199, 10);
         l4jaddons$place(l4jaddons$inviteTickBox, x, panel.y + 67, 199, 10);
         l4jaddons$place(l4jaddons$difficultyButton, x, panel.y + 89, 199, 15);
         l4jaddons$place(l4jaddons$loadButton, x, panel.y + 114, 199, 18);
      }
      onlineTickBox.updateHeight();
      l4jaddons$inviteTickBox.updateHeight();
      if (l4jaddons$friendsTickBox != null) {
         l4jaddons$friendsTickBox.updateHeight();
      }
      if (l4jaddons$usesTu5Layout()) {
         gameTypeSlider.updateMessage();
      }
   }

   @Unique
   private void l4jaddons$renderSaveHeader(GuiGraphicsExtractor graphics) {
      Panel panel = l4jaddons$panel();
      boolean wideLayout = l4jaddons$usesWideHeaderLayout();
      int iconX = panel.x + 12;
      int iconY = panel.y + 10;
      int iconSize = 30;
      int nameX = panel.x + 50;
      int nameY = panel.y + 22;
      FactoryGuiGraphics.of(graphics).blitSprite(LegacySprites.SQUARE_ENTITY_PANEL, iconX - 1, iconY - 1, iconSize + 2, iconSize + 2);
      Identifier icon = l4jaddons$saveIcon();
      graphics.blit(RenderPipelines.GUI_TEXTURED, icon, iconX, iconY, 0.0F, 0.0F, iconSize, iconSize, 64, 64, 64, 64);
      if (!l4jaddons$usesTu5Layout()) {
         graphics.text(font, summary.getLevelName(), nameX, nameY, CommonColor.GRAY_TEXT.get(), false);
      }
      if (l4jaddons$usesTu5Layout()) {
         graphics.text(font, summary.getLevelName(), nameX, nameY - 9, CommonColor.GRAY_TEXT.get(), false);
         l4jaddons$renderMode(graphics);
      }
      if (l4jaddons$usesFriendsLayout()) {
         l4jaddons$renderSeed(graphics);
      }
   }

   @Unique
   private void l4jaddons$renderMode(GuiGraphicsExtractor graphics) {
      int modeX = panelTextX() - 16;
      int modeY = panelTextY() + 3;
      String text = "Created in " + l4jaddons$gameModeName() + " Mode";
      graphics.text(font, text, modeX, modeY, CommonColor.GRAY_TEXT.get(), false);
   }

   @Unique
   private int panelTextX() {
      Panel panel = l4jaddons$panel();
      return panel.x + (l4jaddons$usesWideHeaderLayout() ? 66 : 46);
   }

   @Unique
   private int panelTextY() {
      Panel panel = l4jaddons$panel();
      return panel.y + (l4jaddons$usesWideHeaderLayout() ? 28 : 18);
   }

   @Unique
   private String l4jaddons$gameModeName() {
      GameType mode = summary.getGameMode();
      return switch (mode) {
         case CREATIVE -> "Creative";
         case ADVENTURE -> "Adventure";
         case SPECTATOR -> "Spectator";
         default -> "Survival";
      };
   }

   @Unique
   private void l4jaddons$renderSeed(GuiGraphicsExtractor graphics) {
      int seedX = onlineTickBox.getX() + 2;
      int seedY = onlineTickBox.getY() - 14;
      graphics.text(font, l4jaddons$seedText, seedX, seedY, CommonColor.GRAY_TEXT.get(), false);
   }

   @Unique
   private RekindledLayout l4jaddons$layout() {
      if (l4jaddons$usesTu5Layout()) {
         return L4JADDONS$TU5_LAYOUT;
      }
      if (l4jaddons$usesFriendsLayout()) {
         return L4JADDONS$FRIENDS_LAYOUT;
      }
      return l4jaddons$usesTu1Layout() ? L4JADDONS$TU1_LAYOUT : L4JADDONS$LAYOUT;
   }

   @Unique
   private boolean l4jaddons$usesTu1Layout() {
      String version = RekindledMenuProfiles.active().version().getSerializedName();
      return version.equals("tu1") || version.equals("tu2");
   }

   @Unique
   private boolean l4jaddons$usesFriendsLayout() {
      String version = RekindledMenuProfiles.active().version().getSerializedName();
      return version.equals("tu3")
         || version.equals("tu4")
          || version.equals("tu5")
          || version.equals("tu6")
          || version.equals("tu7")
          || version.equals("tu8")
          || version.equals("tu9");
   }

   @Unique
   private boolean l4jaddons$usesCheckedFriendsLayout() {
      String version = RekindledMenuProfiles.active().version().getSerializedName();
      return version.equals("tu3") || version.equals("tu4");
   }

   @Unique
   private boolean l4jaddons$usesTu5Layout() {
      String version = RekindledMenuProfiles.active().version().getSerializedName();
      return version.equals("tu5")
          || version.equals("tu6")
          || version.equals("tu7")
          || version.equals("tu8")
          || version.equals("tu9");
   }

   @Unique
   private boolean l4jaddons$usesWideHeaderLayout() {
      return l4jaddons$usesTu1Layout() || l4jaddons$usesFriendsLayout();
   }

   @Unique
   private String l4jaddons$loadSeedText() {
      OptionalLong seed = l4jaddons$loadSeed();
      return seed.isPresent() ? "Seed: " + seed.getAsLong() : "Seed: ";
   }

   @Unique
   private OptionalLong l4jaddons$loadSeed() {
      try {
         //? if >=1.21.11 {
         OptionalLong seed = l4jaddons$loadWorldGenSeed();
         return seed.isPresent() ? seed : l4jaddons$loadLegacySeed();
         //?} else {
         /*return l4jaddons$loadLegacySeed();
         *///?}
      } catch (Exception ignored) {
         return OptionalLong.empty();
      }
   }

   //? if >=1.21.11 {
   @Unique
   private OptionalLong l4jaddons$loadWorldGenSeed() throws java.io.IOException {
      Path path = access.getLevelPath(LevelResource.DATA).resolve("minecraft").resolve("world_gen_settings.dat");
      if (!Files.isRegularFile(path)) {
         return OptionalLong.empty();
      }
      CompoundTag data = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
      OptionalLong seed = l4jaddons$seed(data, "seed");
      return seed.isPresent() ? seed : l4jaddons$seed(data.getCompoundOrEmpty("options"), "seed");
   }
   //?}

   @Unique
   private OptionalLong l4jaddons$loadLegacySeed() throws java.io.IOException {
      Path path = access.getLevelPath(LevelResource.LEVEL_DATA_FILE);
      if (!Files.isRegularFile(path)) {
         return OptionalLong.empty();
      }
      CompoundTag data = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Data");
      OptionalLong seed = l4jaddons$seed(data.getCompoundOrEmpty("WorldGenSettings").getCompoundOrEmpty("options"), "seed");
      if (seed.isPresent()) {
         return seed;
      }
      seed = l4jaddons$seed(data.getCompoundOrEmpty("WorldGenSettings"), "seed");
      return seed.isPresent() ? seed : l4jaddons$seed(data, "RandomSeed");
   }

   @Unique
   private OptionalLong l4jaddons$seed(CompoundTag tag, String key) {
      //? if >=1.21.11 {
      return tag.getLong(key).map(OptionalLong::of).orElseGet(OptionalLong::empty);
      //?} else {
      /*return tag.contains(key) ? OptionalLong.of(tag.getLong(key)) : OptionalLong.empty();
      *///?}
   }

   @Unique
   private Identifier l4jaddons$saveIcon() {
      FaviconTexture texture = SaveRenderableList.iconCache.getUnchecked(summary);
      return texture.textureLocation();
   }

   @Unique
   private Panel l4jaddons$panel() {
      return ((PanelBackgroundScreenAccessor)this).l4jaddons$panel();
   }

   @Unique
   private TickBox l4jaddons$disabledTickBox(Component msg) {
      return l4jaddons$disabledTickBox(msg, false);
   }

   @Unique
   private TickBox l4jaddons$disabledTickBox(Component msg, boolean selected) {
      TickBox tickBox = new TickBox(0, 0, 1, selected, value -> msg, value -> null, value -> {});
      tickBox.active = false;
      return tickBox;
   }

   @Unique
   private void l4jaddons$addWidget(AbstractWidget widget) {
      addRenderableWidget(widget);
   }

   @Unique
   private void l4jaddons$place(AbstractWidget widget, int x, int y, int width, int height) {
      if (widget != null) {
         widget.setRectangle(width, height, x, y);
      }
   }
}
