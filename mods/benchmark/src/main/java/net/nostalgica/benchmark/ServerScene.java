package net.nostalgica.benchmark;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ScreenShotHelper;

/** What a busy server shows: floating text made of invisible armor stands, a sidebar over many scores, and particles. */
final class ServerScene {
    static final int TICKS = 240;
    private static final int LINES = 150;
    private static final int SCORES = 400;
    private static final int PARTICLES_PER_TICK = 40;
    private static final int FIRST_ID = -4_000_000;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FrameTimes frames = new FrameTimes();
    private int ticks;

    void place() {
        mc.world.setWorldTime(6000);
        mc.player.rotationYaw = -90;
        mc.player.rotationPitch = 0;
        for (int index = 0; index < LINES; index++) {
            EntityArmorStand line = new EntityArmorStand(mc.world);
            line.setInvisible(true);
            line.setNoGravity(true);
            line.setAlwaysRenderNameTag(true);
            line.setCustomNameTag("\u00a7eLine " + index + " of \u00a7bfloating text");
            line.setPosition(mc.player.posX + 12, mc.player.posY - 1 + index / 10 * 0.4, mc.player.posZ + (index % 10 - 4.5) * 2.5);
            mc.world.addEntityToWorld(FIRST_ID - index, line);
        }
        Scoreboard scoreboard = mc.world.getScoreboard();
        ScoreObjective sidebar = scoreboard.addScoreObjective("sidebar", IScoreCriteria.DUMMY);
        for (int index = 0; index < SCORES; index++) scoreboard.getOrCreateScore("player" + index, sidebar).setScorePoints(index);
        scoreboard.setObjectiveInDisplaySlot(1, sidebar);
    }

    void start() {
        frames.start();
    }

    /** Returns whether the scene goes on. */
    boolean tick() {
        for (int index = 0; index < PARTICLES_PER_TICK; index++) {
            mc.world.spawnParticle(index % 2 == 0 ? EnumParticleTypes.FIREWORKS_SPARK : EnumParticleTypes.CRIT, mc.player.posX + 6 + index % 5, mc.player.posY + 3, mc.player.posZ - 5 + index % 10, 0.1, 0.2, 0);
        }
        return ticks++ < TICKS;
    }

    void finish() {
        frames.stop(LINES + " lines of floating text");
        ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-server-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }
}
