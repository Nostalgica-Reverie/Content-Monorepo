package net.nostalgica.celeritas.tweaks.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.nostalgica.celeritas.tweaks.BlockStamps;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.GetCollisionBoxesEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Particle.class)
public abstract class Particles_Particle {
    @Unique
    private int celeritas$minX, celeritas$minY, celeritas$minZ, celeritas$maxX, celeritas$maxY, celeritas$maxZ;
    /** Newest block change when the remembered range held only air, or -1. */
    @Unique
    private long celeritas$airSince = -1;

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;"))
    private List<AxisAlignedBB> celeritas$skipAir(World world, Entity entity, AxisAlignedBB box, Operation<List<AxisAlignedBB>> original) {
        if (!world.isRemote) return original.call(world, entity, box);
        int minX = MathHelper.floor(box.minX) - 1, minY = MathHelper.floor(box.minY) - 1, minZ = MathHelper.floor(box.minZ) - 1;
        int maxX = MathHelper.ceil(box.maxX), maxY = MathHelper.ceil(box.maxY), maxZ = MathHelper.ceil(box.maxZ);
        long newest = BlockStamps.newest(world, minX >> 4, minZ >> 4, maxX >> 4, maxZ >> 4);
        if (newest >= 0) {
            boolean known = newest == this.celeritas$airSince && minX == this.celeritas$minX && minY == this.celeritas$minY && minZ == this.celeritas$minZ
                    && maxX == this.celeritas$maxX && maxY == this.celeritas$maxY && maxZ == this.celeritas$maxZ;
            if (known) return celeritas$modBoxes(world, box);
            if (BlockStamps.onlyAir(world, minX, minY, minZ, maxX, maxY, maxZ)) {
                this.celeritas$minX = minX;
                this.celeritas$minY = minY;
                this.celeritas$minZ = minZ;
                this.celeritas$maxX = maxX;
                this.celeritas$maxY = maxY;
                this.celeritas$maxZ = maxZ;
                this.celeritas$airSince = newest;
                return celeritas$modBoxes(world, box);
            }
        }
        return original.call(world, entity, box);
    }

    /** Mods can still add boxes to an empty place. */
    @Unique
    private static List<AxisAlignedBB> celeritas$modBoxes(World world, AxisAlignedBB box) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        MinecraftForge.EVENT_BUS.post(new GetCollisionBoxesEvent(world, null, box, boxes));
        return boxes;
    }
}
