package net.nostalgica.benchmark;

import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityPig;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.opengl.GL11;

import static net.nostalgica.benchmark.Benchmark.check;
import static net.nostalgica.benchmark.Benchmark.log;

final class EntityBenchmarks {
    private static final int READS = 20_000_000;
    private static final int ROTATIONS = 300_000;
    private static final int TICKS = 100;
    private static final int UNLOADS = 20;

    private static float sink;

    private final Minecraft mc;
    private final Method applyRotations = ReflectionHelper.findMethod(RenderLivingBase.class, "applyRotations", "func_77043_a", EntityLivingBase.class, float.class, float.class, float.class);
    private int nextId = -1_000_000;

    EntityBenchmarks(Minecraft mc) {
        this.mc = mc;
    }

    void run() {
        EntityPig pig = new EntityPig(mc.world);
        for (int round = 0; round < 3; round++) timeReads(pig);
        checkData(pig);
        checkUpsideDown();
        for (int round = 0; round < 3; round++) timeRotations(pig);
        timeTicks(500);
        timeUnloads(500, 100);
        timeUnloads(2000, 1000);
    }

    private void timeReads(EntityPig pig) {
        long start = System.nanoTime();
        for (int i = 0; i < READS; i++) sink += pig.getHealth();
        log("read health " + (System.nanoTime() - start) * 100 / READS / 100.0 + "ns");
    }

    private void checkData(EntityPig pig) {
        check(pig.getHealth() == pig.getMaxHealth(), "wrong starting health");
        pig.setHealth(3);
        check(pig.getHealth() == 3, "health did not change");
        check(pig.getDataManager().getAll().size() >= 10, "entity data is missing");
    }

    private void checkUpsideDown() {
        EntityPig pig = new EntityPig(mc.world);
        check(!isUpsideDown(pig), "plain pig is upside down");
        pig.setCustomNameTag("Dinnerbone");
        check(isUpsideDown(pig), "Dinnerbone is not upside down");
    }

    private boolean isUpsideDown(EntityPig pig) {
        FloatBuffer matrix = GLAllocation.createDirectFloatBuffer(16);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        rotate(pig);
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        GlStateManager.popMatrix();
        return matrix.get(5) < 0;
    }

    private void timeRotations(EntityPig pig) {
        GlStateManager.pushMatrix();
        long start = System.nanoTime();
        for (int i = 0; i < ROTATIONS; i++) rotate(pig);
        log("rotate mob for drawing " + (System.nanoTime() - start) / ROTATIONS + "ns");
        GlStateManager.popMatrix();
    }

    private void rotate(EntityPig pig) {
        try {
            applyRotations.invoke(mc.getRenderManager().getEntityRenderObject(pig), pig, 0F, 0F, 0F);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private void timeTicks(int count) {
        List<Entity> pigs = addPigs(count);
        for (int round = 0; round < 5; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < TICKS; i++) mc.world.updateEntities();
            log("client tick with " + count + " pigs " + (System.nanoTime() - start) / TICKS / 1000 + "us");
        }
        unload(pigs);
    }

    private void timeUnloads(int count, int unloaded) {
        long total = 0;
        for (int round = -UNLOADS; round < UNLOADS; round++) {
            int before = mc.world.loadedEntityList.size();
            List<Entity> pigs = addPigs(count);
            Collections.shuffle(pigs, new Random(round));
            List<Entity> gone = pigs.subList(0, unloaded);
            long nanos = unload(gone);
            if (round >= 0) total += nanos;
            check(mc.world.loadedEntityList.size() == before + count - unloaded, "wrong number of mobs left");
            check(Collections.disjoint(mc.world.loadedEntityList, gone), "unloaded mobs are still there");
            unload(pigs);
        }
        log("unload " + unloaded + " of " + count + " mobs " + total / UNLOADS / 1000 + "us");
    }

    private long unload(List<Entity> entities) {
        mc.world.unloadEntities(entities);
        long start = System.nanoTime();
        mc.world.removeAllEntities();
        return System.nanoTime() - start;
    }

    private List<Entity> addPigs(int count) {
        List<Entity> pigs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            EntityPig pig = new EntityPig(mc.world);
            pig.setPosition(mc.player.posX + 3 * (i % 25) - 37, mc.player.posY, mc.player.posZ + 3 * (i / 25 % 20) - 30);
            mc.world.addEntityToWorld(nextId++, pig);
            pigs.add(pig);
        }
        return pigs;
    }
}
