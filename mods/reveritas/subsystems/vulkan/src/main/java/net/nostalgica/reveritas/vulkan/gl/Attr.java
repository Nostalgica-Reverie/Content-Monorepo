package net.nostalgica.reveritas.vulkan.gl;

/** Vertex attribute sources. 0..15 are generic attributes, the rest are the fixed-function arrays. */
public final class Attr {
    public static final int VERTEX = 16;
    public static final int NORMAL = 17;
    public static final int COLOR = 18;
    public static final int SECONDARY_COLOR = 19;
    public static final int FOG_COORD = 20;
    /** gl_MultiTexCoord0; unit n is {@code TEXCOORD0 + n}, n < 8. */
    public static final int TEXCOORD0 = 21;
    public static final int COUNT = 29;

    private Attr() {
    }
}
