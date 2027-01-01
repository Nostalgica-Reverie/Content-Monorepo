package net.nostalgica.reveritas.spark;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import org.embeddedt.embeddium.impl.render.viewport.Viewport;
import org.jetbrains.annotations.Nullable;
import org.taumc.celeritas.CeleritasVintage;
import org.taumc.celeritas.impl.render.model.ModelQuads;
import org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer;

public final class Sight {
    private static final double MARGIN = 1;
    private static final double SCALE = 0.2;
    private static final Class<?>[] DRAWS = {BufferBuilder.class, Entity.class, float.class, float.class, float.class, float.class, float.class, float.class};
    private static final String[] KNOWN = {"net.nostalgica.reveritas.mixin.Particles_Particle", "net.nostalgica.reveritas.mixin.Sight_Particle"};
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("Particle", "Barrier", "ParticleBreaking", "ParticleCloud", "ParticleCrit", "ParticleDigging",
        "ParticleDragonBreath", "ParticleFallingDust", "ParticleFirework$Spark", "ParticleFlame", "ParticleHeart", "ParticleLava", "ParticleNote", "ParticlePortal",
        "ParticleRedstone", "ParticleSmokeNormal", "ParticleSnowShovel"));

    private static final ClassValue<Boolean> IS_SMALL = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return findSmall(type);
        }
    };

    @Nullable
    private static CeleritasWorldRenderer renderer;
    @Nullable
    private static Viewport view;
    private static boolean checksSections;

    private Sight() {
    }

    private static boolean findSmall(Class<?> type) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            for (Method method : at.getDeclaredMethods()) {
                if (method.getReturnType() != void.class || !Arrays.equals(method.getParameterTypes(), DRAWS)) continue;
                String name = at.getName();
                String prefix = "net.minecraft.client.particle.";
                return name.startsWith(prefix) && SMALL.contains(name.substring(prefix.length())) && ModelQuads.isVanilla(at, KNOWN) && ModelQuads.isVanilla(Particle.class, KNOWN);
            }
        }
        return false;
    }

    public static void begin() {
        renderer = CeleritasWorldRenderer.instanceNullable();
        view = renderer == null ? null : renderer.getLastViewport();
        checksSections = CeleritasVintage.options().performance.useEntityCulling;
    }

    public static boolean sees(Particle particle) {
        if (view == null || !IS_SMALL.get(particle.getClass())) return true;
        SightParticle at = (SightParticle) particle;
        double x = at.reveritas$x(), y = at.reveritas$y(), z = at.reveritas$z();
        double lastX = at.reveritas$lastX(), lastY = at.reveritas$lastY(), lastZ = at.reveritas$lastZ();
        double margin = MARGIN + SCALE * Math.abs(at.reveritas$scale());
        double minX = Math.min(x, lastX) - margin, minY = Math.min(y, lastY) - margin, minZ = Math.min(z, lastZ) - margin;
        double maxX = Math.max(x, lastX) + margin, maxY = Math.max(y, lastY) + margin, maxZ = Math.max(z, lastZ) + margin;
        if (!(maxX - minX < 64 && maxY - minY < 64 && maxZ - minZ < 64)) return true;
        return view.isBoxVisible(minX, minY, minZ, maxX, maxY, maxZ) && (!checksSections || renderer.isBoxVisible(minX, minY, minZ, maxX, maxY, maxZ));
    }

    public static boolean hidesBody(Entity entity) {
        if (entity instanceof EntityPlayer || entity.isGlowing() || !entity.getAlwaysRenderNameTagForRender() || !CeleritasVintage.options().performance.useEntityCulling) return false;
        CeleritasWorldRenderer renderer = CeleritasWorldRenderer.instanceNullable();
        if (renderer == null) return false;
        AxisAlignedBB box = entity.getRenderBoundingBox();
        return !renderer.isBoxVisible(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }
}
