package net.nostalgica.benchmark;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod(modid = "benchmark", name = "Benchmark", clientSideOnly = true, acceptedMinecraftVersions = "[1.12.2]")
public final class Benchmark {
    private static final int SHORT = 25;
    private static final int LONG = 60;
    private static final int WARM_UP = Integer.getInteger("benchmark.warmup", LONG);
    private static final int WORLD_TICK_LIMIT = 1000;
    private static final int WORLD_JOINS = 4;
    private static final long FLIGHT_SEED = 1234;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<Runnable> steps = new ArrayDeque<>();
    private int wait = LONG;
    private int worldTicks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        String kind = System.getProperty("benchmark");
        if (kind == null) return;
        steps.add(() -> {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(new GuiMainMenu());
        });
        if (kind.equals("fly")) {
            planFlight();
        } else if (kind.equals("suite")) {
            planFlight();
            planModels();
            planServer();
        } else if (kind.equals("scenes")) {
            planModels();
            planServer();
            planStorage();
        } else if (kind.equals("storage")) {
            planStorage();
        } else if (kind.equals("chunks")) {
            planChunks();
        } else if (kind.equals("print")) {
            startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
            steps.add(WorldPrint::run);
            steps.add(this::leaveWorld);
        } else if (kind.equals("items")) {
            planItems();
        } else if (kind.equals("models")) {
            planModels();
        } else if (kind.equals("server")) {
            planServer();
        } else if (kind.equals("hud")) {
            planHud();
        } else if (kind.equals("views")) {
            planViews();
        } else if (kind.equals("forest")) {
            planForest();
        } else if (kind.equals("memory")) {
            startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
            steps.add(() -> wait = 200);
            steps.add(MemoryUse::report);
            steps.add(this::leaveWorld);
        } else if (kind.equals("light")) {
            planLight();
        } else {
            planPatches();
        }
        steps.add(() -> {
            log("finished");
            mc.shutdown();
        });
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void planFlight() {
        Flight flight = new Flight();
        startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        steps.add(flight::start);
        steps.add(() -> waitForFlight(flight));
        steps.add(this::leaveWorld);
    }

    private void waitForFlight(Flight flight) {
        if (flight.isFlying()) {
            steps.addFirst(() -> waitForFlight(flight));
        }
    }

    private void planChunks() {
        startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        steps.add(() -> {
            ChunkTrips trips = new ChunkTrips();
            trips.start();
            steps.addFirst(() -> waitForTrips(trips));
        });
        steps.add(this::leaveWorld);
    }

    private void waitForTrips(ChunkTrips trips) {
        if (!trips.isDone()) {
            steps.addFirst(() -> waitForTrips(trips));
        }
    }

    private void planViews() {
        Views views = new Views();
        startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT).enableCommands());
        steps.add(() -> showView(views));
        steps.add(this::leaveWorld);
    }

    private void showView(Views views) {
        if (!views.hasNext()) return;
        steps.addFirst(() -> showView(views));
        steps.addFirst(views::capture);
        wait = views.open();
    }

    private void planForest() {
        ForestScene scene = new ForestScene();
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT).setGeneratorOptions(ForestScene.WORLD).enableCommands());
        steps.add(() -> showForest(scene));
        steps.add(this::leaveWorld);
    }

    private void showForest(ForestScene scene) {
        if (!scene.hasNext()) return;
        steps.addFirst(() -> showForest(scene));
        steps.addFirst(scene::finish);
        steps.addFirst(() -> {
            scene.start();
            wait = ForestScene.TICKS;
        });
        scene.open();
        wait = ForestScene.SETTLE_TICKS;
    }

    private void planItems() {
        ItemScene scene = new ItemScene();
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
        steps.add(() -> {
            scene.place();
            wait = LONG;
        });
        steps.add(() -> {
            scene.start();
            wait = ItemScene.TICKS;
        });
        steps.add(scene::finish);
        steps.add(scene::capture);
        steps.add(this::leaveWorld);
    }

    private void planModels() {
        ModelScene scene = new ModelScene();
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
        steps.add(() -> {
            scene.place();
            wait = WARM_UP;
        });
        steps.add(() -> {
            scene.start();
            wait = ModelScene.TICKS;
        });
        steps.add(scene::finish);
        steps.add(scene::pose);
        steps.add(scene::capture);
        steps.add(this::leaveWorld);
    }

    private void planStorage() {
        StorageScene scene = new StorageScene();
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
        steps.add(() -> {
            scene.place();
            wait = WARM_UP;
        });
        steps.add(() -> {
            scene.start();
            wait = StorageScene.TICKS;
        });
        steps.add(scene::finish);
        steps.add(scene::capture);
        if (Boolean.getBoolean("benchmark.looks")) {
            steps.add(() -> {
                scene.pose();
                wait = LONG;
            });
            steps.add(scene::captureLooks);
            steps.add(() -> {
                scene.change();
                wait = LONG;
            });
            steps.add(scene::captureChanged);
            steps.add(() -> {
                scene.poseBoxes();
                wait = LONG;
            });
            steps.add(() -> scene.captureBoxes("closed"));
            steps.add(() -> {
                scene.use(1);
                wait = LONG;
            });
            steps.add(() -> scene.captureBoxes("open"));
            steps.add(() -> {
                scene.use(0);
                scene.breakHalf();
                wait = LONG;
            });
            steps.add(() -> scene.captureBoxes("shut"));
        }
        steps.add(this::leaveWorld);
    }

    private void planServer() {
        ServerScene scene = new ServerScene();
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
        steps.add(() -> {
            scene.place();
            wait = LONG;
        });
        steps.add(() -> tickServer(scene, WARM_UP));
        steps.add(scene::start);
        steps.add(() -> tickServer(scene, ServerScene.TICKS));
        steps.add(scene::finish);
        steps.add(this::leaveWorld);
    }

    private void tickServer(ServerScene scene, int ticks) {
        wait = 0;
        scene.tick();
        if (ticks > 1) steps.addFirst(() -> tickServer(scene, ticks - 1));
    }

    private void planHud() {
        startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
        steps.add(() -> new HudBenchmarks(mc).run());
        steps.add(this::leaveWorld);
    }

    private void planLight() {
        startWorld(new WorldSettings(FLIGHT_SEED, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        steps.add(() -> {
            LightBenchmarks light = new LightBenchmarks(mc.getIntegratedServer());
            light.start();
            steps.addFirst(() -> waitForLight(light));
        });
        steps.add(this::leaveWorld);
    }

    private void waitForLight(LightBenchmarks light) {
        if (light.isAlive()) {
            steps.addFirst(() -> waitForLight(light));
        }
    }

    private void planPatches() {
        for (int join = 1; join <= WORLD_JOINS; join++) {
            startWorld(new WorldSettings(0, GameType.CREATIVE, false, false, WorldType.FLAT));
            if (join == WORLD_JOINS) {
                steps.add(() -> new EntityBenchmarks(mc).run());
                steps.add(() -> mc.displayGuiScreen(new TextBenchmarks()));
                steps.add(() -> mc.displayGuiScreen(null));
                steps.add(() -> {
                    try {
                        mc.getIntegratedServer().addScheduledTask(() -> new BlockTickBenchmarks(mc.getIntegratedServer().getWorld(0)).run()).get();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
            }
            steps.add(this::leaveWorld);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || wait-- > 0 || steps.isEmpty()) return;
        wait = SHORT;
        try {
            steps.remove().run();
        } catch (Throwable t) {
            log("FAILED " + t);
            t.printStackTrace();
            mc.shutdown();
        }
    }

    private void startWorld(WorldSettings settings) {
        steps.add(() -> {
            worldTicks = 0;
            Collectors before = new Collectors();
            long start = System.nanoTime();
            mc.launchIntegratedServer("benchmark-" + System.currentTimeMillis(), "benchmark", settings);
            log("world start " + (System.nanoTime() - start) / 1_000_000 + "ms, " + before.since());
        });
        steps.add(this::waitForWorld);
    }

    private void waitForWorld() {
        if (mc.player != null && mc.world != null) {
            wait = LONG;
        } else if ((worldTicks += SHORT) < WORLD_TICK_LIMIT) {
            steps.addFirst(this::waitForWorld);
        } else {
            throw new IllegalStateException("world did not load");
        }
    }

    private void leaveWorld() {
        Collectors before = new Collectors();
        long start = System.nanoTime();
        mc.world.sendQuittingDisconnectingPacket();
        mc.loadWorld(null);
        mc.displayGuiScreen(new GuiMainMenu());
        log("world leave " + (System.nanoTime() - start) / 1_000_000 + "ms, " + before.since());
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    static void log(String message) {
        System.out.println("BENCHMARK " + message);
    }
}
