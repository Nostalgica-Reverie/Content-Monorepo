package creepereater.l4jaddons.features.oakboat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BoatCrash {
    private BoatCrash() {
    }

    public static boolean shouldBreak(AbstractBoat boat, AABB startBox, double startX, double startZ, double velX, double velZ) {
        if (!OakBoatFeature.isEnabled() || !OakBoatFeature.isOakBoat(boat)) {
            return false;
        }

        double speed = velX * velX + velZ * velZ;
        if (speed < OakBoatFeature.BREAK_SPEED) {
            return false;
        }

        if (!hitsBlock(boat, startBox, velX, velZ)) {
            return false;
        }

        if (boat.horizontalCollision) {
            return true;
        }

        return lostForwardMovement(boat, startX, startZ, speed, velX, velZ);
    }

    public static void breakBoat(AbstractBoat boat) {
        if (!(boat.level() instanceof ServerLevel level)) {
            return;
        }
        if (!OakBoatFeature.isEnabled() || !boat.isAlive() || !OakBoatFeature.isOakBoat(boat)) {
            return;
        }

        boat.ejectPassengers();
        boat.spawnAtLocation(level, new ItemStack(Items.STICK, 2));
        boat.spawnAtLocation(level, new ItemStack(Items.OAK_PLANKS, 3));
        boat.discard();
    }

    private static boolean hitsBlock(AbstractBoat boat, AABB startBox, double velX, double velZ) {
        AABB path = startBox.expandTowards(velX, 0.0, velZ).inflate(0.05);
        return boat.level().getBlockCollisions(boat, path).iterator().hasNext();
    }

    private static boolean lostForwardMovement(AbstractBoat boat, double startX, double startZ, double speed, double velX, double velZ) {
        Vec3 dir = new Vec3(velX, 0.0, velZ).normalize();
        double movedX = boat.getX() - startX;
        double movedZ = boat.getZ() - startZ;
        double forward = movedX * dir.x + movedZ * dir.z;
        return forward < Math.sqrt(speed) * 0.7;
    }
}
