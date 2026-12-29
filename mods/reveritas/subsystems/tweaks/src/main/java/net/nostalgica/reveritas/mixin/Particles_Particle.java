package net.nostalgica.reveritas.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.nostalgica.reveritas.tweaks.BlockStamps;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.GetCollisionBoxesEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Particle.class)
public abstract class Particles_Particle {
    @Unique
    private int reveritas$minX, reveritas$minY, reveritas$minZ, reveritas$maxX, reveritas$maxY, reveritas$maxZ;
    /** Newest block change when the remembered range held only air, or -1. */
    @Unique
    private long reveritas$airSince = -1;

    @WrapOperation(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getCollisionBoxes(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/AxisAlignedBB;)Ljava/util/List;"))
    private List<AxisAlignedBB> reveritas$skipAir(World world, Entity entity, AxisAlignedBB box, Operation<List<AxisAlignedBB>> original) {
        if (!world.isRemote) return original.call(world, entity, box);
        int minX = MathHelper.floor(box.minX) - 1, minY = MathHelper.floor(box.minY) - 1, minZ = MathHelper.floor(box.minZ) - 1;
        int maxX = MathHelper.ceil(box.maxX), maxY = MathHelper.ceil(box.maxY), maxZ = MathHelper.ceil(box.maxZ);
        long newest = BlockStamps.newest(world, minX >> 4, minZ >> 4, maxX >> 4, maxZ >> 4);
        if (newest >= 0) {
            boolean known = newest == this.reveritas$airSince && minX == this.reveritas$minX && minY == this.reveritas$minY && minZ == this.reveritas$minZ
                    && maxX == this.reveritas$maxX && maxY == this.reveritas$maxY && maxZ == this.reveritas$maxZ;
            if (known) return reveritas$modBoxes(world, box);
            if (BlockStamps.onlyAir(world, minX, minY, minZ, maxX, maxY, maxZ)) {
                this.reveritas$minX = minX;
                this.reveritas$minY = minY;
                this.reveritas$minZ = minZ;
                this.reveritas$maxX = maxX;
                this.reveritas$maxY = maxY;
                this.reveritas$maxZ = maxZ;
                this.reveritas$airSince = newest;
                return reveritas$modBoxes(world, box);
            }
        }
        return original.call(world, entity, box);
    }

    /** Mods can still add boxes to an empty place. */
    @Unique
    private static List<AxisAlignedBB> reveritas$modBoxes(World world, AxisAlignedBB box) {
        List<AxisAlignedBB> boxes = new ArrayList<>();
        MinecraftForge.EVENT_BUS.post(new GetCollisionBoxesEvent(world, null, box, boxes));
        return boxes;
    }
}
