package net.nostalgica.reveritas.blockentity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBanner;
import net.minecraft.client.model.ModelBook;
import net.minecraft.client.model.ModelChest;
import net.minecraft.client.model.ModelLargeChest;
import net.minecraft.client.model.ModelShulker;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnchantmentTable;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.tileentity.TileEntityShulkerBox;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;
import org.taumc.celeritas.impl.render.model.ModelQuads;

public final class InstancedBlockEntities {
    private static final int MOST_TEXTURES = 256;

    private static final Map<Class<?>, InstancedModel<?>> models = new HashMap<>();
    private static final Map<ResourceLocation, Group> groups = new LinkedHashMap<>();
    private static int waiting;
    private static float partialTicks;

    static {
        add(TileEntityChest.class, new ChestInstances(), ModelChest.class, ModelLargeChest.class);
        add(TileEntityEnderChest.class, new EnderChestInstances(), ModelChest.class);
        add(TileEntityShulkerBox.class, new ShulkerBoxInstances(), ModelShulker.class);
        add(TileEntityBanner.class, new BannerInstances(), ModelBanner.class);
        add(TileEntityEnchantmentTable.class, new BookInstances(), ModelBook.class);
    }

    private InstancedBlockEntities() {
    }

    private static final class Group {
        final InstancedModel<TileEntity> model;
        final List<TileEntity> members = new ArrayList<>();

        Group(InstancedModel<TileEntity> model) {
            this.model = model;
        }
    }

    private static <T extends TileEntity> void add(Class<T> type, InstancedModel<T> model, Class<?>... shapes) {
        if (!ModelQuads.isVanilla(model.renderer)) return;
        for (Class<?> shape : shapes) {
            if (!ModelQuads.isVanilla(shape)) return;
        }
        models.put(type, model);
    }

    @SuppressWarnings("unchecked")
    public static boolean collect(TileEntity tileEntity, float partialTicks) {
        InstancedModel<TileEntity> model = (InstancedModel<TileEntity>) models.get(tileEntity.getClass());
        if (model == null || !tileEntity.hasWorld()) return false;
        TileEntitySpecialRenderer<?> renderer = TileEntityRendererDispatcher.instance.getRenderer(tileEntity);
        if (renderer == null || renderer.getClass() != model.renderer || !model.canDraw(tileEntity)) return false;
        ResourceLocation texture = model.texture(tileEntity, renderer);
        if (texture == null || !tileEntity.getWorld().isBlockLoaded(tileEntity.getPos(), false)) return true;
        groups.computeIfAbsent(texture, name -> new Group(model)).members.add(tileEntity);
        InstancedBlockEntities.partialTicks = partialTicks;
        waiting++;
        return true;
    }

    public static void draw() {
        if (waiting == 0) return;
        waiting = 0;
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableDepth();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.depthMask(true);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableCull();
        for (Map.Entry<ResourceLocation, Group> group : groups.entrySet()) {
            if (!group.getValue().model.isTwoSided()) draw(group.getKey(), group.getValue());
        }
        GlStateManager.disableCull();
        for (Map.Entry<ResourceLocation, Group> group : groups.entrySet()) {
            if (group.getValue().model.isTwoSided()) draw(group.getKey(), group.getValue());
        }
        GlStateManager.enableCull();
        GlStateManager.disableRescaleNormal();
        if (groups.size() > MOST_TEXTURES) groups.clear();
    }

    private static void draw(ResourceLocation texture, Group group) {
        List<TileEntity> members = group.members;
        if (members.isEmpty()) return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        for (int i = 0; i < members.size(); i++) {
            TileEntity member = members.get(i);
            BlockPos pos = member.getPos();
            int light = member.getWorld().getCombinedLight(pos, 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
            group.model.render(member, (float) (pos.getX() - TileEntityRendererDispatcher.staticPlayerX),
                (float) (pos.getY() - TileEntityRendererDispatcher.staticPlayerY), (float) (pos.getZ() - TileEntityRendererDispatcher.staticPlayerZ), partialTicks);
        }
        members.clear();
    }
}
