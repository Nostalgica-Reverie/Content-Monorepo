package net.nostalgica.celeritas.vulkan.gl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.nostalgica.celeritas.vulkan.shader.FixedFunction;
import net.nostalgica.celeritas.vulkan.vk.Threads;
import net.nostalgica.celeritas.vulkan.vk.Vk;

/**
 * Compiles the pipelines of earlier sessions and of common game content on a background thread, so the render thread
 * does not have to at the first draw. Everything but the compiling itself happens on the render thread.
 */
public final class PipelineWarmup {
    /** Change it and record the shipped recipes again when the recipe, Pipelines.packState, Pipelines.packRaster or FixedKey change. */
    private static final int VERSION = 1;
    /** More than a few shader packs need. The oldest recipes go first. */
    private static final int LIMIT = 2048;
    private static final int SAVE_SECONDS = 30;
    /** As much as a main thread has, because shader compilers of drivers recurse deeply. */
    private static final long STACK_BYTES = 8L << 20;

    /** Null while there is no cache directory. */
    private static ExecutorService worker;
    private static volatile boolean stopping;
    private static final AtomicBoolean SAVING = new AtomicBoolean();

    private static List<String> known = List.of();
    private static final Set<String> USED = Collections.synchronizedSet(new LinkedHashSet<>());
    private static final Map<String, List<String>> BY_PROGRAM = new HashMap<>();
    static final Map<String, FutureTask<Long>> TASKS = new HashMap<>();
    static int reused, compiled;

    private PipelineWarmup() {
    }

    /** Queues the pipelines of fixed-function shaders. Those of other programs follow when the program is linked. */
    public static void start() {
        if (Vk.cacheDirectory == null) return;
        stopping = false;
        worker = Threads.worker("Reveritas Vulkan pipelines", STACK_BYTES);
        Pipelines.openCache();
        known = read();
        Set<String> recipes = new LinkedHashSet<>(known);
        recipes.addAll(shipped());
        for (String recipe : recipes) BY_PROGRAM.computeIfAbsent(recipe.substring(0, recipe.indexOf(' ')), missing -> new ArrayList<>()).add(recipe);
        for (String recipe : recipes) {
            String identity = recipe.substring(0, recipe.indexOf(' '));
            int key = identity.indexOf(':');
            if (key < 0) continue;
            try {
                FutureTask<GlProgram> program = FixedFunction.prepare(identity.substring(key + 1));
                queue(recipe, () -> {
                    program.run();
                    // The generator can change between versions, and then the recorded vertex layout does not fit.
                    if (!program.get().identity.equals(identity)) throw new IllegalStateException("Outdated pipeline");
                    return program.get();
                });
            } catch (RuntimeException e) {
                Vk.LOGGER.warn("Ignoring a broken pipeline recipe", e);
            }
        }
        int count = TASKS.size();
        long begin = System.nanoTime();
        worker.execute(() -> Vk.LOGGER.info("Prepared {} pipelines in {} ms", count, (System.nanoTime() - begin) / 1_000_000));
    }

    /** Call after a GL program was linked. */
    static void linked(GlProgram program) {
        if (worker == null) return;
        for (String recipe : BY_PROGRAM.getOrDefault(program.identity, List.of())) {
            try {
                queue(recipe, () -> program);
            } catch (RuntimeException e) {
                Vk.LOGGER.warn("Ignoring a broken pipeline recipe", e);
            }
        }
    }

    private static void queue(String recipe, Callable<GlProgram> program) {
        if (TASKS.containsKey(recipe)) return;
        String[] parts = recipe.split(" ");
        int topology = Integer.parseInt(parts[1]);
        long state = Long.parseUnsignedLong(parts[2], 16), raster = Long.parseUnsignedLong(parts[3], 16);
        int layoutStart = 7 + Integer.parseInt(parts[6]);
        int[] colors = integers(parts, 7, layoutStart), layout = integers(parts, layoutStart, parts.length);
        int formatId = GlFramebuffers.intern(colors, Integer.parseInt(parts[4]), Integer.parseInt(parts[5]));
        GlFramebuffers.Formats formats = GlFramebuffers.formats(formatId);
        FutureTask<Long> task = new FutureTask<>(() -> Pipelines.create(program.call(), layout, formatId, formats, topology, state, raster));
        TASKS.put(recipe, task);
        // Joins instead of only running it: the shader modules must stay until the render thread is done with a task it took over.
        worker.execute(() -> {
            if (!stopping) join(task);
        });
    }

    private static int[] integers(String[] parts, int from, int to) {
        return Arrays.stream(parts, from, to).mapToInt(Integer::parseInt).toArray();
    }

    /** Text that means the same pipeline in every session. */
    private static String recipe(GlProgram program, int[] layout, GlFramebuffers.Formats formats, int topology, long state, long raster) {
        StringBuilder out = new StringBuilder(program.identity).append(' ').append(topology)
                .append(' ').append(Long.toHexString(state)).append(' ').append(Long.toHexString(raster))
                .append(' ').append(formats.depth()).append(' ').append(formats.stencil()).append(' ').append(formats.color().length);
        for (int color : formats.color()) out.append(' ').append(color);
        for (int value : layout) out.append(' ').append(value);
        return out.toString();
    }

    /** The prepared pipeline, or 0 when the caller has to create it. */
    static long take(GlProgram program, int[] layout, GlFramebuffers.Formats formats, int topology, long state, long raster) {
        if (worker == null) return 0;
        String recipe = recipe(program, layout, formats, topology, state, raster);
        USED.add(recipe);
        FutureTask<Long> task = TASKS.remove(recipe);
        Long pipeline = task == null ? null : join(task);
        if (pipeline != null) {
            reused++;
            return pipeline;
        }
        compiled++;
        // A crash or a killed process never reaches stop().
        if (SAVING.compareAndSet(false, true)) CompletableFuture.delayedExecutor(SAVE_SECONDS, TimeUnit.SECONDS, worker).execute(PipelineWarmup::save);
        return 0;
    }

    /** Result of the task, which runs here when no thread has started it yet. Null when it failed. */
    public static <T> T join(FutureTask<T> task) {
        task.run();
        try {
            return task.get();
        } catch (ExecutionException e) {
            Vk.LOGGER.debug("Could not prepare a pipeline", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    /** Runs the action once no queued pipeline can need the objects it frees. */
    public static void afterQueued(Runnable action) {
        if (worker == null) action.run();
        else worker.execute(action);
    }

    /** Stops compiling and saves. Call before the device or the window goes away. */
    static void stop() {
        if (worker == null) return;
        stopping = true;
        worker.shutdown();
        try {
            if (!worker.awaitTermination(5, TimeUnit.SECONDS)) Vk.LOGGER.warn("A pipeline is still compiling");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        worker = null;
        Vk.LOGGER.info("Used {} prepared pipelines and compiled {}", reused, compiled);
        save();
    }

    private static Path file() {
        return Vk.cacheDirectory.resolve("vulkan-pipelines.txt");
    }

    /** Recipes only fit a device that has the same features. The driver version does not matter. */
    private static String header() {
        return "v" + VERSION + ' ' + Vk.vendorId + ' ' + Vk.deviceName + ' ' + Vk.extendedDynamicState + ' ' + Vk.dynamicRendering + ' ' + Vk.instanceDivisor
                + ' ' + Vk.fillModeNonSolid + ' ' + Vk.logicOp + ' ' + Vk.geometryShader;
    }

    private static List<String> read() {
        try {
            if (!Files.isRegularFile(file())) return List.of();
            List<String> lines = Files.readAllLines(file());
            if (!lines.isEmpty() && lines.getFirst().equals(header())) return lines.stream().skip(1).filter(line -> line.indexOf(' ') > 0).toList();
        } catch (IOException e) {
            Vk.LOGGER.warn("Could not read the pipeline recipes", e);
        }
        return List.of();
    }

    /**
     * Recipes of common game content for the first launch, as far as this device can use them. The file is recorded with
     * celeritas.vulkan.legacyRenderPasses, because only then recipes hold the state that some drivers bake.
     */
    static List<String> shipped() {
        try (InputStream in = PipelineWarmup.class.getResourceAsStream("/assets/celeritas-vulkan/vulkan-pipelines.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(PipelineWarmup::adapt).filter(Objects::nonNull).distinct().toList();
        } catch (IOException | RuntimeException e) {
            Vk.LOGGER.warn("Could not read the shipped pipeline recipes", e);
            return List.of();
        }
    }

    /** The recipe as this device records it, or null when it lacks a feature or format. */
    private static String adapt(String recipe) {
        String[] parts = recipe.split(" ");
        if (!Pipelines.supported(Long.parseUnsignedLong(parts[2], 16))) return null;
        int layoutStart = 7 + Integer.parseInt(parts[6]);
        for (int i = layoutStart + 2 + Integer.parseInt(parts[layoutStart]) * 2; i < parts.length; i += 2) {
            int format = Integer.parseInt(parts[i]);
            if (format != 0 && !Pipelines.vertexFormat(format)) return null;
        }
        if (Vk.extendedDynamicState) parts[3] = "0";
        return String.join(" ", parts);
    }

    private static synchronized void save() {
        SAVING.set(false);
        Pipelines.saveCache();
        LinkedHashSet<String> recipes;
        synchronized (USED) {
            recipes = new LinkedHashSet<>(USED);
        }
        recipes.addAll(known);
        List<String> lines = new ArrayList<>(recipes.size() + 1);
        lines.add(header());
        recipes.stream().limit(LIMIT).forEach(lines::add);
        try {
            Files.createDirectories(Vk.cacheDirectory);
            Path temporary = file().resolveSibling(file().getFileName() + ".tmp");
            Files.write(temporary, lines);
            Files.move(temporary, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Vk.LOGGER.warn("Could not save the pipeline recipes", e);
        }
    }
}
