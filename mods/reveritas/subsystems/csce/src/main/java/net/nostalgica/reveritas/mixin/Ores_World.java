package net.nostalgica.reveritas.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(World.class)
public interface Ores_World {
    @Accessor("scheduledUpdatesAreImmediate")
    boolean reveritas$updatesAreImmediate();
}
