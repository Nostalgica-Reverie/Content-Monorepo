package net.nostalgica.reveritas.mixin;

import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.nostalgica.reveritas.csce.OrePlacer;
import net.nostalgica.reveritas.csce.OreWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(WorldServer.class)
public class Ores_WorldServer implements OreWorld {
    @Unique
    private OrePlacer reveritas$placer;

    @Override
    public OrePlacer reveritas$ores() {
        if (reveritas$placer == null) reveritas$placer = new OrePlacer((World) (Object) this);
        return reveritas$placer.isBusy() ? new OrePlacer((World) (Object) this) : reveritas$placer;
    }
}
