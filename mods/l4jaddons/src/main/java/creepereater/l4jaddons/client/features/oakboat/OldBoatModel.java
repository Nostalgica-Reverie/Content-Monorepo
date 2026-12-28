package creepereater.l4jaddons.client.features.oakboat;

import creepereater.l4jaddons.L4JAddons;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
//?} else {
/*import com.google.common.collect.ImmutableList;
import net.minecraft.client.model.ListModel;
import net.minecraft.world.entity.vehicle.Boat;
*///?}
import net.minecraft.resources.Identifier;

//? if >=1.21.11 {
public final class OldBoatModel extends EntityModel<BoatRenderState> {
//?} else {
/*public final class OldBoatModel extends ListModel<Boat> {
    private final ImmutableList<ModelPart> parts;

*///?}
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "oak_boat"), "main");
    private static final float HULL_Y = 2.0F;

    public OldBoatModel(ModelPart root) {
        //? if >=1.21.11 {
        super(root, RenderTypes::entityCutout);
        //?} else {
        /*this.parts = ImmutableList.of(root.getChild("bottom"), root.getChild("right"), root.getChild("left"), root.getChild("back"), root.getChild("front"));
        *///?}
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild(
            "bottom",
            CubeListBuilder.create().texOffs(0, 8).addBox(-12.0F, -8.0F, -3.0F, 24.0F, 16.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, HULL_Y, 0.0F, (float) (Math.PI / 2.0), 0.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "right",
            CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, -7.0F, -1.0F, 20.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(-11.0F, HULL_Y, 0.0F, 0.0F, (float) (Math.PI * 1.5), 0.0F)
        );
        root.addOrReplaceChild(
            "left",
            CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, -7.0F, -1.0F, 20.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(11.0F, HULL_Y, 0.0F, 0.0F, (float) (Math.PI / 2.0), 0.0F)
        );
        root.addOrReplaceChild(
            "back",
            CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, -7.0F, -1.0F, 20.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, HULL_Y, -9.0F, 0.0F, (float) Math.PI, 0.0F)
        );
        root.addOrReplaceChild(
            "front",
            CubeListBuilder.create().texOffs(0, 0).addBox(-10.0F, -7.0F, -1.0F, 20.0F, 6.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, HULL_Y, 9.0F, 0.0F, 0.0F, 0.0F)
        );
        return LayerDefinition.create(mesh, 64, 32);
    }

    //? if >=1.21.11 {
    @Override
    public void setupAnim(BoatRenderState state) {
    //?} else {
    /*@Override
    public ImmutableList<ModelPart> parts() {
        return this.parts;
    }

    @Override
    public void setupAnim(Boat boat, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
    *///?}
    }
}

