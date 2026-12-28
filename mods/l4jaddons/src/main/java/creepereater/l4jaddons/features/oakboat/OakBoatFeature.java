package creepereater.l4jaddons.features.oakboat;

import creepereater.l4jaddons.config.L4JAddonsCommonConfig;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class OakBoatFeature {
    public static final double MAX_SPEED = 8.0 / 20.0;
    public static final double BREAK_SPEED = 0.06 * 0.06;

    private OakBoatFeature() {
    }

    public static void init() {
        BoatPackets.init();
    }

    public static boolean isEnabled() {
        return L4JAddonsCommonConfig.isEnabled(Tweak.OAK_BOAT);
    }

    public static boolean isOakBoat(Entity entity) {
        return entity instanceof AbstractBoat boat && isOakBoat(boat);
    }

    public static boolean isOakBoat(AbstractBoat boat) {
        // On 1.21.1, Nostalgic Tweaks drops the old planks and sticks whenever a boat is asked for its item
        //? if >=1.21.11 {
        ItemStack stack = boat.getPickResult();
        return stack.is(Items.OAK_BOAT);
        //?} else {
        /*return boat.getVariant() == AbstractBoat.Type.OAK && !(boat instanceof net.minecraft.world.entity.vehicle.ChestBoat);
        *///?}
    }
}
