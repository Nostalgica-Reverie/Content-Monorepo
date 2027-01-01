package net.nostalgica.reveritas.vulkan.shader;

import org.lwjgl.system.MemoryUtil;
import net.nostalgica.reveritas.vulkan.gl.GlState;
import net.nostalgica.reveritas.vulkan.gl.Matrices;

final class FixedBlock {
    private static final int FOG = 0, RASTER = 32, ENV_COLOR = 48, TEXTURE_MATRIX = 112, TEXCOORD = 624, CLIP_PLANE = 720, MATERIAL = 816,
            LIGHT_MODEL = 896, LIGHT = 912, LIGHT_SIZE = 128, TEXGEN = 1936;
    static final int SIZE = 2448;

    static final String[] MEMBERS = {"cv_FogState", "cv_Raster", "cv_EnvColor", "cv_TextureMatrix", "cv_CurrentTexCoord", "cv_ClipPlane", "cv_Material",
            "cv_LightModel", "cv_LightSource", "cv_TexGen"};

    static final String DECLARATION = """
            struct cv_FogParameters { vec4 color; float density, start, end, scale; };
            struct cv_MaterialParameters { vec4 emission, ambient, diffuse, specular; float shininess; };
            struct cv_LightModelParameters { vec4 ambient; };
            struct cv_LightSourceParameters {
                vec4 ambient, diffuse, specular, position, halfVector;
                vec3 spotDirection;
                float spotExponent, spotCutoff, spotCosCutoff, constantAttenuation, linearAttenuation, quadraticAttenuation;
            };
            layout(std140, set = 0, binding = 0) uniform cv_Fixed {
                cv_FogParameters cv_FogState;
                vec4 cv_Raster;
                vec4 cv_EnvColor[4];
                mat4 cv_TextureMatrix[8];
                vec4 cv_CurrentTexCoord[6];
                vec4 cv_ClipPlane[6];
                cv_MaterialParameters cv_Material;
                cv_LightModelParameters cv_LightModel;
                cv_LightSourceParameters cv_LightSource[8];
                vec4 cv_TexGen[32];
            };
            """;

    private static final int FOG_PART = 0, RASTER_PART = 1, ENV_COLOR_PART = 2, TEXTURE_MATRIX_PART = 6, TEXCOORD_PART = 14, CLIP_PLANE_PART = 15,
            MATERIAL_PART = 16, LIGHT_MODEL_PART = 17, LIGHT_PART = 18, TEXGEN_PART = 26;

    private FixedBlock() {
    }

    static int parts(String source) {
        if (source == null) return 0;
        String code = source.replace(DECLARATION, "");
        return whole(code, "cv_FogState", FOG_PART) | whole(code, "cv_Raster", RASTER_PART) | whole(code, "cv_CurrentTexCoord", TEXCOORD_PART)
                | whole(code, "cv_ClipPlane", CLIP_PLANE_PART) | whole(code, "cv_Material", MATERIAL_PART) | whole(code, "cv_LightModel", LIGHT_MODEL_PART)
                | elements(code, "cv_EnvColor", ENV_COLOR_PART, 4, 1) | elements(code, "cv_TextureMatrix", TEXTURE_MATRIX_PART, 8, 1)
                | elements(code, "cv_LightSource", LIGHT_PART, 8, 1) | elements(code, "cv_TexGen", TEXGEN_PART, 4, 8);
    }

    private static int whole(String code, String member, int part) {
        return code.contains(member) ? 1 << part : 0;
    }

    private static int elements(String code, String member, int part, int count, int group) {
        int all = (1 << count) - 1, used = 0;
        for (int at = code.indexOf(member); at >= 0; at = code.indexOf(member, at + 1)) {
            int from = at + member.length() + 1, to = from;
            while (to < code.length() && Character.isDigit(code.charAt(to))) to++;
            if (to == from || to - from > 3 || code.charAt(from - 1) != '[' || to >= code.length() || code.charAt(to) != ']') return all << part;
            used |= 1 << Integer.parseInt(code, from, to, 10) / group;
        }
        return (used & all) << part;
    }

    private static boolean has(int parts, int part) {
        return (parts >> part & 1) != 0;
    }

    private static void put(long address, float[] values, int from, int count) {
        for (int i = 0; i < count; i++) MemoryUtil.memPutFloat(address + i * 4L, values[from + i]);
    }

    static void write(long address, int parts) {
        if (has(parts, FOG_PART)) {
            put(address + FOG, GlState.fogColor, 0, 4);
            MemoryUtil.memPutFloat(address + FOG + 16, GlState.fogDensity);
            MemoryUtil.memPutFloat(address + FOG + 20, GlState.fogStart);
            MemoryUtil.memPutFloat(address + FOG + 24, GlState.fogEnd);
            float range = GlState.fogEnd - GlState.fogStart;
            MemoryUtil.memPutFloat(address + FOG + 28, range == 0f ? 1e20f : 1f / range);
        }
        if (has(parts, RASTER_PART)) {
            MemoryUtil.memPutFloat(address + RASTER, Math.max(1, GlState.viewportWidth));
            MemoryUtil.memPutFloat(address + RASTER + 4, Math.max(1, GlState.viewportHeight));
            MemoryUtil.memPutFloat(address + RASTER + 8, GlState.lineWidth);
            MemoryUtil.memPutFloat(address + RASTER + 12, GlState.pointSize);
        }
        for (int i = 0; i < GlState.FIXED_UNITS; i++) {
            if (has(parts, ENV_COLOR_PART + i)) put(address + ENV_COLOR + i * 16L, GlState.texEnvColor[i], 0, 4);
            if (has(parts, TEXGEN_PART + i)) put(address + TEXGEN + i * 128L, GlState.texGenPlanes[i], 0, 32);
        }
        for (int i = 0; i < 8; i++) if (has(parts, TEXTURE_MATRIX_PART + i)) put(address + TEXTURE_MATRIX + i * 64L, Matrices.texture[i], 0, 16);
        if (has(parts, TEXCOORD_PART)) put(address + TEXCOORD, GlState.texCoord, 8, 24);
        if (has(parts, CLIP_PLANE_PART)) for (int i = 0; i < 6; i++) put(address + CLIP_PLANE + i * 16L, GlState.clipPlanes[i], 0, 4);
        if (has(parts, MATERIAL_PART)) {
            float[] material = GlState.material;
            put(address + MATERIAL, material, 12, 4);
            put(address + MATERIAL + 16, material, 0, 12);
            MemoryUtil.memPutFloat(address + MATERIAL + 64, material[16]);
        }
        if (has(parts, LIGHT_MODEL_PART)) put(address + LIGHT_MODEL, GlState.lightModelAmbient, 0, 4);
        for (int i = 0; i < 8; i++) if (has(parts, LIGHT_PART + i)) writeLight(address + LIGHT + (long) i * LIGHT_SIZE, GlState.lights[i]);
    }

    private static void writeLight(long address, float[] light) {
        put(address, light, 4, 12);
        put(address + 48, light, 0, 4);
        float x = light[0], y = light[1], z = light[2];
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length > 0f) {
            x /= length;
            y /= length;
            z /= length;
        }
        z += 1f;
        length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length == 0f) length = 1f;
        MemoryUtil.memPutFloat(address + 64, x / length);
        MemoryUtil.memPutFloat(address + 68, y / length);
        MemoryUtil.memPutFloat(address + 72, z / length);
        MemoryUtil.memPutFloat(address + 76, 1f);
        put(address + 80, light, 19, 4);
        MemoryUtil.memPutFloat(address + 96, light[23]);
        MemoryUtil.memPutFloat(address + 100, light[23] == 180f ? -1f : (float) Math.cos(Math.toRadians(light[23])));
        put(address + 104, light, 16, 3);
    }
}
