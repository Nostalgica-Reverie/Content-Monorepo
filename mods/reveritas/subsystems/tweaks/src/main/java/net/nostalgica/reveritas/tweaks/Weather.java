package net.nostalgica.reveritas.tweaks;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.lwjgl.opengl.GL11;

public final class Weather {
    private static final ResourceLocation RAIN = new ResourceLocation("textures/environment/rain.png");
    private static final ResourceLocation SNOW = new ResourceLocation("textures/environment/snow.png");
    private static final int FANCY_RADIUS = 10;
    private static final int FAST_RADIUS = 5;
    private static final int COLUMNS = (2 * FANCY_RADIUS + 1) * (2 * FANCY_RADIUS + 1);
    private static final int VERTEX_BYTES = 28;

    private static final Random RANDOM = new Random();
    private static final ByteBuffer VERTICES = ByteBuffer.allocateDirect(COLUMNS * 4 * VERTEX_BYTES).order(ByteOrder.nativeOrder());

    private static final boolean[] snow = new boolean[COLUMNS];
    private static final int[] columnX = new int[COLUMNS], columnZ = new int[COLUMNS], bottom = new int[COLUMNS], top = new int[COLUMNS], light = new int[COLUMNS];
    private static final float[] distance = new float[COLUMNS];
    private static final double[] offsetU = new double[COLUMNS], offsetV = new double[COLUMNS];
    private static final float[] driftU = new float[COLUMNS], driftV = new float[COLUMNS];
    private static int count;

    private static WeakReference<World> seen = new WeakReference<>(null);
    private static int tick, eyeY, radius;
    private static double entityX, entityY, entityZ;

    private Weather() {
    }

    public static void draw(Entity entity, float strength, float partialTicks, int ticks, boolean fancy, float[] slantX, float[] slantZ) {
        Minecraft mc = Minecraft.getMinecraft();
        double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks;
        double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks;
        double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks;
        collect(mc.world, entity, MathHelper.floor(y), ticks, fancy ? FANCY_RADIUS : FAST_RADIUS);
        if (count == 0) return;

        GlStateManager.disableCull();
        GlStateManager.glNormal3f(0, 1, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        GlStateManager.color(1, 1, 1, 1);
        int centerX = MathHelper.floor(entity.posX), centerZ = MathHelper.floor(entity.posZ);
        float time = ticks + partialTicks;
        double fall = -((ticks & 511) + partialTicks) / 512.0F;
        for (int i = 0; i < count; i++) {
            int cx = columnX[i], cz = columnZ[i];
            int slant = (cz - centerZ + 16) * 32 + cx - centerX + 16;
            double slantedX = slantX[slant] * 0.5, slantedZ = slantZ[slant] * 0.5;
            double u, v;
            float alpha;
            if (snow[i]) {
                u = offsetU[i] + time * 0.01 * driftU[i];
                v = fall + (offsetV[i] + time * driftV[i] * 0.001);
                alpha = ((1 - distance[i] * distance[i]) * 0.3F + 0.5F) * strength;
            } else {
                u = 0;
                v = -((double) (ticks + cx * cx * 3121 + cx * 45238971 + cz * cz * 418711 + cz * 13761 & 31) + partialTicks) / 32 * (3 + offsetU[i]);
                alpha = ((1 - distance[i] * distance[i]) * 0.5F + 0.5F) * strength;
            }
            int color = 0xFFFFFF | (int) (alpha * 255) << 24;
            float x0 = (float) (cx - slantedX + 0.5 - x), x1 = (float) (cx + slantedX + 0.5 - x);
            float z0 = (float) (cz - slantedZ + 0.5 - z), z1 = (float) (cz + slantedZ + 0.5 - z);
            float y0 = (float) (bottom[i] - y), y1 = (float) (top[i] - y);
            float u0 = (float) u, u1 = (float) (1 + u);
            float v0 = (float) (bottom[i] * 0.25 + v), v1 = (float) (top[i] * 0.25 + v);
            put(x0, y1, z0, u0, v0, color, light[i]);
            put(x1, y1, z1, u1, v0, color, light[i]);
            put(x1, y0, z1, u1, v1, color, light[i]);
            put(x0, y0, z0, u0, v1, color, light[i]);
            if (i + 1 == count || snow[i + 1] != snow[i]) flush(mc, snow[i] ? SNOW : RAIN);
        }
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
    }

    private static void put(float x, float y, float z, float u, float v, int color, int light) {
        VERTICES.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v).putInt(color).putInt(light);
    }

    private static void flush(Minecraft mc, ResourceLocation texture) {
        mc.getTextureManager().bindTexture(texture);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.PARTICLE_POSITION_TEX_COLOR_LMAP);
        VERTICES.flip();
        buffer.putBulkData(VERTICES);
        VERTICES.clear();
        Tessellator.getInstance().draw();
    }

    private static void collect(World world, Entity entity, int newEyeY, int newTick, int newRadius) {
        if (seen.get() == world && tick == newTick && eyeY == newEyeY && radius == newRadius && entityX == entity.posX && entityY == entity.posY && entityZ == entity.posZ) return;
        seen = new WeakReference<>(world);
        tick = newTick;
        eyeY = newEyeY;
        radius = newRadius;
        entityX = entity.posX;
        entityY = entity.posY;
        entityZ = entity.posZ;
        count = 0;
        int centerX = MathHelper.floor(entityX), centerY = MathHelper.floor(entityY), centerZ = MathHelper.floor(entityZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = centerZ - radius; z <= centerZ + radius; z++) {
            for (int x = centerX - radius; x <= centerX + radius; x++) {
                Biome biome = world.getBiome(pos.setPos(x, 0, z));
                if (!biome.canRain() && !biome.getEnableSnow()) continue;
                int ground = world.getPrecipitationHeight(pos).getY();
                int low = Math.max(centerY - radius, ground), high = Math.max(centerY + radius, ground);
                if (low == high) continue;
                int i = count++;
                columnX[i] = x;
                columnZ[i] = z;
                bottom[i] = low;
                top[i] = high;
                float temperature = biome.getTemperature(pos.setPos(x, low, z));
                snow[i] = world.getBiomeProvider().getTemperatureAtHeight(temperature, ground) < 0.15F;
                RANDOM.setSeed(x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761);
                offsetU[i] = RANDOM.nextDouble();
                if (snow[i]) {
                    driftU[i] = (float) RANDOM.nextGaussian();
                    offsetV[i] = RANDOM.nextDouble();
                    driftV[i] = (float) RANDOM.nextGaussian();
                }
                double dx = x + 0.5F - entityX, dz = z + 0.5F - entityZ;
                distance[i] = MathHelper.sqrt(dx * dx + dz * dz) / radius;
                int packed = world.getCombinedLight(pos.setPos(x, Math.max(ground, eyeY), z), 0);
                light[i] = snow[i] ? (packed * 3 + 0xF000F0) / 4 : packed;
            }
        }
    }
}
