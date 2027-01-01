package net.nostalgica.reveritas.vulkan.gl;

public final class Dirty {
    public static final int PROGRAM = 1;
    public static final int PIPELINE = 1 << 1;
    public static final int VERTEX = 1 << 2;
    public static final int DESCRIPTORS = 1 << 3;
    public static final int MATRIX = 1 << 4;
    public static final int CONSTANTS = 1 << 5;
    public static final int FIXED = 1 << 6;
    public static final int VIEWPORT = 1 << 7;
    public static final int SCISSOR = 1 << 8;
    public static final int RASTER = 1 << 9;
    public static final int BLEND_COLOR = 1 << 10;
    public static final int FRAMEBUFFER = 1 << 11;
    public static final int SWITCHES = 1 << 12;
    public static final int SETTINGS = 1 << 13;
    public static final int ALL = -1;

    private Dirty() {
    }
}
