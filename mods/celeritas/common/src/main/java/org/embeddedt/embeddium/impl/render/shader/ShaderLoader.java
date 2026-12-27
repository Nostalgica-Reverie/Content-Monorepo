package org.embeddedt.embeddium.impl.render.shader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.embeddedt.embeddium.impl.gl.shader.GlShader;
import org.embeddedt.embeddium.impl.gl.shader.ShaderConstants;
import org.embeddedt.embeddium.impl.gl.shader.ShaderParser;
import org.embeddedt.embeddium.impl.gl.shader.ShaderType;
import org.taumc.celeritas.lwjgl.GLExtension;

import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

public class ShaderLoader {
    /**
     * Creates an OpenGL shader from GLSL sources. The GLSL source file should be made available on the classpath at the
     * path of `/assets/{namespace}/shaders/{path}`. User defines can be used to declare variables in the shader source
     * after the version header, allowing for conditional compilation with macro code.
     *
     * @param type The type of shader to create
     * @param name The identifier used to locate the shader source file
     * @param constants A list of constants for shader specialization
     * @return An OpenGL shader object compiled with the given user defines
     */
    public static GlShader loadShader(ShaderType type, String name, ShaderConstants constants) {
        return loadShader(type, name, constants, Map.of());
    }

    /**
     * Like {@link #loadShader(ShaderType, String, ShaderConstants)}, but imports of names in {@code generatedSources}
     * resolve to the given source instead of the classpath.
     */
    public static GlShader loadShader(ShaderType type, String name, ShaderConstants constants, Map<String, String> generatedSources) {
        return new GlShader(type, name, downgradeIfNeeded(type, ShaderParser.parseShader(getShaderSource(name), sourceProvider(generatedSources), constants.with(type.stageDefine))));
    }

    public static Function<String, String> sourceProvider(Map<String, String> generatedSources) {
        return name -> {
            String generated = generatedSources.get(name);
            return generated != null ? generated : getShaderSource(name);
        };
    }

    private static final Pattern VERSION_DIRECTIVE = Pattern.compile("^#version\\s+(\\d+).*$", Pattern.MULTILINE);
    private static final Pattern IN_PARAM = Pattern.compile("^in ", Pattern.MULTILINE);
    private static final Pattern OUT_PARAM = Pattern.compile("^out ", Pattern.MULTILINE);
    private static final String LEGACY_PREAMBLE = String.join("\n",
            "#version 120",
            "#define LEGACY",
            "#define uint unsigned int",
            "#define texture texture2D",
            "#define textureLod texture2DLod"
    ) + "\n";

    public static boolean useLegacyGlsl() {
        return !LWJGL.isOpenGLVersionSupported(3, 2);
    }

    /**
     * {@return whether {@link #useLegacyGlsl() legacy} shaders are rewritten to GLSL 1.20 with {@code LEGACY} defined,
     * relying on {@code EXT_gpu_shader4}} Otherwise, legacy shaders are lowered to GLSL 1.30, which has everything the
     * terrain shaders need except texture buffers. GL 3.0 made the extension core, so some GL 3.0/3.1 drivers don't
     * advertise it.
     */
    public static boolean useGlsl120() {
        return useLegacyGlsl() && (!LWJGL.isOpenGLVersionSupported(3, 0) || LWJGL.isExtensionSupported(GLExtension.EXT_gpu_shader4));
    }

    public static String downgradeIfNeeded(ShaderType type, String shaderSource) {
        if (!useLegacyGlsl()) {
            return shaderSource;
        }

        if (type != ShaderType.VERTEX && type != ShaderType.FRAGMENT) {
            throw new IllegalStateException("Cannot load non-vertex/fragment shader on old GL");
        }

        return useGlsl120() ? downgradeToGlsl120(type, shaderSource) : capGlslVersion(shaderSource, 130);
    }

    private static String downgradeToGlsl120(ShaderType type, String shaderSource) {
        shaderSource = VERSION_DIRECTIVE.matcher(shaderSource).replaceFirst(LEGACY_PREAMBLE);
        shaderSource = IN_PARAM.matcher(shaderSource).replaceAll(type == ShaderType.VERTEX ? "attribute " : "varying ");
        return OUT_PARAM.matcher(shaderSource).replaceAll("varying ");
    }

    /**
     * Lowers the {@code #version} directive to the given version. Shaders that already target it or older are unchanged.
     */
    private static String capGlslVersion(String shaderSource, int maxVersion) {
        Matcher version = VERSION_DIRECTIVE.matcher(shaderSource);

        if (!version.find() || Integer.parseInt(version.group(1)) <= maxVersion) {
            return shaderSource;
        }

        return version.replaceFirst("#version " + maxVersion);
    }

    public static String getShaderSource(String name) {
        String[] splitStr;
        if(name.contains(":")) {
            splitStr = name.split(":", 2);
        } else {
            splitStr = new String[] { "minecraft", name };
        }
        String path = String.format("/assets/%s/shaders/%s", splitStr[0], splitStr[1]);

        try (InputStream in = ShaderLoader.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new RuntimeException("Shader not found: " + path);
            }

            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read shader source for " + path, e);
        }
    }
}
