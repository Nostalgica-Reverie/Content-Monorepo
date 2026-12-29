package net.nostalgica.celeritas.tweaks.mixin;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderArmorStand;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderLivingBase.class)
public abstract class Holograms_RenderLivingBase<T extends EntityLivingBase> extends Render<T> {
    /** Armor, held item, elytra and head, none of which draw anything for an empty stand. */
    @Unique
    private static final int CELERITAS$VANILLA_LAYERS = 4;

    @Shadow
    protected boolean renderMarker;
    @Shadow
    protected List<LayerRenderer<T>> layerRenderers;

    protected Holograms_RenderLivingBase(RenderManager manager) {
        super(manager);
    }

    /** Servers build floating text from invisible armor stands, of which only the name is visible. */
    @Inject(method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;pushMatrix()V", ordinal = 0), cancellable = true)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void celeritas$onlyName(T entity, double x, double y, double z, float yaw, float partialTicks, CallbackInfo ci) {
        if (this.renderMarker || this.renderOutlines || !(entity instanceof EntityArmorStand) || ((Object) this).getClass() != RenderArmorStand.class
                || this.layerRenderers.size() != CELERITAS$VANILLA_LAYERS || !entity.isInvisibleToPlayer(Minecraft.getMinecraft().player)) {
            return;
        }
        for (ItemStack stack : entity.getEquipmentAndArmor()) if (!stack.isEmpty()) return;
        ci.cancel();
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableCull();
        super.doRender(entity, x, y, z, yaw, partialTicks);
        MinecraftForge.EVENT_BUS.post(new RenderLivingEvent.Post(entity, (RenderLivingBase) (Object) this, partialTicks, x, y, z));
    }
}
