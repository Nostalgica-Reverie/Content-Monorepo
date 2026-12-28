package creepereater.l4jaddons.client.features.oakboat;

//? if >=1.21.11 {
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AbstractBoatRenderer;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public final class OldBoatRenderer extends AbstractBoatRenderer {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/entity/boat/oak.png");
   private static final double WATERLINE_OFFSET = 1.0 / 16.0;

   private final OldBoatModel model;
   private final BoatRenderer vanilla;

   public OldBoatRenderer(EntityRendererProvider.Context context) {
      super(context, TEXTURE);
      this.model = new OldBoatModel(context.bakeLayer(OldBoatModel.LAYER));
      this.vanilla = new BoatRenderer(context, ModelLayers.OAK_BOAT);
      this.shadowRadius = 0.8F;
   }

   @Override
   public void submit(BoatRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
      if (!OakBoatFeature.isEnabled()) {
         this.shadowRadius = 0.8F;
         this.vanilla.submit(state, poseStack, collector, cameraState);
         return;
      }

      this.shadowRadius = 0.5F;
      float leftStroke = Math.abs(Mth.sin(state.rowingTimeLeft));
      float rightStroke = Math.abs(Mth.sin(state.rowingTimeRight));
      float stroke = leftStroke * rightStroke;
      float bob = Mth.sin(state.ageInTicks * 0.35F) * 0.02F * stroke;
      float pitch = Mth.sin(state.ageInTicks * 0.35F + 0.8F) * 1.8F * stroke;
      poseStack.pushPose();
      poseStack.translate(0.0, WATERLINE_OFFSET + bob, 0.0);
      poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
      super.submit(state, poseStack, collector, cameraState);
      poseStack.popPose();
   }

   @Override
   protected EntityModel<BoatRenderState> model() {
      return this.model;
   }
}
//?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Axis;
import creepereater.l4jaddons.L4JAddons;
import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.Boat;

public final class OldBoatRenderer extends BoatRenderer {
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "textures/entity/boat/oak.png");
   private static final double WATERLINE_OFFSET = 1.0 / 16.0;

   private final Pair<Identifier, ListModel<Boat>> oldBoat;

   public OldBoatRenderer(EntityRendererProvider.Context context) {
      super(context, false);
      this.oldBoat = Pair.of(TEXTURE, new OldBoatModel(context.bakeLayer(OldBoatModel.LAYER)));
   }

   @Override
   public Pair<Identifier, ListModel<Boat>> getModelWithLocation(Boat boat) {
      return isOldBoat(boat) ? this.oldBoat : super.getModelWithLocation(boat);
   }

   @Override
   public void render(Boat boat, float yaw, float tick, PoseStack poseStack, MultiBufferSource buffers, int light) {
      if (!isOldBoat(boat)) {
         this.shadowRadius = 0.8F;
         super.render(boat, yaw, tick, poseStack, buffers, light);
         return;
      }

      this.shadowRadius = 0.5F;
      float age = boat.tickCount + tick;
      float stroke = Math.abs(Mth.sin(boat.getRowingTime(0, tick))) * Math.abs(Mth.sin(boat.getRowingTime(1, tick)));
      float bob = Mth.sin(age * 0.35F) * 0.02F * stroke;
      float pitch = Mth.sin(age * 0.35F + 0.8F) * 1.8F * stroke;
      poseStack.pushPose();
      poseStack.translate(0.0, WATERLINE_OFFSET + bob, 0.0);
      poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
      super.render(boat, yaw, tick, poseStack, buffers, light);
      poseStack.popPose();
   }

   private static boolean isOldBoat(Boat boat) {
      return OakBoatFeature.isEnabled() && boat.getVariant() == Boat.Type.OAK;
   }
}
*///?}
