package creepereater.l4jaddons.client.mixin.oakboat;

import creepereater.l4jaddons.features.oakboat.BoatCrash;
import creepereater.l4jaddons.features.oakboat.BoatPackets;
import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import wily.factoryapi.base.network.CommonNetwork;

@Mixin(AbstractBoat.class)
public abstract class BoatCrashMixin extends VehicleEntity {
    @Unique
    private double l4jaddons$impactX;
    @Unique
    private double l4jaddons$impactZ;
    @Unique
    private double l4jaddons$impactVelX;
    @Unique
    private double l4jaddons$impactVelZ;
    @Unique
    private AABB l4jaddons$impactBox;
    @Unique
    private int l4jaddons$lastBreakTick;

    protected BoatCrashMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
        )
    )
    private void l4jaddons$captureCrash(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!this.level().isClientSide() || !OakBoatFeature.isEnabled() || !OakBoatFeature.isOakBoat(boat)) {
            return;
        }

        Vec3 velocity = this.getDeltaMovement();
        this.l4jaddons$impactX = this.getX();
        this.l4jaddons$impactZ = this.getZ();
        this.l4jaddons$impactVelX = velocity.x;
        this.l4jaddons$impactVelZ = velocity.z;
        this.l4jaddons$impactBox = this.getBoundingBox();
    }

    @Inject(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
            shift = At.Shift.AFTER
        )
    )
    private void l4jaddons$sendCrash(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!this.level().isClientSide() || !OakBoatFeature.isEnabled() || !OakBoatFeature.isOakBoat(boat)) {
            return;
        }
        if (this.tickCount - this.l4jaddons$lastBreakTick < 10) {
            return;
        }
        if (!(boat.getControllingPassenger() instanceof Player player)) {
            return;
        }
        if (player != Minecraft.getInstance().player) {
            return;
        }
        if (this.l4jaddons$impactBox == null) {
            return;
        }
        if (!BoatCrash.shouldBreak(boat, this.l4jaddons$impactBox, this.l4jaddons$impactX, this.l4jaddons$impactZ, this.l4jaddons$impactVelX, this.l4jaddons$impactVelZ)) {
            return;
        }
        CommonNetwork.sendToServer(new BoatPackets.BreakBoatPayload(this.getId()));
        this.l4jaddons$lastBreakTick = this.tickCount;
    }
}

