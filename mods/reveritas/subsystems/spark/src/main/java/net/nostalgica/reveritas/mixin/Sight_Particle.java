package net.nostalgica.reveritas.mixin;

import net.minecraft.client.particle.Particle;
import net.nostalgica.reveritas.spark.SightParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Particle.class)
public abstract class Sight_Particle implements SightParticle {
    @Shadow
    protected double posX, posY, posZ, prevPosX, prevPosY, prevPosZ;
    @Shadow
    protected float particleScale;

    @Override
    public double reveritas$x() {
        return this.posX;
    }

    @Override
    public double reveritas$y() {
        return this.posY;
    }

    @Override
    public double reveritas$z() {
        return this.posZ;
    }

    @Override
    public double reveritas$lastX() {
        return this.prevPosX;
    }

    @Override
    public double reveritas$lastY() {
        return this.prevPosY;
    }

    @Override
    public double reveritas$lastZ() {
        return this.prevPosZ;
    }

    @Override
    public float reveritas$scale() {
        return this.particleScale;
    }
}
