package net.nostalgica.reveritas.vulkan.shader;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;
import net.nostalgica.reveritas.vulkan.vk.Threads;
import net.nostalgica.reveritas.vulkan.vk.Vk;

/** Compiles Vulkan GLSL with shaderc and keeps the results on disk. */
final class Spirv {
    /** Part of the cache key; change it together with the shaderc options. */
    private static final String OPTIONS = "vulkan1.2 performance lwjgl3.4.3 v1\n";
    private static final int MAGIC = 0x07230203;
    private static final Path DIRECTORY = Path.of(System.getProperty("reveritas.vulkan.cache", ".reveritas-vulkan"));

    /** The disk can be slow, and compiling happens on the render thread. Unwritten entries are lost on exit. */
    private static final ExecutorService WRITER = Threads.worker("Reveritas Vulkan shader cache", 0);

    /** Loads with the first shader the disk does not have. shaderc allows concurrent use of all three. */
    private static final class Compiler {
        static final long HANDLE = Shaderc.shaderc_compiler_initialize();
        static final long OPTIMIZED = options(Shaderc.shaderc_optimization_level_performance), PLAIN = options(Shaderc.shaderc_optimization_level_zero);
    }

    private Spirv() {
    }

    /** SPIR-V in memory the caller frees with memFree. {@code stage} is the GL shader type. */
    static ByteBuffer compile(String source, int stage) throws GlslException {
        Path file = file("", source, stage);
        ByteBuffer cached = read(file);
        if (cached != null) return cached;
        long result = run(source, stage, Compiler.OPTIMIZED);
        try {
            ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
            ByteBuffer copy = MemoryUtil.memAlloc(bytes.remaining());
            MemoryUtil.memCopy(bytes, copy);
            write(file, copy);
            return copy;
        } finally {
            Shaderc.shaderc_result_release(result);
        }
    }

    /** Throws when the source has errors. Remembers sources that passed. */
    static void check(String source, int stage) throws GlslException {
        Path file = file("check ", source, stage);
        ByteBuffer cached = read(file);
        if (cached != null) {
            MemoryUtil.memFree(cached);
            return;
        }
        Shaderc.shaderc_result_release(run(source, stage, Compiler.PLAIN));
        ByteBuffer marker = MemoryUtil.memAlloc(4).putInt(0, MAGIC);
        write(file, marker);
        MemoryUtil.memFree(marker);
    }

    private static long options(int level) {
        long options = Shaderc.shaderc_compile_options_initialize();
        Shaderc.shaderc_compile_options_set_target_env(options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2);
        Shaderc.shaderc_compile_options_set_optimization_level(options, level);
        Shaderc.shaderc_compile_options_set_suppress_warnings(options);
        return options;
    }

    private static long run(String source, int stage, long options) throws GlslException {
        int kind = switch (stage) {
            case GlslShader.VERTEX -> Shaderc.shaderc_vertex_shader;
            case GlslShader.GEOMETRY -> Shaderc.shaderc_geometry_shader;
            default -> Shaderc.shaderc_fragment_shader;
        };
        ByteBuffer text = MemoryUtil.memUTF8(source, false);
        ByteBuffer name = MemoryUtil.memUTF8("0");
        ByteBuffer entry = MemoryUtil.memUTF8("main");
        long result = Shaderc.shaderc_compile_into_spv(Compiler.HANDLE, text, kind, name, entry, options);
        MemoryUtil.memFree(text);
        MemoryUtil.memFree(name);
        MemoryUtil.memFree(entry);
        if (Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success) return result;
        String message = Shaderc.shaderc_result_get_error_message(result);
        Shaderc.shaderc_result_release(result);
        throw new GlslException((message == null ? "unknown error" : message).replaceAll("(?m)^0:(\\d+): error: ", "ERROR: 0:$1: "));
    }

    private static Path file(String prefix, String source, int stage) {
        return DIRECTORY.resolve(hash(prefix + OPTIONS + stage + '\n' + source) + ".spv");
    }

    static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)), 0, 20);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static ByteBuffer read(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length < 4 || (bytes.length & 3) != 0) return null;
            ByteBuffer out = MemoryUtil.memAlloc(bytes.length).put(0, bytes);
            if (out.getInt(0) == MAGIC) return out;
            MemoryUtil.memFree(out);
        } catch (IOException e) {
            Vk.LOGGER.warn("Could not read the shader cache file {}", file, e);
        }
        return null;
    }

    private static void write(Path file, ByteBuffer data) {
        byte[] bytes = new byte[data.remaining()];
        data.get(data.position(), bytes);
        WRITER.execute(() -> {
            try {
                Files.createDirectories(DIRECTORY);
                Path temporary = Files.createTempFile(DIRECTORY, "write", ".tmp");
                Files.write(temporary, bytes);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Vk.LOGGER.warn("Could not write the shader cache file {}", file, e);
            }
        });
    }
}
