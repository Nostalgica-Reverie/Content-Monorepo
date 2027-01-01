package net.nostalgica.reveritas.vulkan.shader;

import java.util.ArrayList;
import java.util.List;
import net.nostalgica.reveritas.vulkan.gl.Attr;
import net.nostalgica.reveritas.vulkan.gl.GlProgram;
import net.nostalgica.reveritas.vulkan.gl.GlState;
import net.nostalgica.reveritas.vulkan.gl.Matrices;
import net.nostalgica.reveritas.vulkan.gl.ModelParts;

final class FixedShaders {
    private static final int FOG_LINEAR = 1, FOG_EXP = 2;
    private static final int RADIAL = 1, PLANE_SIGNED = 2;

    private final class Unit {
        final int index, slot, mode, format, matrix;
        final boolean array;
        final int[] generated = new int[4];
        int combineRgb, combineAlpha, scaleRgb, scaleAlpha;
        final int[] sources = new int[6], operands = new int[6];

        Unit(int index, long key) {
            this.index = index;
            start(key);
            slot = read(3) - 1;
            mode = read(3);
            format = read(2);
            array = read(1) != 0;
            matrix = read(2);
            for (int i = 0; i < 4; i++) generated[i] = read(3);
            if (mode != FixedKey.COMBINE) return;
            combineRgb = read(3);
            combineAlpha = read(3);
            for (int i = 0; i < 6; i++) {
                sources[i] = read(3);
                operands[i] = read(2);
            }
            scaleRgb = 1 << read(2);
            scaleAlpha = 1 << read(2);
        }

        boolean generates() {
            return generated[0] + generated[1] + generated[2] + generated[3] != 0;
        }

        boolean generates(int from, int to) {
            for (int mode : generated) if (mode >= from && mode <= to) return true;
            return false;
        }

        boolean varying() {
            return array || generates();
        }

        int components() {
            return slot == GlState.T_CUBE || slot == GlState.T_3D && matrix != FixedFunction.PROJECTIVE ? 3 : matrix == FixedFunction.PROJECTIVE ? 4 : 2;
        }

        String constant() {
            return index < 2 ? "cv_TexCoord" + index + "_" : "cv_CurrentTexCoord[" + (index - 2) + "]";
        }

        String transformed(String coordinates) {
            String swizzle = switch (components()) {
                case 2 -> ".xy";
                case 3 -> ".xyz";
                default -> "";
            };
            return switch (matrix) {
                case FixedFunction.IDENTITY -> coordinates + swizzle;
                case FixedFunction.LIGHTMAP -> components() == 2 ? coordinates + ".xy * 0.00390625 + 0.03125" : "(cv_TextureMatrix[" + index + "] * " + coordinates + ")" + swizzle;
                default -> "(cv_TextureMatrix[" + index + "] * " + coordinates + ")" + swizzle;
            };
        }

        String sample(String coordinates) {
            String sampler = "cv_texture" + index;
            boolean projective = components() == 4;
            return switch (slot) {
                case GlState.T_1D -> projective ? "textureProj(" + sampler + ", " + coordinates + ")" : "texture(" + sampler + ", " + coordinates + ".x)";
                case GlState.T_RECT -> "texture(" + sampler + ", " + coordinates + ".xy" + (projective ? " / " + coordinates + ".w" : "") + " / vec2(textureSize(" + sampler + ", 0)))";
                case GlState.T_3D -> projective ? "texture(" + sampler + ", " + coordinates + ".xyz / " + coordinates + ".w)" : "texture(" + sampler + ", " + coordinates + ")";
                default -> projective ? "textureProj(" + sampler + ", " + coordinates + ")" : "texture(" + sampler + ", " + coordinates + ")";
            };
        }
    }

    private long bits;

    private final boolean colorArray, normalArray, lighting, specular, normalize, flat, twoSide, localViewer, points, pointSmooth, letters, poses, rescale;
    private final int lights, positional, spot, colorMaterial, fog, fogDistance, clipPlanes;
    final boolean wideLines;
    private final String matrices;
    private static final String MATRICES = "struct cv_Matrices { mat4 modelView; mat4 mvp; mat3 normal; };\n"
            + "layout(std140, set = 0, binding = " + GlProgram.BINDING_MATRICES + ") uniform cv_MatrixSlots { cv_Matrices cv_Matrix[" + Matrices.SLOTS + "]; };\n";
    private static final String POSES = "struct cv_Pose { vec4 move; vec4 turn; };\n"
            + "layout(std140, set = 0, binding = " + GlProgram.BINDING_UNIFORMS + ") uniform cv_PoseBlock { cv_Pose cv_Poses[" + ModelParts.POSES + "]; };\n" + """
            precise vec3 cv_Turn(vec3 v, vec3 s, vec3 c) {
            v = vec3(v.x, c.x * v.y - s.x * v.z, s.x * v.y + c.x * v.z);
            v = vec3(c.y * v.x + s.y * v.z, v.y, c.y * v.z - s.y * v.x);
            return vec3(c.z * v.x - s.z * v.y, s.z * v.x + c.z * v.y, v.z);
            }
            """;
    private final List<Unit> units = new ArrayList<>();
    private final LinkedShaders result = new LinkedShaders();
    private final StringBuilder inputs = new StringBuilder(), varyingsOut = new StringBuilder(), varyingsIn = new StringBuilder();
    private int varyingLocation;

    FixedShaders(FixedKey key) {
        start(key.global);
        colorArray = read(1) != 0;
        normalArray = read(1) != 0;
        lighting = read(1) != 0;
        lights = read(8);
        positional = read(8);
        spot = read(8);
        specular = read(1) != 0;
        colorMaterial = read(3);
        normalize = read(1) != 0;
        flat = read(1) != 0;
        twoSide = read(1) != 0;
        localViewer = read(1) != 0;
        fog = read(2);
        fogDistance = read(2);
        clipPlanes = read(6);
        points = read(1) != 0;
        pointSmooth = read(1) != 0;
        wideLines = read(1) != 0;
        boolean instanced = read(1) != 0;
        letters = read(1) != 0;
        poses = read(1) != 0;
        rescale = read(1) != 0;
        matrices = "cv_Matrix[" + (instanced || wideLines ? "0" : poses ? "cv_Slot" : "gl_InstanceIndex") + "].";
        for (int i = 0; i < key.units.length; i++) if (key.units[i] != 0) units.add(new Unit(i, key.units[i]));
    }

    private void start(long key) {
        bits = key;
    }

    private int read(int width) {
        int value = (int) (bits & (1L << width) - 1);
        bits >>>= width;
        return value;
    }

    LinkedShaders generate() {
        String vertex = vertexMain().replace("cv_Mvp", matrices + "mvp").replace("cv_ModelViewMatrix", matrices + "modelView").replace("cv_NormalMatrix", matrices + "normal");
        String fragment = fragmentMain();
        result.usesFixed = usesFixed(vertex) || usesFixed(fragment);
        result.usesMatrices = result.usesMatrixSlots = true;
        result.usesPoses = poses;
        result.vertex = "#version 450\n" + GlslTranslator.PUSH_CONSTANTS + (usesFixed(vertex) ? FixedBlock.DECLARATION : "") + MATRICES + (poses ? POSES : "")
                + inputs + varyingsOut + (clipPlanes != 0 ? "out float gl_ClipDistance[" + Integer.bitCount(clipPlanes) + "];\n" : "") + "invariant gl_Position;\nvoid main() {\n" + vertex + "}\n";
        StringBuilder samplers = new StringBuilder();
        for (Unit unit : units) {
            String type = switch (unit.slot) {
                case GlState.T_1D -> "sampler1D";
                case GlState.T_3D -> "sampler3D";
                case GlState.T_CUBE -> "samplerCube";
                default -> "sampler2D";
            };
            int target = switch (unit.slot) {
                case GlState.T_1D -> 0x0DE0;
                case GlState.T_3D -> 0x806F;
                case GlState.T_CUBE -> 0x8513;
                case GlState.T_RECT -> GlslType.TEXTURE_RECTANGLE;
                default -> 0x0DE1;
            };
            samplers.append("layout(set = 0, binding = ").append(GlProgram.BINDING_RESOURCES + result.samplers.size()).append(") uniform ").append(type).append(" cv_texture").append(unit.index).append(";\n");
            result.samplers.add(new LinkedShaders.Resource("cv_texture" + unit.index, target, unit.index));
        }
        result.fragment = "#version 450\n" + GlslTranslator.PUSH_CONSTANTS + (usesFixed(fragment) ? FixedBlock.DECLARATION : "") + samplers + varyingsIn
                + "layout(location = 0) out vec4 cv_FragColor;\n" + GlslTranslator.ALPHA_TEST + "void main() {\n" + fragment + "}\n";
        return result;
    }

    private static boolean usesFixed(String source) {
        for (String member : FixedBlock.MEMBERS) if (source.contains(member)) return true;
        return false;
    }

    private void varying(String type, String name, boolean flat) {
        String text = "layout(location = " + varyingLocation++ + ") " + (flat ? "flat " : "");
        varyingsOut.append(text).append("out ").append(type).append(' ').append(name).append(";\n");
        varyingsIn.append(text).append("in ").append(type).append(' ').append(name).append(";\n");
    }

    private final List<String[]> attributes = new ArrayList<>();

    private String attribute(int source, String type) {
        String name = "a" + source;
        for (String[] known : attributes) if (known[1].equals(name)) return name;
        attributes.add(new String[]{type, name});
        result.attributeSources.add(source);
        result.attributeTypes.add(0);
        return name;
    }

    private String vertexMain() {
        StringBuilder out = new StringBuilder();
        String position = attribute(Attr.VERTEX, "vec4");
        boolean eye = fog != 0 || clipPlanes != 0 || positional != 0 || localViewer;
        boolean normal = lighting;
        for (Unit unit : units) {
            eye |= unit.generates(2, 4);
            normal |= unit.generates(3, 5);
        }
        String normalSource = !normal ? "" : normalArray ? attribute(Attr.NORMAL, "vec3") : "cv_Normal";
        String object = position;
        if (poses) {
            out.append("precise vec3 cv_Posed = ").append(position).append(".xyz;\n");
            if (normal) out.append("vec3 cv_PosedNormal = ").append(normalSource).append(";\n");
            out.append("""
                    int cv_Slot = 0;
                    for (int cv_Next = gl_InstanceIndex; cv_Next >= 0;) {
                    vec4 cv_Move = cv_Poses[cv_Next].move, cv_Angles = cv_Poses[cv_Next].turn;
                    vec3 cv_Sin = sin(cv_Angles.xyz), cv_Cos = cos(cv_Angles.xyz);
                    cv_Posed = cv_Turn(cv_Posed, cv_Sin, cv_Cos) + cv_Move.xyz;
                    """);
            if (normal) out.append("cv_PosedNormal = cv_Turn(cv_PosedNormal, cv_Sin, cv_Cos);\n");
            out.append("cv_Slot = int(cv_Move.w);\nint cv_Parent = int(cv_Angles.w);\ncv_Next = cv_Parent < cv_Next ? cv_Parent : -1;\n}\n");
            position = "vec4(cv_Posed, 1.0)";
            normalSource = "cv_PosedNormal";
        }
        if (!wideLines) out.append("gl_Position = cv_Mvp * ").append(position).append(";\n");
        if (eye) out.append("vec3 eye = (cv_ModelViewMatrix * ").append(position).append(").xyz;\n");
        if (normal) {
            out.append("vec3 normal = cv_NormalMatrix * ").append(normalSource).append(";\n");
            if (rescale) out.append("normal /= length(cv_NormalMatrix[2]);\n");
            else if (normalize) out.append("normal = normalize(normal);\n");
        }
        if (lighting) {
            lighting(out, "vColor", "normal");
            varying("vec4", "vColor", flat);
            if (twoSide) {
                lighting(out, "vBackColor", "-normal");
                varying("vec4", "vBackColor", flat);
            }
        } else if (colorArray) {
            out.append("vColor = ").append(attribute(Attr.COLOR, "vec4")).append(";\n");
            varying("vec4", "vColor", flat);
        }
        for (Unit unit : units) if (unit.varying()) coordinates(out, unit, object);
        if (fog != 0) {
            String distance = fogDistance == RADIAL ? "length(eye)" : fogDistance == PLANE_SIGNED ? "-eye.z" : "abs(eye.z)";
            out.append("vFog = ").append(fog == FOG_LINEAR ? "(cv_FogState.end - " + distance + ") * cv_FogState.scale" : distance).append(";\n");
            varying("float", "vFog", false);
        }
        int distance = 0;
        for (int rest = clipPlanes; rest != 0; rest &= rest - 1) {
            out.append("gl_ClipDistance[").append(distance++).append("] = dot(vec4(eye, 1.0), cv_ClipPlane[").append(Integer.numberOfTrailingZeros(rest)).append("]);\n");
        }
        if (points) out.append("gl_PointSize = max(cv_Raster.w, 1.0);\n");
        int count = attributes.size();
        for (int i = 0; i < count; i++) {
            String[] attribute = attributes.get(i);
            inputs.append("layout(location = ").append(i).append(") in ").append(attribute[0]).append(' ').append(attribute[1]).append(wideLines ? "s" : "").append(";\n");
            if (wideLines) inputs.append("layout(location = ").append(i + count).append(") in ").append(attribute[0]).append(' ').append(attribute[1]).append("e;\n");
        }
        if (wideLines) {
            for (int i = 0; i < count; i++) {
                result.attributeSources.add(result.attributeSources.get(i));
                result.attributeTypes.add(0);
            }
            out.insert(0, wideLine(position));
        }
        return out.append(GlslTranslator.DEPTH_FIX).toString();
    }

    private String wideLine(String position) {
        StringBuilder out = new StringBuilder("vec4 clip0 = cv_Mvp * " + position + "s, clip1 = cv_Mvp * " + position + "e;\n" + """
                bool end = gl_VertexIndex == 1 || gl_VertexIndex >= 4;
                float side = gl_VertexIndex == 2 || gl_VertexIndex == 3 || gl_VertexIndex == 5 ? 1.0 : -1.0;
                float near0 = clip0.z + clip0.w, near1 = clip1.z + clip1.w;
                float t0 = near0 < 0.0 && near1 > 0.0 ? near0 / (near0 - near1) : 0.0;
                float t1 = near1 < 0.0 && near0 > 0.0 ? near0 / (near0 - near1) : 1.0;
                vec4 from = mix(clip0, clip1, t0), to = mix(clip0, clip1, t1);
                vec2 direction = (to.xy / to.w - from.xy / from.w) * cv_Raster.xy;
                float size = length(direction);
                direction = size > 0.0 ? direction / size : vec2(1.0, 0.0);
                float t = end ? t1 : t0;
                gl_Position = end ? to : from;
                gl_Position.xy += vec2(-direction.y, direction.x) * side * max(cv_Raster.z, 1.0) / cv_Raster.xy * gl_Position.w;
                """);
        for (String[] attribute : attributes) {
            out.append(attribute[0]).append(' ').append(attribute[1]).append(" = mix(").append(attribute[1]).append("s, ").append(attribute[1]).append("e, t);\n");
        }
        return out.toString();
    }

    private void lighting(StringBuilder out, String target, String normal) {
        String color = colorMaterial == 0 ? "" : colorArray ? attribute(Attr.COLOR, "vec4") : "cv_Color";
        String emission = colorMaterial == 1 ? color : "cv_Material.emission";
        String ambient = colorMaterial == 2 || colorMaterial == 5 ? color : "cv_Material.ambient";
        String diffuse = colorMaterial == 3 || colorMaterial == 5 ? color : "cv_Material.diffuse";
        String specularColor = colorMaterial == 4 ? color : "cv_Material.specular";
        out.append("{\nvec3 n = ").append(normal).append(";\nvec3 ambient = cv_LightModel.ambient.rgb, diffuse = vec3(0.0), specular = vec3(0.0);\n");
        for (int rest = lights; rest != 0; rest &= rest - 1) {
            int i = Integer.numberOfTrailingZeros(rest);
            String light = "cv_LightSource[" + i + "]";
            boolean near = (positional >> i & 1) != 0;
            out.append("{\n");
            if (near) {
                out.append("vec3 l = ").append(light).append(".position.xyz / ").append(light).append(".position.w - eye;\nfloat d = length(l);\nl /= d;\n")
                        .append("float f = 1.0 / (").append(light).append(".constantAttenuation + d * (").append(light).append(".linearAttenuation + d * ").append(light).append(".quadraticAttenuation));\n");
            } else {
                out.append("vec3 l = normalize(").append(light).append(".position.xyz);\n");
            }
            if ((spot >> i & 1) != 0) {
                out.append("float s = dot(-l, normalize(").append(light).append(".spotDirection));\n").append(near ? "f *= " : "float f = ")
                        .append("s < ").append(light).append(".spotCosCutoff ? 0.0 : pow(max(s, 1e-6), ").append(light).append(".spotExponent);\n");
            }
            String factor = near || (spot >> i & 1) != 0 ? " * f" : "";
            out.append("float nl = max(dot(n, l), 0.0);\nambient += ").append(light).append(".ambient.rgb").append(factor).append(";\ndiffuse += ").append(light).append(".diffuse.rgb * nl").append(factor).append(";\n");
            if (specular) {
                String half = localViewer ? "normalize(l - normalize(eye))" : near ? "normalize(l + vec3(0.0, 0.0, 1.0))" : light + ".halfVector.xyz";
                out.append("if (nl > 0.0) specular += ").append(light).append(".specular.rgb * pow(max(dot(n, ").append(half).append("), 1e-6), cv_Material.shininess)").append(factor).append(";\n");
            }
            out.append("}\n");
        }
        out.append(target).append(" = clamp(vec4(").append(emission).append(".rgb + ").append(ambient).append(".rgb * ambient + ").append(diffuse).append(".rgb * diffuse");
        if (specular) out.append(" + ").append(specularColor).append(".rgb * specular");
        out.append(", ").append(diffuse).append(".a), 0.0, 1.0);\n}\n");
    }

    private void coordinates(StringBuilder out, Unit unit, String position) {
        String name = "c" + unit.index;
        String source = unit.array ? attribute(Attr.TEXCOORD0 + unit.index, "vec4") : unit.constant();
        if (unit.generates()) {
            out.append("vec4 ").append(name).append(" = ").append(source).append(";\n");
            if (unit.generates(3, 4)) {
                out.append("vec3 r").append(unit.index).append(" = reflect(normalize(eye), normal);\n");
                if (unit.generates(3, 3)) {
                    out.append("vec3 m").append(unit.index).append(" = r").append(unit.index).append(" + vec3(0.0, 0.0, 1.0);\nvec2 sphere").append(unit.index)
                            .append(" = m").append(unit.index).append(".xy / (2.0 * length(m").append(unit.index).append(")) + 0.5;\n");
                }
            }
            for (int i = 0; i < 4; i++) {
                String component = ".xyzw".substring(i + 1, i + 2);
                String value = switch (unit.generated[i]) {
                    case 0 -> null;
                    case 1 -> "dot(" + position + ", cv_TexGen[" + (unit.index * 8 + i) + "])";
                    case 2 -> "dot(vec4(eye, 1.0), cv_TexGen[" + (unit.index * 8 + 4 + i) + "])";
                    case 3 -> i < 2 ? "sphere" + unit.index + "." + component : null;
                    case 4 -> i < 3 ? "r" + unit.index + "." + component : null;
                    default -> i < 3 ? "normal." + component : null;
                };
                if (value != null) out.append(name).append('.').append(component).append(" = ").append(value).append(";\n");
            }
            source = name;
        }
        out.append("vTexCoord").append(unit.index).append(" = ").append(unit.transformed(source)).append(";\n");
        varying("vec" + unit.components(), "vTexCoord" + unit.index, false);
    }

    private String fragmentMain() {
        StringBuilder out = new StringBuilder("vec4 color = ");
        out.append(!lighting && !colorArray ? "cv_Color" : twoSide && lighting ? "gl_FrontFacing ? vColor : vBackColor" : "vColor").append(";\n");
        if (pointSmooth) out.append("if (distance(gl_PointCoord, vec2(0.5)) > 0.5) discard;\n");
        boolean combine = units.stream().anyMatch(unit -> unit.mode == FixedKey.COMBINE);
        if (combine) out.append("vec4 primary = color;\n");
        for (Unit unit : units) {
            String coordinates = "vTexCoord" + unit.index;
            if (!unit.varying()) {
                coordinates = "k" + unit.index;
                String constant = unit.components() == 4 ? unit.constant() : "(" + unit.constant() + " / " + unit.constant() + ".w)";
                out.append("vec").append(unit.components()).append(' ').append(coordinates).append(" = ").append(unit.transformed(constant)).append(";\n");
            }
            out.append("vec4 t").append(unit.index).append(" = ").append(unit.sample(coordinates)).append(";\n");
            if (letters && unit.index == 0 && unit.varying()) out.append("if (vTexCoord0.x < ").append(FixedFunction.UNTEXTURED / 2).append(") t0 = vec4(1.0);\n");
        }
        for (Unit unit : units) environment(out, unit);
        if (fog != 0) {
            String factor = fog == FOG_LINEAR ? "vFog" : fog == FOG_EXP ? "exp(-cv_FogState.density * vFog)" : "exp(-cv_FogState.density * cv_FogState.density * vFog * vFog)";
            out.append("color.rgb = mix(cv_FogState.color.rgb, color.rgb, clamp(").append(factor).append(", 0.0, 1.0));\n");
        }
        return out.append("if (cv_AlphaFunc != 0x0207 && cv_alphaFails(color.a)) discard;\ncv_FragColor = color;\n").toString();
    }

    private void environment(StringBuilder out, Unit unit) {
        String t = "t" + unit.index, e = "cv_EnvColor[" + unit.index + "]";
        boolean alphaOnly = unit.format == 2;
        switch (unit.mode) {
            case FixedKey.MODULATE -> out.append(alphaOnly ? "color.a *= " + t + ".a;\n" : "color *= " + t + ";\n");
            case FixedKey.REPLACE -> out.append(alphaOnly ? "color.a = " + t + ".a;\n" : unit.format == 1 ? "color.rgb = " + t + ".rgb;\n" : "color = " + t + ";\n");
            case FixedKey.DECAL -> out.append(alphaOnly ? "" : "color.rgb = mix(color.rgb, " + t + ".rgb, " + t + ".a);\n");
            case FixedKey.BLEND -> out.append(alphaOnly ? "color.a *= " + t + ".a;\n" : "color = vec4(mix(color.rgb, " + e + ".rgb, " + t + ".rgb), color.a * " + t + ".a);\n");
            case FixedKey.ADD -> out.append(alphaOnly ? "color.a *= " + t + ".a;\n" : "color = vec4(min(color.rgb + " + t + ".rgb, 1.0), color.a * " + t + ".a);\n");
            default -> {
                String alpha = "clamp((" + combine(unit, unit.combineAlpha, 3, ".a") + ") * " + unit.scaleAlpha + ".0, 0.0, 1.0)";
                String rgb = combine(unit, unit.combineRgb, 0, ".rgb");
                if (unit.combineRgb == 7) out.append("color = clamp(vec4(").append(rgb).append(") * ").append(unit.scaleRgb).append(".0, 0.0, 1.0);\n");
                else out.append("color = vec4(clamp((").append(rgb).append(") * ").append(unit.scaleRgb).append(".0, 0.0, 1.0), ").append(alpha).append(");\n");
            }
        }
    }

    private String combine(Unit unit, int mode, int first, String part) {
        String a = argument(unit, first, part), b = argument(unit, first + 1, part), c = argument(unit, first + 2, part);
        return switch (mode) {
            case 0 -> a;
            case 1 -> a + " * " + b;
            case 2 -> a + " + " + b;
            case 3 -> a + " + " + b + " - 0.5";
            case 4 -> "mix(" + b + ", " + a + ", " + c + ")";
            case 5 -> a + " - " + b;
            default -> part.equals(".rgb") ? "vec3(4.0 * dot(" + a + " - 0.5, " + b + " - 0.5))" + (mode == 7 ? ".rrrr" : "") : a + " * " + b;
        };
    }

    private String argument(Unit unit, int index, String part) {
        int source = unit.sources[index];
        int crossbar = source - 4;
        String value = switch (source) {
            case 0 -> "t" + unit.index;
            case 1 -> "cv_EnvColor[" + unit.index + "]";
            case 2 -> "primary";
            case 3 -> "color";
            default -> units.stream().anyMatch(other -> other.index == crossbar) ? "t" + crossbar : "vec4(0.0, 0.0, 0.0, 1.0)";
        };
        int operand = unit.operands[index];
        String swizzle = part.equals(".a") || operand >= 2 ? part.equals(".rgb") ? ".aaa" : ".a" : ".rgb";
        return (operand & 1) == 0 ? value + swizzle : "(1.0 - " + value + swizzle + ")";
    }
}
