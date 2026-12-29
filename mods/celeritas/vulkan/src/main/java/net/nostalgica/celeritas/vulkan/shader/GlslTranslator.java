package net.nostalgica.celeritas.vulkan.shader;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.nostalgica.celeritas.vulkan.gl.Attr;
import net.nostalgica.celeritas.vulkan.gl.GlProgram;

/** Turns the GLSL stages of a GL program (any version, compatibility profile included) into Vulkan GLSL 450. */
public final class GlslTranslator {
    static final String PUSH_CONSTANTS = """
            layout(push_constant) uniform cv_Push { mat4 cv_Mvp; vec4 cv_Color; vec3 cv_Normal; float cv_AlphaRef; vec4 cv_TexCoord0_; vec4 cv_TexCoord1_; };
            """;
    static final String MATRICES = """
            layout(std140, set = 0, binding = 2) uniform cv_Matrices { mat4 cv_ModelViewMatrix; mat4 cv_ProjectionMatrix; mat3 cv_NormalMatrix; };
            """;
    static final String ALPHA_TEST = """
            layout(constant_id = 0) const int cv_AlphaFunc = 0x0207;
            bool cv_alphaFails(float a) {
                if (cv_AlphaFunc == 0x0204) return a <= cv_AlphaRef;
                if (cv_AlphaFunc == 0x0206) return a < cv_AlphaRef;
                if (cv_AlphaFunc == 0x0200) return true;
                if (cv_AlphaFunc == 0x0201) return a >= cv_AlphaRef;
                if (cv_AlphaFunc == 0x0203) return a > cv_AlphaRef;
                if (cv_AlphaFunc == 0x0202) return a != cv_AlphaRef;
                return a == cv_AlphaRef;
            }
            """;
    static final String DEPTH_FIX = "gl_Position.z = (gl_Position.z + gl_Position.w) * 0.5;\n";

    private static final Map<String, String> TEXTURE_FUNCTIONS = new HashMap<>();
    /** Built-in names with a direct replacement; the text may be an expression. */
    private static final Map<String, String> NAMES = new HashMap<>();
    /** Built-in arrays that become helper functions: {@code name[i]} turns into {@code helper(i)}. */
    private static final Map<String, String> INDEXED = new HashMap<>();
    private static final Map<String, String> HELPERS = new LinkedHashMap<>();
    private static final Map<String, Integer> BUILTIN_VARYINGS = Map.of("cv_FrontColor", 4, "cv_FrontSecondaryColor", 4, "cv_FogFragCoord", 1);

    static {
        for (String dimension : new String[]{"1D", "2D", "3D", "Cube", "1DArray", "2DArray", "2DRect"}) {
            boolean rectangle = dimension.equals("2DRect");
            for (String variant : new String[]{"", "Proj", "Lod", "ProjLod", "Grad", "ProjGrad", "Offset", "LodOffset", "ProjOffset"}) {
                for (String suffix : new String[]{"", "ARB", "EXT"}) {
                    TEXTURE_FUNCTIONS.put("texture" + dimension + variant + suffix, rectangle ? "cv_rect" + variant : "texture" + variant);
                }
            }
            TEXTURE_FUNCTIONS.put("texelFetch" + dimension, rectangle ? "cv_rectFetch" : "texelFetch");
            TEXTURE_FUNCTIONS.put("textureSize" + dimension, rectangle ? "cv_rectSize" : "textureSize");
        }
        TEXTURE_FUNCTIONS.put("texelFetchBuffer", "texelFetch");
        TEXTURE_FUNCTIONS.put("textureSizeBuffer", "textureSize");
        TEXTURE_FUNCTIONS.put("textureQueryLOD", "textureQueryLod");
        for (String dimension : new String[]{"1D", "2D"}) {
            for (String variant : new String[]{"", "Proj", "Lod", "ProjLod"}) {
                TEXTURE_FUNCTIONS.put("shadow" + dimension + variant, "cv_shadow" + variant);
                TEXTURE_FUNCTIONS.put("shadow" + dimension + variant + "EXT", "cv_shadow" + variant);
            }
        }
        for (int i = 1; i <= 4; i++) TEXTURE_FUNCTIONS.put("noise" + i, "cv_noise" + i);

        HELPERS.put("cv_shadow", """
                vec4 cv_shadow(sampler1DShadow s, vec3 c) { return vec4(texture(s, c)); }
                vec4 cv_shadow(sampler2DShadow s, vec3 c) { return vec4(texture(s, c)); }
                """);
        HELPERS.put("cv_shadowProj", """
                vec4 cv_shadowProj(sampler1DShadow s, vec4 c) { return vec4(textureProj(s, c)); }
                vec4 cv_shadowProj(sampler2DShadow s, vec4 c) { return vec4(textureProj(s, c)); }
                """);
        HELPERS.put("cv_shadowLod", """
                vec4 cv_shadowLod(sampler1DShadow s, vec3 c, float l) { return vec4(textureLod(s, c, l)); }
                vec4 cv_shadowLod(sampler2DShadow s, vec3 c, float l) { return vec4(textureLod(s, c, l)); }
                """);
        HELPERS.put("cv_shadowProjLod", """
                vec4 cv_shadowProjLod(sampler1DShadow s, vec4 c, float l) { return vec4(textureProjLod(s, c, l)); }
                vec4 cv_shadowProjLod(sampler2DShadow s, vec4 c, float l) { return vec4(textureProjLod(s, c, l)); }
                """);
        HELPERS.put("cv_rect", "vec4 cv_rect(sampler2D s, vec2 c) { return textureLod(s, c / vec2(textureSize(s, 0)), 0.0); }\n");
        HELPERS.put("cv_rectProj", """
                vec4 cv_rectProj(sampler2D s, vec3 c) { return textureLod(s, c.xy / c.z / vec2(textureSize(s, 0)), 0.0); }
                vec4 cv_rectProj(sampler2D s, vec4 c) { return textureLod(s, c.xy / c.w / vec2(textureSize(s, 0)), 0.0); }
                """);
        HELPERS.put("cv_rectFetch", "vec4 cv_rectFetch(sampler2D s, ivec2 c) { return texelFetch(s, c, 0); }\n");
        HELPERS.put("cv_rectSize", "ivec2 cv_rectSize(sampler2D s) { return textureSize(s, 0); }\nivec2 cv_rectSize(sampler2D s, int l) { return textureSize(s, l); }\n");
        String[] results = {"float", "vec2", "vec3", "vec4"};
        for (int i = 1; i <= 4; i++) {
            StringBuilder noise = new StringBuilder();
            for (String argument : results) noise.append(results[i - 1]).append(" cv_noise").append(i).append('(').append(argument).append(" p) { return ").append(results[i - 1]).append("(0.0); }\n");
            HELPERS.put("cv_noise" + i, noise.toString());
        }
        HELPERS.put("cv_sceneColor", """
                struct cv_SceneColor { vec4 sceneColor; };
                cv_SceneColor cv_sceneColor() { return cv_SceneColor(cv_Material.emission + cv_Material.ambient * cv_LightModel.ambient); }
                """);
        HELPERS.put("cv_lightProduct", """
                struct cv_LightProduct { vec4 ambient, diffuse, specular; };
                cv_LightProduct cv_lightProduct(int i) {
                    return cv_LightProduct(cv_LightSource[i].ambient * cv_Material.ambient, cv_LightSource[i].diffuse * cv_Material.diffuse, cv_LightSource[i].specular * cv_Material.specular);
                }
                """);
        HELPERS.put("cv_texInverse", "mat4 cv_texInverse(int i) { return inverse(cv_TextureMatrix[i]); }\n");
        HELPERS.put("cv_texTranspose", "mat4 cv_texTranspose(int i) { return transpose(cv_TextureMatrix[i]); }\n");
        HELPERS.put("cv_texInverseTranspose", "mat4 cv_texInverseTranspose(int i) { return transpose(inverse(cv_TextureMatrix[i])); }\n");
        HELPERS.put("cv_DepthRange", "struct cv_DepthRangeParameters { float near, far, diff; };\nconst cv_DepthRangeParameters cv_DepthRange = cv_DepthRangeParameters(0.0, 1.0, 1.0);\n");
        INDEXED.put("gl_FrontLightProduct", "cv_lightProduct");
        INDEXED.put("gl_BackLightProduct", "cv_lightProduct");
        INDEXED.put("gl_TextureMatrixInverse", "cv_texInverse");
        INDEXED.put("gl_TextureMatrixTranspose", "cv_texTranspose");
        INDEXED.put("gl_TextureMatrixInverseTranspose", "cv_texInverseTranspose");
        for (int i = 0; i < 4; i++) {
            char coordinate = "STRQ".charAt(i);
            HELPERS.put("cv_objectPlane" + coordinate, "vec4 cv_objectPlane" + coordinate + "(int i) { return cv_TexGen[i * 8 + " + i + "]; }\n");
            HELPERS.put("cv_eyePlane" + coordinate, "vec4 cv_eyePlane" + coordinate + "(int i) { return cv_TexGen[i * 8 + " + (i + 4) + "]; }\n");
            INDEXED.put("gl_ObjectPlane" + coordinate, "cv_objectPlane" + coordinate);
            INDEXED.put("gl_EyePlane" + coordinate, "cv_eyePlane" + coordinate);
        }

        NAMES.put("gl_ModelViewProjectionMatrix", "cv_Mvp");
        NAMES.put("gl_ModelViewProjectionMatrixInverse", "inverse(cv_Mvp)");
        NAMES.put("gl_ModelViewProjectionMatrixTranspose", "transpose(cv_Mvp)");
        NAMES.put("gl_ModelViewProjectionMatrixInverseTranspose", "transpose(inverse(cv_Mvp))");
        for (String matrix : new String[]{"ModelViewMatrix", "ProjectionMatrix"}) {
            NAMES.put("gl_" + matrix, "cv_" + matrix);
            NAMES.put("gl_" + matrix + "Inverse", "inverse(cv_" + matrix + ")");
            NAMES.put("gl_" + matrix + "Transpose", "transpose(cv_" + matrix + ")");
            NAMES.put("gl_" + matrix + "InverseTranspose", "transpose(inverse(cv_" + matrix + "))");
        }
        NAMES.put("gl_NormalMatrix", "cv_NormalMatrix");
        NAMES.put("gl_NormalScale", "1.0");
        NAMES.put("gl_TextureMatrix", "cv_TextureMatrix");
        NAMES.put("gl_Fog", "cv_FogState");
        NAMES.put("gl_LightSource", "cv_LightSource");
        NAMES.put("gl_LightModel", "cv_LightModel");
        NAMES.put("gl_FrontMaterial", "cv_Material");
        NAMES.put("gl_BackMaterial", "cv_Material");
        NAMES.put("gl_FrontLightModelProduct", "cv_sceneColor()");
        NAMES.put("gl_BackLightModelProduct", "cv_sceneColor()");
        NAMES.put("gl_TextureEnvColor", "cv_EnvColor");
        NAMES.put("gl_ClipPlane", "cv_ClipPlane");
        NAMES.put("gl_DepthRange", "cv_DepthRange");
        NAMES.put("gl_VertexID", "gl_VertexIndex");
        NAMES.put("gl_InstanceID", "(gl_InstanceIndex - gl_BaseInstanceARB)");
        NAMES.put("gl_BaseInstance", "gl_BaseInstanceARB");
        NAMES.put("gl_BaseVertex", "gl_BaseVertexARB");
        NAMES.put("gl_DrawID", "gl_DrawIDARB");
        NAMES.put("gl_PointCoord", "vec2(gl_PointCoord.x, 1.0 - gl_PointCoord.y)");
        NAMES.put("gl_MaxLights", "8");
        NAMES.put("gl_MaxClipPlanes", "6");
        NAMES.put("gl_MaxTextureUnits", "4");
        NAMES.put("gl_MaxTextureCoords", "8");
        NAMES.put("gl_MaxVaryingFloats", "64");
    }

    private static final class UniformEntry {
        final GlslType type;
        double[] initial;
        int unit;
        final GlslShader.Uniform[] declared = new GlslShader.Uniform[3];
        /** Offset for data, first sampler or texel buffer number otherwise. */
        int index;

        UniformEntry(GlslType type) {
            this.type = type;
        }
    }

    /** One stage while it is being printed. */
    private final class Stage {
        final GlslShader shader;
        final int slot;
        final Set<String> helpers = new LinkedHashSet<>();
        final Set<String> builtins = new HashSet<>();
        /** Fixed-function attributes in use, by {@link Attr} source. */
        final Map<Integer, String> attributes = new LinkedHashMap<>();
        final IdentityHashMap<GlslType.Struct, String> structNames = new IdentityHashMap<>();
        final StringBuilder declarations = new StringBuilder();
        final StringBuilder body = new StringBuilder();
        final Set<Integer> fragmentData = new HashSet<>();
        boolean fragmentColor, drawParameters;

        Stage(GlslShader shader, int slot) {
            this.shader = shader;
            this.slot = slot;
            for (Map.Entry<String, GlslType.Struct> struct : shader.structs.entrySet()) {
                structNames.put(struct.getValue(), struct.getKey());
                printStruct(struct.getValue(), shader.rename(struct.getKey(), false));
            }
        }

        // shortcut: MoltenVK rejects uniform arrays of structs whose last member is an array or a mat2, pad the block copy of the struct when a mod needs one
        void printStruct(GlslType.Struct struct, String name) {
            structNames.put(struct, name);
            StringBuilder out = new StringBuilder("struct ").append(name).append(" {\n");
            for (GlslType.Field field : struct.fields()) out.append(type(field.type())).append(' ').append(field.emitName()).append(field.type().suffix()).append(";\n");
            declarations.append(out).append("};\n");
        }

        /** Declares structs of another stage under names that cannot clash. */
        String type(GlslType type) {
            if (type.struct() == null) return type.emitName();
            if (!structNames.containsKey(type.struct())) {
                for (GlslType.Field field : type.struct().fields()) type(field.type());
                printStruct(type.struct(), "cv_foreign" + structNames.size());
            }
            return structNames.get(type.struct());
        }

        boolean uses(String name) {
            return shader.referenced.contains(name);
        }

        void printBody() throws GlslException {
            int line = -1;
            for (List<Token> part : shader.body) {
                for (Token token : rewrite(part)) {
                    if (token.line() != line) {
                        if (token.line() == line + 1) body.append('\n');
                        else body.append("\n#line ").append(token.line()).append('\n');
                        line = token.line();
                    }
                    body.append(token.text()).append(' ');
                }
            }
            body.append('\n');
        }

        private List<Token> rewrite(List<Token> in) throws GlslException {
            List<Token> out = new ArrayList<>(in.size() + 8);
            for (int i = 0; i < in.size(); i++) {
                Token token = in.get(i);
                if (!token.ident()) {
                    out.add(token);
                    continue;
                }
                String name = token.text();
                boolean call = i + 1 < in.size() && in.get(i + 1).is("(");
                boolean index = i + 1 < in.size() && in.get(i + 1).is("[");
                if (i > 0 && in.get(i - 1).is(".")) {
                    out.add(call ? token : token.with(shader.rename(name, false)));
                    continue;
                }
                if (name.equals("ftransform") && call && !shader.defines(name)) {
                    out.add(token.with("(cv_Mvp * " + attribute(Attr.VERTEX) + ")"));
                    i += 2;
                    continue;
                }
                String function = call && !shader.defines(name) ? TEXTURE_FUNCTIONS.get(name) : null;
                if (call && function == null && (name.startsWith("texture") || name.startsWith("texelFetch")) && !shader.defines(name) && rectangle(in, i + 2)) {
                    function = switch (name) {
                        case "texture" -> "cv_rect";
                        case "textureProj" -> "cv_rectProj";
                        case "texelFetch" -> "cv_rectFetch";
                        case "textureSize" -> "cv_rectSize";
                        default -> null;
                    };
                }
                if (call && (function != null || name.startsWith("texture") || name.startsWith("texelFetch")) && !shader.defines(name)) {
                    List<Token> selected = samplerArrayCall(in, i, function == null ? name : function);
                    if (function != null && HELPERS.containsKey(function)) helpers.add(function);
                    if (selected != null) {
                        out.addAll(rewrite(selected));
                        i = GlslShader.close(in, i + 1);
                        continue;
                    }
                    out.add(token.with(function == null ? name : function));
                    continue;
                }
                if (name.startsWith("gl_")) {
                    i = builtin(in, i, index, out);
                    continue;
                }
                if (name.startsWith("cv_")) markFixed(name);
                GlslShader.Uniform uniform = shader.uniforms.get(name);
                if (index && uniform != null && uniform.type().sampler() != null && uniform.type().array()) {
                    int end = GlslShader.close(in, i + 1);
                    double[] element = new ConstantExpression(in.subList(i + 2, end), ignored -> null).evaluate();
                    if (element != null) {
                        out.add(token.with(uniform.emitName() + "_pd" + (int) element[0]));
                        i = end;
                        continue;
                    }
                }
                String scalar = GlslShader.scalar(name);
                if (!scalar.equals(name)) out.add(token.with(scalar));
                else if (name.contains("sampler2DRect") && GlslType.SAMPLERS.containsKey(name)) out.add(token.with(name.replace("2DRect", "2D")));
                else out.add(token.with(shader.rename(name, call)));
            }
            return out;
        }

        private boolean rectangle(List<Token> in, int argument) {
            GlslShader.Uniform uniform = argument < in.size() ? shader.uniforms.get(in.get(argument).text()) : null;
            return uniform != null && uniform.type().name().contains("2DRect");
        }

        /**
         * {@code texture(maps[i], uv)} with a variable index becomes a chain of conditionals, because every sampler has a
         * binding of its own.
         */
        private List<Token> samplerArrayCall(List<Token> in, int at, String function) throws GlslException {
            GlslShader.Uniform uniform = at + 3 < in.size() ? shader.uniforms.get(in.get(at + 2).text()) : null;
            if (uniform == null || uniform.type().sampler() == null || !uniform.type().array() || !in.get(at + 3).is("[")) return null;
            int close = GlslShader.close(in, at + 3);
            List<Token> index = in.subList(at + 4, close);
            if (new ConstantExpression(index, ignored -> null).evaluate() != null) return null;
            int end = GlslShader.close(in, at + 1);
            Token origin = in.get(at);
            List<Token> out = new ArrayList<>();
            out.add(punctuation("(", origin));
            int count = uniform.type().dimensions()[0];
            for (int k = 0; k < count; k++) {
                if (k < count - 1) {
                    out.add(punctuation("(", origin));
                    out.addAll(index);
                    out.add(punctuation(") == " + k + " ? ", origin));
                }
                out.add(punctuation(function + "(" + uniform.emitName() + "_pd" + k, origin));
                out.addAll(in.subList(close + 1, end + 1));
                if (k < count - 1) out.add(punctuation(" : ", origin));
            }
            out.add(punctuation(")", origin));
            return out;
        }

        private static Token punctuation(String text, Token origin) {
            return new Token(text, origin.line(), Token.Kind.PUNCT);
        }

        private void markFixed(String text) {
            if (text.contains("cv_ModelViewMatrix") || text.contains("cv_ProjectionMatrix") || text.contains("cv_NormalMatrix")) result.usesMatrices = true;
            for (String member : FixedBlock.MEMBERS) if (text.contains(member)) result.usesFixed = true;
        }

        private String attribute(int source) {
            return attributes.computeIfAbsent(source, key -> "cv_attribute" + key);
        }

        /** Rewrites the built-in at {@code i} and returns the index of the last token consumed. */
        private int builtin(List<Token> in, int i, boolean index, List<Token> out) throws GlslException {
            Token token = in.get(i);
            String name = token.text();
            if (index && (name.equals("gl_TexCoord") || name.equals("gl_FragData"))) {
                int end = GlslShader.close(in, i + 1);
                double[] element = new ConstantExpression(in.subList(i + 2, end), ignored -> null).evaluate();
                if (name.equals("gl_FragData")) {
                    if (element == null) throw new GlslException("ERROR: 0:" + token.line() + ": gl_FragData needs a constant index\n");
                    fragmentData.add((int) element[0]);
                    out.add(token.with("cv_FragData" + (int) element[0]));
                    return end;
                }
                if (!dynamicTexCoords) {
                    builtins.add("cv_TexCoord" + (int) element[0]);
                    out.add(token.with("cv_TexCoord" + (int) element[0]));
                    return end;
                }
            }
            if (name.equals("gl_TexCoord")) {
                builtins.add("cv_TexCoord");
                out.add(token.with("cv_TexCoord"));
                return i;
            }
            String helper = index ? INDEXED.get(name) : null;
            if (helper != null) {
                int end = GlslShader.close(in, i + 1);
                helpers.add(helper);
                result.usesFixed = true;
                out.add(token.with(helper + "("));
                out.addAll(rewrite(in.subList(i + 2, end)));
                out.add(punctuation(")", token));
                return end;
            }
            if (shader.stage == GlslShader.VERTEX) {
                int source = switch (name) {
                    case "gl_Vertex" -> Attr.VERTEX;
                    case "gl_Normal" -> Attr.NORMAL;
                    case "gl_Color" -> Attr.COLOR;
                    case "gl_SecondaryColor" -> Attr.SECONDARY_COLOR;
                    case "gl_FogCoord" -> Attr.FOG_COORD;
                    default -> name.matches("gl_MultiTexCoord[0-7]") ? Attr.TEXCOORD0 + name.charAt(name.length() - 1) - '0' : -1;
                };
                if (source >= 0) {
                    out.add(token.with(attribute(source)));
                    return i;
                }
            }
            String varying = switch (name) {
                case "gl_FrontColor" -> "cv_FrontColor";
                case "gl_Color" -> shader.stage == GlslShader.FRAGMENT ? "cv_FrontColor" : null;
                case "gl_FrontSecondaryColor" -> "cv_FrontSecondaryColor";
                case "gl_SecondaryColor" -> shader.stage == GlslShader.FRAGMENT ? "cv_FrontSecondaryColor" : null;
                case "gl_FogFragCoord" -> "cv_FogFragCoord";
                case "gl_BackColor", "gl_BackSecondaryColor", "gl_ClipVertex" -> "cv_" + name.substring(3);
                default -> null;
            };
            if (varying != null) {
                builtins.add(varying);
                out.add(token.with(varying));
                return i;
            }
            if (name.equals("gl_FragColor")) {
                fragmentColor = true;
                out.add(token.with("cv_FragColor"));
                return i;
            }
            String replacement = NAMES.get(name);
            if (replacement == null) {
                if (name.equals("gl_PointSize")) builtins.add(name);
                out.add(token);
                return i;
            }
            markFixed(replacement);
            if (replacement.contains("ARB")) drawParameters = true;
            if (replacement.equals("cv_sceneColor()")) {
                helpers.add("cv_sceneColor");
                result.usesFixed = true;
            }
            if (replacement.equals("cv_DepthRange")) helpers.add("cv_DepthRange");
            out.add(token.with(replacement));
            return i;
        }
    }

    private final LinkedShaders result = new LinkedShaders();
    private final Map<String, UniformEntry> uniforms = new LinkedHashMap<>();
    private final Map<String, Integer> attributeBindings, outputBindings, outputIndices;
    private boolean dynamicTexCoords;

    private GlslTranslator(Map<String, Integer> attributeBindings, Map<String, Integer> outputBindings, Map<String, Integer> outputIndices) {
        this.attributeBindings = attributeBindings;
        this.outputBindings = outputBindings;
        this.outputIndices = outputIndices;
    }

    /** Checks one stage on its own, for glCompileShader: other stages are replaced by nothing. */
    public static String standalone(GlslShader shader) throws GlslException {
        GlslTranslator translator = new GlslTranslator(Map.of(), Map.of(), Map.of());
        translator.link(shader.stage == GlslShader.VERTEX ? shader : null, shader.stage == GlslShader.GEOMETRY ? shader : null,
                shader.stage == GlslShader.FRAGMENT ? shader : null, true);
        return switch (shader.stage) {
            case GlslShader.VERTEX -> translator.result.vertex;
            case GlslShader.GEOMETRY -> translator.result.geometry;
            default -> translator.result.fragment;
        };
    }

    /**
     * Links the given shaders (several per stage are allowed). A missing vertex or fragment stage is replaced by the
     * fixed-function equivalent, as in compatibility GL.
     */
    public static LinkedShaders link(List<GlslShader> shaders, Map<String, Integer> attributeBindings, Map<String, Integer> outputBindings,
            Map<String, Integer> outputIndices) throws GlslException {
        GlslShader[] stages = new GlslShader[3];
        int[] types = {GlslShader.VERTEX, GlslShader.GEOMETRY, GlslShader.FRAGMENT};
        for (int i = 0; i < 3; i++) {
            int type = types[i];
            List<GlslShader> parts = shaders.stream().filter(shader -> shader.stage == type).toList();
            if (parts.isEmpty()) continue;
            stages[i] = GlslShader.merge(parts);
            if (!stages[i].defines("main")) throw new GlslException("ERROR: missing main() in a " + (i == 0 ? "vertex" : i == 1 ? "geometry" : "fragment") + " shader\n");
        }
        if (stages[0] == null && stages[2] == null) throw new GlslException("ERROR: no shaders attached\n");
        if (stages[0] == null) stages[0] = new GlslShader(GlslShader.VERTEX, FixedFunction.fallbackVertex(stages[2]));
        if (stages[2] == null) {
            stages[2] = new GlslShader(GlslShader.FRAGMENT, stages[0].referenced.contains("gl_TexCoord")
                    ? "uniform sampler2D cv_texture0;void main(){gl_FragColor=gl_Color*texture2D(cv_texture0,gl_TexCoord[0].st);}"
                    : "void main(){gl_FragColor=gl_Color;}");
        }
        GlslTranslator translator = new GlslTranslator(attributeBindings, outputBindings, outputIndices);
        translator.link(stages[0], stages[1], stages[2], false);
        return translator.result;
    }

    private void link(GlslShader vertex, GlslShader geometry, GlslShader fragment, boolean standalone) throws GlslException {
        GlslShader[] shaders = {vertex, geometry, fragment};
        for (GlslShader shader : shaders) if (shader != null) dynamicTexCoords |= dynamicTexCoords(shader);
        Stage[] stages = new Stage[3];
        for (int i = 0; i < 3; i++) if (shaders[i] != null) stages[i] = new Stage(shaders[i], i);
        for (Stage stage : stages) if (stage != null) collectUniforms(stage);
        layoutUniforms();
        for (Stage stage : stages) if (stage != null) stage.printBody();
        blocks(stages);
        for (Stage stage : stages) if (stage != null) printUniforms(stage);
        if (stages[0] != null) attributes(stages[0]);
        if (stages[0] != null) varyings(stages[0], stages[1] != null ? stages[1] : stages[2], standalone);
        else if (standalone && stages[2] != null) varyings(null, stages[2], true);
        else if (standalone && stages[1] != null) varyings(null, stages[1], true);
        if (stages[1] != null) varyings(stages[1], stages[2], standalone);
        if (stages[0] != null) result.vertex = finishVertex(stages[0], geometry == null);
        if (stages[1] != null) result.geometry = finishGeometry(stages[1]);
        if (stages[2] != null) result.fragment = finishFragment(stages[2]);
    }

    private static boolean dynamicTexCoords(GlslShader shader) throws GlslException {
        for (List<Token> part : shader.body) {
            for (int i = 0; i < part.size(); i++) {
                if (!part.get(i).is("gl_TexCoord")) continue;
                if (i + 1 >= part.size() || !part.get(i + 1).is("[")) return true;
                if (new ConstantExpression(part.subList(i + 2, GlslShader.close(part, i + 1)), ignored -> null).evaluate() == null) return true;
            }
        }
        return false;
    }

    private void collectUniforms(Stage stage) throws GlslException {
        for (GlslShader.Uniform uniform : stage.shader.uniforms.values()) {
            if (!stage.uses(uniform.name())) continue;
            GlslType type = uniform.type();
            UniformEntry entry = uniforms.computeIfAbsent(uniform.name(), key -> new UniformEntry(type));
            if (!entry.type.sameAs(type)) throw new GlslException("ERROR: uniform '" + uniform.name() + "' has different types in the vertex and fragment shader\n");
            entry.declared[stage.slot] = uniform;
            if (entry.initial == null) entry.initial = uniform.initial();
            if (uniform.layout().containsKey("binding")) entry.unit = uniform.layout().get("binding");
            if (type.struct() == null && type.basic() == null && type.sampler() == null) {
                throw new GlslException("ERROR: uniform '" + uniform.name() + "' has the unsupported type " + type.name() + "\n");
            }
        }
    }

    private void layoutUniforms() throws GlslException {
        int offset = 0;
        BitSet locations = new BitSet();
        List<Map.Entry<String, UniformEntry>> ordered = new ArrayList<>(uniforms.entrySet());
        ordered.sort((a, b) -> Boolean.compare(explicit(b.getValue()) >= 0, explicit(a.getValue()) >= 0));
        for (Map.Entry<String, UniformEntry> named : ordered) {
            UniformEntry entry = named.getValue();
            GlslType type = entry.type;
            if (type.sampler() != null) {
                boolean texel = type.sampler().target() == GlslType.TEXTURE_BUFFER;
                List<LinkedShaders.Resource> list = texel ? result.texelBuffers : result.samplers;
                entry.index = list.size();
                int count = type.array() ? type.dimensions()[0] : 1;
                for (int i = 0; i < count; i++) list.add(new LinkedShaders.Resource(named.getKey(), type.sampler().target(), entry.unit + i));
                int location = locate(locations, explicit(entry), count);
                result.uniforms.add(new LinkedShaders.Uniform(type.array() ? named.getKey() + "[0]" : named.getKey(), type.sampler().glType(), count,
                        texel ? LinkedShaders.TEXEL_BUFFER : LinkedShaders.SAMPLER, entry.index, 0, 0, location, -1));
                continue;
            }
            entry.index = GlslType.align(offset, type.alignment());
            offset = entry.index + type.size();
            if (entry.initial != null) result.initialValues.add(new LinkedShaders.InitialValue(entry.index, type, entry.initial));
            leaves(named.getKey(), type, entry.index, locations, explicit(entry), -1);
        }
        result.uniformLocations = locations.length();
        result.uniformsSize = GlslType.align(offset, 16);
    }

    private static int explicit(UniformEntry entry) {
        for (GlslShader.Uniform uniform : entry.declared) if (uniform != null && uniform.layout().containsKey("location")) return uniform.layout().get("location");
        return -1;
    }

    private static int locate(BitSet used, int wanted, int count) {
        int location = Math.max(wanted, 0);
        if (wanted < 0) {
            while (used.get(location, location + count).cardinality() != 0) location++;
        }
        used.set(location, location + count);
        return location;
    }

    /** Adds the active uniforms of a variable: one per basic member, arrays of basic types as one entry. */
    private int leaves(String name, GlslType type, int offset, BitSet locations, int explicit, int block) throws GlslException {
        if (type.struct() != null || type.dimensions().length > 1) {
            int next = explicit;
            if (type.array()) {
                for (int i = 0; i < type.dimensions()[0]; i++) next = leaves(name + "[" + i + "]", type.element(), offset + i * type.stride(), locations, next, block);
                return next;
            }
            int at = 0;
            for (GlslType.Field field : type.struct().fields()) {
                if (field.type().struct() == null && field.type().basic() == null) throw new GlslException("ERROR: struct member '" + name + "." + field.name() + "' has the unsupported type " + field.type().name() + "\n");
                at = GlslType.align(at, field.type().alignment());
                next = leaves(name + "." + field.name(), field.type(), offset + at, locations, next, block);
                at += field.type().size();
            }
            return next;
        }
        int count = type.array() ? type.dimensions()[0] : 1;
        int location = locations == null ? -1 : locate(locations, explicit, Math.max(count, 1));
        result.uniforms.add(new LinkedShaders.Uniform(type.array() ? name + "[0]" : name, type.basic().glType(), count, LinkedShaders.DATA, offset,
                type.array() ? type.stride() : 0, type.basic().columns() > 1 ? 16 : 0, location, block));
        return explicit < 0 ? -1 : explicit + count;
    }

    private void printUniforms(Stage stage) {
        StringBuilder out = new StringBuilder();
        int foreign = 0;
        for (UniformEntry entry : uniforms.values()) {
            GlslShader.Uniform declared = entry.declared[stage.slot];
            GlslType type = declared != null ? declared.type() : entry.type;
            if (type.sampler() != null) {
                if (declared == null) continue;
                boolean texel = type.sampler().target() == GlslType.TEXTURE_BUFFER;
                int binding = GlProgram.BINDING_RESOURCES + entry.index + (texel ? result.samplers.size() : 0);
                int count = type.array() ? type.dimensions()[0] : 1;
                for (int i = 0; i < count; i++) {
                    stage.declarations.append("layout(set = 0, binding = ").append(binding + i).append(") uniform ").append(type.emitName()).append(' ')
                            .append(declared.emitName()).append(type.array() ? "_pd" + i : "").append(";\n");
                }
            } else {
                out.append("layout(offset = ").append(entry.index).append(") ").append(stage.type(type)).append(' ')
                        .append(declared != null ? declared.emitName() : "cv_unused" + foreign++).append(type.suffix()).append(";\n");
            }
        }
        if (stage.shader.uniforms.keySet().stream().noneMatch(name -> uniforms.containsKey(name) && uniforms.get(name).type.sampler() == null
                && uniforms.get(name).declared[stage.slot] != null))
            return;
        stage.declarations.append("layout(std140, set = 0, binding = 1) uniform cv_Uniforms {\n").append(out).append("};\n");
    }

    private void blocks(Stage[] stages) throws GlslException {
        for (boolean storage : new boolean[]{false, true}) {
            Map<String, Integer> bindings = new LinkedHashMap<>();
            List<LinkedShaders.Block> list = storage ? result.storageBlocks : result.uniformBlocks;
            int first = GlProgram.BINDING_RESOURCES + result.samplers.size() + result.texelBuffers.size() + (storage ? result.uniformBlocks.size() : 0);
            for (Stage stage : stages) {
                if (stage == null) continue;
                for (GlslShader.Block block : stage.shader.blocks) {
                    if (!block.storage().equals(storage ? "buffer" : "uniform")) continue;
                    if (block.instanceDimensions().length > 0) throw new GlslException("ERROR: arrays of the block '" + block.name() + "' are not supported\n");
                    Integer index = bindings.get(block.name());
                    if (index == null) {
                        index = list.size();
                        bindings.put(block.name(), index);
                        int size = 0;
                        for (GlslShader.BlockField field : block.fields()) {
                            if (field.type().struct() == null && field.type().basic() == null) throw new GlslException("ERROR: block member '" + field.name() + "' has the unsupported type " + field.type().name() + "\n");
                            size = GlslType.align(size, field.type().alignment());
                            // GL reports members of blocks with an instance name as Block.member.
                            if (!storage) leaves(block.instance() == null ? field.name() : block.name() + "." + field.name(), field.type(), size, null, -1, index);
                            size += field.type().size();
                        }
                        list.add(new LinkedShaders.Block(block.name(), GlslType.align(size, 16), block.layout().getOrDefault("binding", 0)));
                    }
                    StringBuilder out = new StringBuilder("layout(").append(storage && !block.layout().containsKey("std140") ? "std430" : "std140");
                    if (block.layout().containsKey("row_major")) out.append(", row_major");
                    out.append(", set = 0, binding = ").append(first + index).append(") ").append(block.qualifiers()).append(block.storage()).append(' ').append(block.name()).append(" {\n");
                    printFields(stage, block, out);
                    out.append('}');
                    if (block.instance() != null) out.append(' ').append(stage.shader.rename(block.instance(), false));
                    stage.declarations.append(out).append(";\n");
                }
            }
        }
    }

    private static void printFields(Stage stage, GlslShader.Block block, StringBuilder out) {
        for (GlslShader.BlockField field : block.fields()) {
            out.append(field.qualifiers()).append(stage.type(field.type())).append(' ').append(field.emitName())
                    .append(field.unsized() ? "[]" : field.type().suffix()).append(";\n");
        }
    }

    private void attributes(Stage stage) throws GlslException {
        int next = 0;
        for (Map.Entry<Integer, String> attribute : stage.attributes.entrySet()) {
            int source = attribute.getKey();
            String type = source == Attr.NORMAL || source == Attr.SECONDARY_COLOR ? "vec3" : source == Attr.FOG_COORD ? "float" : "vec4";
            // gl_SecondaryColor is a vec4 in GLSL but its array has three components.
            stage.declarations.append("layout(location = ").append(next++).append(") in ").append(source == Attr.SECONDARY_COLOR ? "vec4" : type).append(' ').append(attribute.getValue()).append(";\n");
            result.attributeSources.add(source);
            result.attributeTypes.add(0);
        }
        List<GlslShader.Variable> pending = new ArrayList<>();
        BitSet used = new BitSet();
        // Generic attribute 0 is the vertex position in compatibility GL.
        if (stage.attributes.containsKey(Attr.VERTEX)) used.set(0);
        Map<GlslShader.Variable, Integer> located = new LinkedHashMap<>();
        for (GlslShader.Variable input : stage.shader.inputs.values()) {
            if (!stage.uses(input.name())) continue;
            if (input.type().basic() == null || input.type().struct() != null) throw new GlslException("ERROR: vertex input '" + input.name() + "' has the unsupported type " + input.type().name() + "\n");
            Integer wanted = input.layout().get("location");
            if (wanted == null) wanted = attributeBindings.get(input.name());
            if (wanted == null) {
                pending.add(input);
                continue;
            }
            used.set(wanted, wanted + input.type().locations());
            located.put(input, wanted);
        }
        for (GlslShader.Variable input : pending) located.put(input, locate(used, -1, input.type().locations()));
        if (used.length() > Attr.VERTEX) throw new GlslException("ERROR: too many vertex attributes\n");
        for (Map.Entry<GlslShader.Variable, Integer> entry : located.entrySet()) {
            GlslShader.Variable input = entry.getKey();
            GlslType type = input.type();
            stage.declarations.append("layout(location = ").append(next).append(") in ").append(type.name()).append(' ').append(input.emitName()).append(type.suffix()).append(";\n");
            for (int i = 0; i < type.locations(); i++) {
                result.attributeSources.add(entry.getValue() + i);
                result.attributeTypes.add(type.basic().kind());
            }
            next += type.locations();
            result.attributes.add(new LinkedShaders.Attribute(input.name(), type.basic().glType(), type.array() ? type.dimensions()[0] : 1, entry.getValue()));
        }
    }

    /** Pairs the outputs of {@code producer} with the inputs of {@code consumer} by name. */
    private void varyings(Stage producer, Stage consumer, boolean standalone) throws GlslException {
        int location = 0;
        boolean arrays = consumer != null && consumer.shader.stage == GlslShader.GEOMETRY;
        Set<String> matched = new HashSet<>();
        if (consumer != null) {
            for (String name : consumer.builtins) {
                String type = builtinType(name);
                if (type == null) continue;
                boolean written = standalone || producer != null && producer.builtins.contains(name);
                int size = name.equals("cv_TexCoord") ? 8 : 1;
                String suffix = size == 8 ? "[8]" : "";
                if (written) {
                    consumer.declarations.append("layout(location = ").append(location).append(") in ").append(type).append(' ').append(name).append(suffix).append(";\n");
                    if (producer != null) producer.declarations.append("layout(location = ").append(location).append(") out ").append(type).append(' ').append(name).append(suffix).append(";\n");
                    matched.add(name);
                    location += size;
                } else {
                    String value = name.startsWith("cv_Front") ? "(1.0)" : "(0.0)";
                    consumer.declarations.append(type).append(' ').append(name).append(suffix);
                    if (size == 1) consumer.declarations.append(" = ").append(type).append(value);
                    consumer.declarations.append(";\n");
                }
            }
            for (GlslShader.Variable input : consumer.shader.inputs.values()) {
                if (!consumer.uses(input.name())) continue;
                GlslShader.Variable output = producer == null ? null : producer.shader.outputs.get(input.name());
                GlslType type = arrays && input.type().array() ? input.type().element() : input.type();
                String name = consumer.type(type) + " " + input.emitName();
                if (output == null && !standalone) {
                    result.log.append("WARNING: varying '").append(input.name()).append("' is not written by the previous stage\n");
                    consumer.declarations.append(name).append(input.type().suffix());
                    if (!input.type().array() && input.type().basic() != null) consumer.declarations.append(" = ").append(type.name()).append("(0)");
                    consumer.declarations.append(";\n");
                    continue;
                }
                boolean flat = type.struct() == null && type.basic() != null && type.basic().kind() != GlslType.FLOAT && !arrays && !input.interpolation().contains("flat");
                consumer.declarations.append("layout(location = ").append(location).append(") ").append(input.interpolation()).append(flat ? "flat " : "").append("in ")
                        .append(name).append(arrays && input.type().dimensions().length > 0 ? "[]" + type.suffix() : type.suffix()).append(";\n");
                if (output != null) {
                    if (!compatible(output.type(), type)) throw new GlslException("ERROR: varying '" + input.name() + "' has different types in the two stages\n");
                    print(producer, output, location);
                    matched.add(output.name());
                }
                location += type.locations();
            }
            for (GlslShader.Block block : consumer.shader.blocks) {
                if (!block.storage().equals("in")) continue;
                GlslShader.Block output = null;
                if (producer != null) for (GlslShader.Block candidate : producer.shader.blocks) if (candidate.storage().equals("out") && candidate.name().equals(block.name())) output = candidate;
                if (output == null && !standalone) throw new GlslException("ERROR: input block '" + block.name() + "' is not written by the previous stage\n");
                print(consumer, block, location, arrays ? "[]" : "");
                if (output != null) print(producer, output, location, "");
                matched.add("block " + block.name());
                for (GlslShader.BlockField field : block.fields()) location += field.type().locations();
            }
        }
        if (producer == null) return;
        for (String name : producer.builtins) {
            String type = builtinType(name);
            if (type != null && !matched.contains(name)) producer.declarations.append(type).append(' ').append(name).append(name.equals("cv_TexCoord") ? "[8]" : "").append(";\n");
        }
        for (GlslShader.Variable output : producer.shader.outputs.values()) {
            if (!matched.contains(output.name())) producer.declarations.append(producer.type(output.type())).append(' ').append(output.emitName()).append(output.type().suffix()).append(";\n");
        }
        for (GlslShader.Block block : producer.shader.blocks) {
            if (!block.storage().equals("out") || matched.contains("block " + block.name())) continue;
            // Nobody reads it: it still needs a valid interface, after all the used locations.
            print(producer, block, location, "");
            for (GlslShader.BlockField field : block.fields()) location += field.type().locations();
        }
    }

    private static String builtinType(String name) {
        if (name.startsWith("cv_TexCoord")) return "vec4";
        Integer size = BUILTIN_VARYINGS.get(name);
        return size == null ? null : size == 4 ? "vec4" : "float";
    }

    /** An input may use fewer vector components than the output provides. */
    private static boolean compatible(GlslType output, GlslType input) {
        if (output.sameAs(input)) return true;
        GlslType.Basic a = output.basic(), b = input.basic();
        return !output.array() && !input.array() && a != null && b != null && a.kind() == b.kind() && a.columns() == 1 && b.columns() == 1 && a.rows() >= b.rows();
    }

    private static void print(Stage stage, GlslShader.Variable output, int location) {
        GlslType type = output.type();
        stage.declarations.append("layout(location = ").append(location).append(") ").append(output.interpolation()).append("out ")
                .append(stage.type(type)).append(' ').append(output.emitName()).append(type.suffix()).append(";\n");
    }

    private static void print(Stage stage, GlslShader.Block block, int location, String array) {
        StringBuilder out = new StringBuilder("layout(location = ").append(location).append(") ").append(block.qualifiers()).append(block.storage()).append(' ').append(block.name()).append(" {\n");
        printFields(stage, block, out);
        out.append('}');
        if (block.instance() != null) out.append(' ').append(stage.shader.rename(block.instance(), false)).append(array);
        stage.declarations.append(out).append(";\n");
    }

    private StringBuilder header(Stage stage) {
        StringBuilder out = new StringBuilder("#version 450\n");
        if (stage.drawParameters) out.append("#extension GL_ARB_shader_draw_parameters : require\n");
        out.append(PUSH_CONSTANTS);
        String text = stage.body.toString();
        boolean fixed = !stage.helpers.isEmpty() || stage.builtins.contains("cv_ClipVertex");
        for (String member : FixedBlock.MEMBERS) fixed |= text.contains(member);
        if (fixed && result.usesFixed) out.append(FixedBlock.DECLARATION);
        if (text.contains("cv_ModelViewMatrix") || text.contains("cv_ProjectionMatrix") || text.contains("cv_NormalMatrix")) out.append(MATRICES);
        for (List<Token> layout : stage.shader.stageLayouts) {
            if (stage.shader.stage == GlslShader.VERTEX) continue;
            for (Token token : layout) out.append(token.text()).append(' ');
            out.append('\n');
        }
        out.append(stage.declarations);
        for (String helper : stage.helpers) out.append(HELPERS.get(helper));
        return out;
    }

    private String finishVertex(Stage stage, boolean last) {
        boolean clip = stage.builtins.contains("cv_ClipVertex");
        if (clip) result.usesFixed = true;
        StringBuilder out = header(stage);
        for (String name : new String[]{"cv_BackColor", "cv_BackSecondaryColor", "cv_ClipVertex"}) if (stage.builtins.contains(name)) out.append("vec4 ").append(name).append(";\n");
        boolean pointSize = !stage.builtins.contains("gl_PointSize") && last;
        if (pointSize) out.append("layout(constant_id = 2) const float cv_PointSize = 1.0;\n");
        if (clip) out.append("out float gl_ClipDistance[6];\n");
        out.append("invariant gl_Position;\n").append(stage.body).append("void main() {\ncv_main();\n");
        for (String name : new String[]{"cv_FrontColor", "cv_FrontSecondaryColor"}) {
            if (stage.builtins.contains(name)) out.append(name).append(" = clamp(").append(name).append(", 0.0, 1.0);\n");
        }
        if (clip) out.append("for (int i = 0; i < 6; i++) gl_ClipDistance[i] = dot(cv_ClipVertex, cv_ClipPlane[i]);\n");
        if (pointSize) out.append("gl_PointSize = cv_PointSize;\n");
        if (last) out.append(DEPTH_FIX);
        return out.append("}\n").toString();
    }

    private String finishGeometry(Stage stage) {
        StringBuilder out = header(stage);
        out.append("void cv_emitVertex() {\n").append(DEPTH_FIX).append("EmitVertex();\n}\n");
        return out.append(stage.body.toString().replace("EmitVertex (", "cv_emitVertex (")).append("void main() { cv_main(); }\n").toString();
    }

    private String finishFragment(Stage stage) throws GlslException {
        String alpha = null;
        // shortcut: gl_FragColor reaches draw buffer 0 only, broadcast it when a mod draws to several attachments with it.
        if (stage.fragmentColor) {
            stage.declarations.append("layout(location = 0) out vec4 cv_FragColor;\n");
            alpha = "cv_FragColor.a";
        }
        for (int index : stage.fragmentData) {
            stage.declarations.append("layout(location = ").append(index).append(") out vec4 cv_FragData").append(index).append(";\n");
            if (index == 0) alpha = "cv_FragData0.a";
        }
        BitSet used = new BitSet();
        Map<GlslShader.Variable, Integer> located = new LinkedHashMap<>();
        for (GlslShader.Variable output : stage.shader.outputs.values()) {
            Integer wanted = output.layout().get("location");
            if (wanted == null) wanted = outputBindings.get(output.name());
            located.put(output, wanted == null ? -1 : wanted);
            if (wanted != null) used.set(wanted, wanted + output.type().locations());
        }
        for (Map.Entry<GlslShader.Variable, Integer> entry : located.entrySet()) {
            GlslShader.Variable output = entry.getKey();
            GlslType type = output.type();
            int location = entry.getValue();
            if (!stage.uses(output.name())) continue;
            if (location < 0) location = locate(used, -1, type.locations());
            int index = output.layout().getOrDefault("index", outputIndices.getOrDefault(output.name(), 0));
            stage.declarations.append("layout(location = ").append(location).append(index != 0 ? ", index = " + index : "").append(") out ")
                    .append(type.name()).append(' ').append(output.emitName()).append(type.suffix()).append(";\n");
            result.fragmentOutputs.put(output.name(), location);
            result.fragmentIndices.put(output.name(), index);
            if (location == 0 && index == 0 && type.name().equals("vec4")) alpha = output.emitName() + (type.array() ? "[0]" : "") + ".a";
        }
        StringBuilder out = header(stage);
        if (alpha != null) out.append(ALPHA_TEST);
        out.append(stage.body).append("void main() {\ncv_main();\n");
        if (alpha != null) out.append("if (cv_AlphaFunc != 0x0207 && cv_alphaFails(").append(alpha).append(")) discard;\n");
        return out.append("}\n").toString();
    }
}
