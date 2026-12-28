package creepereater.l4jaddons.features.oakboat;

import creepereater.l4jaddons.L4JAddons;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import wily.factoryapi.FactoryEvent;
import wily.factoryapi.base.network.CommonNetwork;

public final class BoatPackets {
    private BoatPackets() {
    }

    public static void init() {
        FactoryEvent.registerPayload(registry -> registry.register(true, BreakBoatPayload.ID));
    }

    public record BreakBoatPayload(int entityId) implements CommonNetwork.Payload {
        public static final CommonNetwork.Identifier<BreakBoatPayload> ID = CommonNetwork.Identifier.create(
            Identifier.fromNamespaceAndPath(L4JAddons.MOD_ID, "break_oak_boat"),
            buffer -> new BreakBoatPayload(buffer.get().readVarInt())
        );

        @Override
        public void apply(Context context) {
            context.executor().execute(() -> {
            Entity entity = context.player().level().getEntity(entityId);
            if (!(entity instanceof AbstractBoat boat)) {
                return;
            }
            if (context.player().getVehicle() != boat) {
                return;
            }
            if (boat.getControllingPassenger() != context.player()) {
                return;
            }

            BoatCrash.breakBoat(boat);
        });
        }

        @Override
        public void encode(CommonNetwork.PlayBuf buffer) {
            buffer.get().writeVarInt(entityId);
        }

        @Override
        public CommonNetwork.Identifier<? extends CommonNetwork.Payload> identifier() {
            return ID;
        }
    }
}
