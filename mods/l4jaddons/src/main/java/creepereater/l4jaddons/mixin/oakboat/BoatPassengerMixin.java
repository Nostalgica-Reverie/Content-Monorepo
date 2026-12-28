package creepereater.l4jaddons.mixin.oakboat;

import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBoat.class)
public abstract class BoatPassengerMixin extends VehicleEntity {
    protected BoatPassengerMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "getMaxPassengers", at = @At("HEAD"), cancellable = true)
    private void l4jaddons$useSingleSeat(CallbackInfoReturnable<Integer> cir) {
        if (OakBoatFeature.isEnabled() && OakBoatFeature.isOakBoat((AbstractBoat) (Object) this)) {
            cir.setReturnValue(1);
        }
    }

    @Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
    private void l4jaddons$onlyAllowPlayers(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
        if (!OakBoatFeature.isEnabled() || !OakBoatFeature.isOakBoat((AbstractBoat) (Object) this)) {
            return;
        }

        cir.setReturnValue(passenger instanceof Player && this.getPassengers().isEmpty() && !this.isUnderWater());
    }

    @Inject(method = "getSinglePassengerXOffset", at = @At("HEAD"), cancellable = true)
    private void l4jaddons$movePassengerBack(CallbackInfoReturnable<Float> cir) {
        if (OakBoatFeature.isEnabled() && OakBoatFeature.isOakBoat((AbstractBoat) (Object) this)) {
            cir.setReturnValue(-0.55F);
        }
    }

    @Inject(method = "getPassengerAttachmentPoint", at = @At("RETURN"), cancellable = true)
    private void l4jaddons$raisePassenger(Entity passenger, EntityDimensions dimensions, float scaleFactor, CallbackInfoReturnable<Vec3> cir) {
        if (OakBoatFeature.isEnabled() && OakBoatFeature.isOakBoat((AbstractBoat) (Object) this)) {
            cir.setReturnValue(cir.getReturnValue().add(0.0, 0.14, 0.0));
        }
    }
}
