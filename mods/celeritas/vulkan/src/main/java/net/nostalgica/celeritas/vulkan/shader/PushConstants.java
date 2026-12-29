package net.nostalgica.celeritas.vulkan.shader;

/** Push constant layout shared by every program, 128 bytes, visible to all graphics stages. */
public final class PushConstants {
    /** mat4 projection * modelview. */
    public static final int MVP = 0;
    /** vec4 current color, used when the color array is off. */
    public static final int COLOR = 64;
    /** vec3 current normal, used when the normal array is off. */
    public static final int NORMAL = 80;
    /** float alpha test reference. */
    public static final int ALPHA_REF = 92;
    /** vec4 current texture coordinate of unit 0, then unit 1. Units 2..7 live in the fixed block. */
    public static final int TEXCOORD0 = 96;
    public static final int TEXCOORD1 = 112;
    public static final int SIZE = 128;

    private PushConstants() {
    }
}
