package net.nostalgica.benchmark;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.ScreenShotHelper;
import org.lwjgl.opengl.GL11;

import static net.nostalgica.benchmark.Benchmark.check;
import static net.nostalgica.benchmark.Benchmark.log;

final class HudBenchmarks {
    private static final int FRAMES = 3_000;
    private static final int ROUNDS = 4;
    private static final int LINES = 15;
    private static final int SIDEBAR_SLOT = 1;
    private static final String[] NAMES = {"Players online", "\u00a7aCoins: \u00a7f1,234", "\u00a7e\u00a7lwww.example.net", "\u00a77Kills \u00a7c17", "\u00a7nMap\u00a7r: Castle"};

    private final Minecraft mc;

    HudBenchmarks(Minecraft mc) {
        this.mc = mc;
    }

    void run() {
        boolean debug = mc.gameSettings.showDebugInfo;
        float yaw = mc.player.rotationYaw;
        ScoreObjective sidebar = addSidebar();
        mc.getFramebuffer().bindFramebuffer(true);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1F);
        for (int round = 0; round < ROUNDS; round++) {
            boolean capture = round == ROUNDS - 1;
            time("hud", null, false, false, capture);
            time("hud and sidebar", sidebar, false, false, capture);
            time("hud and f3", null, true, false, capture);
            time("hud and f3 while turning", null, true, true, false);
            mc.player.rotationYaw = yaw;
        }
        mc.world.getScoreboard().removeObjective(sidebar);
        mc.gameSettings.showDebugInfo = debug;
        mc.getFramebuffer().unbindFramebuffer();
    }

    private ScoreObjective addSidebar() {
        Scoreboard scoreboard = mc.world.getScoreboard();
        ScoreObjective objective = scoreboard.addScoreObjective("benchmark", IScoreCriteria.DUMMY);
        objective.setDisplayName("\u00a76\u00a7lBENCHMARK");
        for (int line = 0; line < LINES; line++) {
            scoreboard.getOrCreateScore(NAMES[line % NAMES.length] + " " + line, objective).setScorePoints(line);
        }
        check(scoreboard.getSortedScores(objective).size() == LINES, "wrong number of sidebar lines");
        return objective;
    }

    private void time(String name, ScoreObjective sidebar, boolean debug, boolean turning, boolean capture) {
        mc.world.getScoreboard().setObjectiveInDisplaySlot(SIDEBAR_SLOT, sidebar);
        mc.gameSettings.showDebugInfo = debug;
        GL11.glFinish();
        long start = System.nanoTime();
        for (int frame = 0; frame < FRAMES; frame++) {
            if (turning) mc.player.rotationYaw += 0.1F;
            mc.ingameGUI.renderGameOverlay(1);
        }
        long submitted = System.nanoTime() - start;
        GL11.glFinish();
        log("draw " + name + " " + submitted / FRAMES + "ns, with gpu " + (System.nanoTime() - start) / FRAMES + "ns");
        if (capture) capture(name);
    }

    private void capture(String name) {
        GlStateManager.clearColor(0.125F, 0.19F, 0.25F, 1);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        mc.ingameGUI.renderGameOverlay(1);
        ScreenShotHelper.saveScreenshot(mc.gameDir, "benchmark-" + name.replace(' ', '-') + "-" + System.getProperty("keytrace.playtest") + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        mc.getFramebuffer().bindFramebuffer(true);
    }
}
