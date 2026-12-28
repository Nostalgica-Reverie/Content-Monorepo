package creepereater.l4jaddons.client.mixin.oakboat;

import creepereater.l4jaddons.features.oakboat.OakBoatFeature;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class BoatParticlesMixin extends VehicleEntity {
    protected BoatParticlesMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void l4jaddons$spawnWake(CallbackInfo ci) {
        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!this.level().isClientSide() || !OakBoatFeature.isEnabled() || !OakBoatFeature.isOakBoat(boat)) {
            return;
        }
        if (this.getPassengers().isEmpty()) {
            return;
        }
        if (!this.isInWater() && !boat.isUnderWater()) {
            return;
        }

        Vec3 velocity = this.getDeltaMovement();
        double speedSq = velocity.x * velocity.x + velocity.z * velocity.z;
        if (speedSq < 0.0025) {
            return;
        }

        Vec3 dir = new Vec3(velocity.x, 0.0, velocity.z).normalize();
        Vec3 side = new Vec3(-dir.z, 0.0, dir.x);
        this.l4jaddons$spawnSplash(dir, side, 0.55);
        this.l4jaddons$spawnSplash(dir, side, -0.55);
    }

    @Unique
    private void l4jaddons$spawnSplash(Vec3 dir, Vec3 side, double sideOffset) {
        double x = this.getX() + side.x * sideOffset + dir.x * 0.7 + (this.random.nextDouble() - 0.5) * 0.2;
        double y = this.getY() + 0.15 + this.random.nextDouble() * 0.15;
        double z = this.getZ() + side.z * sideOffset + dir.z * 0.7 + (this.random.nextDouble() - 0.5) * 0.2;
        double vx = side.x * sideOffset * 0.04 - dir.x * (0.03 + this.random.nextDouble() * 0.04);
        double vy = 0.05 + this.random.nextDouble() * 0.12;
        double vz = side.z * sideOffset * 0.04 - dir.z * (0.03 + this.random.nextDouble() * 0.04);
        this.level().addParticle(ParticleTypes.SPLASH, x, y, z, vx, vy, vz);
    }
}

