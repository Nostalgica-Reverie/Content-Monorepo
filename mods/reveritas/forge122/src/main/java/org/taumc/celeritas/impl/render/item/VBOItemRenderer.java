package org.taumc.celeritas.impl.render.item;

import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArraySet;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.SimpleBakedModel;
import net.minecraft.client.renderer.color.ItemColors;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.BakedItemModel;
import net.minecraftforge.client.model.PerspectiveMapWrapper;
import net.minecraftforge.client.model.pipeline.LightUtil;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.lwjgl.opengl.GL11;
import org.taumc.celeritas.core.VulkanLaunch;
import org.taumc.celeritas.impl.render.terrain.sprite.SpriteUtil;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws item models from vertex buffers built once per model, instead of re-submitting every quad each frame.
 * <p>
 * This stands in for {@code RenderItem.renderModel(IBakedModel, int, ItemStack)} and must leave the same result and
 * GL state behind. A mesh is the model's quads as vanilla writes them in {@link DefaultVertexFormats#ITEM}, in its
 * submission order, split into runs of quads that share a tint index. The per-stack tint is applied with {@code glColor}
 * per run, with the colour array disabled, which only matches vanilla's per-vertex multiply because eligible quads are
 * white.
 * <p>
 * Meshes are kept in an LRU bounded by memory and entry count. A model is only meshed when it is drawn a second time,
 * so models that a mod bakes for a single draw never reach the GPU. Only used on the render thread.
 */
public final class VBOItemRenderer {
    private static final long BUDGET_BYTES = 48L << 20;
    private static final int MAX_ENTRIES = 4096;
    // A rough cost of an entry's heap footprint, so placeholders count against the budget too.
    private static final int ENTRY_OVERHEAD_BYTES = 64;

    // The layout of DefaultVertexFormats.ITEM.
    private static final int VERTEX_BYTES = 28;
    private static final int COLOR_OFFSET = 12;
    private static final int TEXTURE_OFFSET = 16;
    private static final int NORMAL_OFFSET = 24;

    private static final TextureAtlasSprite[] NO_SPRITES = new TextureAtlasSprite[0];
    private static final Mesh PENDING = new Mesh(0, 0, 0, new int[0], NO_SPRITES, ENTRY_OVERHEAD_BYTES);
    private static final Mesh INELIGIBLE = new Mesh(0, 0, 0, new int[0], NO_SPRITES, ENTRY_OVERHEAD_BYTES);

    private static final Reference2ObjectLinkedOpenHashMap<IBakedModel, Mesh> MESHES = new Reference2ObjectLinkedOpenHashMap<>();
    private static final List<BakedQuad> QUADS = new ArrayList<>();
    private static long usedBytes;
    private static final BufferBuilder SCRATCH = new BufferBuilder(0x8000);

    /**
     * The wrapper Forge bakes every non-generated JSON model in. With no block state, its quads are those of the
     * {@link SimpleBakedModel} it wraps.
     */
    private static final Class<?> VANILLA_WRAPPER = findVanillaWrapper();

    private static final MethodHandle DRAW_LIST = VulkanLaunch.isActive() && !"false".equals(System.getProperty("reveritas.vulkan.items"))
            ? VulkanLaunch.find("drawItem", MethodType.methodType(boolean.class, int.class, int.class)) : null;

    private VBOItemRenderer() {
    }

    private static Class<?> findVanillaWrapper() {
        try {
            Class<?> type = Class.forName("net.minecraftforge.client.model.ModelLoader$VanillaModelWrapper$1", false,
                    VBOItemRenderer.class.getClassLoader());
            return type.getSuperclass() == PerspectiveMapWrapper.class ? type : null;
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    /**
     * Draws the model as {@code RenderItem.renderModel} would.
     *
     * @return false if the model isn't cached, in which case the caller must draw it the vanilla way
     */
    public static boolean render(IBakedModel model, int color, ItemStack stack, ItemColors itemColors) {
        if (!OpenGlHelper.vboSupported || ShaderModBridge.areShadersEnabled()) {
            return false;
        }

        Class<?> type = model.getClass();
        // Only models whose quads are fixed at bake time; subclasses and other models may vary them per call.
        if (type != BakedItemModel.class && type != SimpleBakedModel.class && type != VANILLA_WRAPPER) {
            return false;
        }

        Mesh mesh = MESHES.getAndMoveToLast(model);
        if (mesh == null) {
            MESHES.put(model, PENDING);
            usedBytes += PENDING.bytes;
            evict();
            return false;
        }
        if (mesh == PENDING) {
            if (DRAW_LIST != null && GL11.glGetInteger(GL11.GL_LIST_INDEX) != 0) {
                return false;
            }
            mesh = build(model);
            MESHES.put(model, mesh);
            usedBytes += mesh.bytes - PENDING.bytes;
            evict();
        }
        if (mesh == INELIGIBLE) {
            return false;
        }

        draw(mesh, color, stack, itemColors);
        return true;
    }

    /**
     * Deletes every cached mesh. Must be called when models are rebaked, since their quads' UVs refer to the old atlas.
     */
    public static void clear() {
        for (Mesh mesh : MESHES.values()) {
            mesh.delete();
        }
        MESHES.clear();
        usedBytes = 0;
    }

    private static void evict() {
        // The most recently used entry is the one about to be drawn, so it is never evicted.
        while ((usedBytes > BUDGET_BYTES || MESHES.size() > MAX_ENTRIES) && MESHES.size() > 1) {
            Mesh mesh = MESHES.removeFirst();
            usedBytes -= mesh.bytes;
            mesh.delete();
        }
    }

    private static Mesh build(IBakedModel model) {
        List<BakedQuad> quads = QUADS;
        quads.clear();
        try {
            for (EnumFacing facing : EnumFacing.VALUES) {
                quads.addAll(model.getQuads(null, facing, 0L));
            }
            quads.addAll(model.getQuads(null, null, 0L));
            return quads.isEmpty() ? INELIGIBLE : upload(quads);
        } finally {
            quads.clear();
        }
    }

    /**
     * Whether any vertex has nonzero light in the quad's lightmap element, which vanilla packs as two shorts.
     */
    private static boolean hasLightmap(BakedQuad quad) {
        VertexFormat format = quad.getFormat();
        if (!format.hasUvOffset(1)) {
            return false;
        }
        int offset = format.getUvOffsetById(1);
        if (offset % 4 != 0) {
            return true;
        }
        int[] data = quad.getVertexData();
        int stride = format.getIntegerSize();
        for (int v = 0; v < 4; v++) {
            if (data[v * stride + offset / 4] != 0) {
                return true;
            }
        }
        return false;
    }

    private static Mesh upload(List<BakedQuad> quads) {
        int quadCount = quads.size();

        // Packed (first vertex, vertex count, tint index) triples.
        int[] runs = new int[3 * 4];
        int runCount = 0;
        // Only animated sprites need marking, since the flag only decides which animations update.
        ReferenceArraySet<TextureAtlasSprite> animatedSprites = null;

        BufferBuilder builder = SCRATCH;
        builder.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        try {
            for (int i = 0; i < quadCount; i++) {
                BakedQuad quad = quads.get(i);
                // Forge's emissive path toggles lighting for unshaded quads and changes lightmap coordinates for lit
                // ones, which a single draw can't reproduce.
                if (!quad.shouldApplyDiffuseLighting() || hasLightmap(quad)) {
                    return INELIGIBLE;
                }
                LightUtil.renderQuadColor(builder, quad, -1);

                int tint = quad.getTintIndex();
                if (runCount > 0 && runs[(runCount - 1) * 3 + 2] == tint) {
                    runs[(runCount - 1) * 3 + 1] += 4;
                } else {
                    if ((runCount + 1) * 3 > runs.length) {
                        runs = Arrays.copyOf(runs, runs.length * 2);
                    }
                    runs[runCount * 3] = i * 4;
                    runs[runCount * 3 + 1] = 4;
                    runs[runCount * 3 + 2] = tint;
                    runCount++;
                }

                TextureAtlasSprite sprite = quad.getSprite();
                if (sprite != null && sprite.hasAnimationMetadata()) {
                    if (animatedSprites == null) {
                        animatedSprites = new ReferenceArraySet<>(2);
                    }
                    animatedSprites.add(sprite);
                }
            }
        } finally {
            builder.finishDrawing();
        }

        try {
            int vertexCount = builder.getVertexCount();
            if (vertexCount != quadCount * 4) {
                return INELIGIBLE;
            }
            ByteBuffer buffer = builder.getByteBuffer();
            // Tints are applied with glColor, which can only stand in for the vertex colour multiply if it is white.
            for (int v = 0; v < vertexCount; v++) {
                if (buffer.getInt(v * VERTEX_BYTES + COLOR_OFFSET) != -1) {
                    return INELIGIBLE;
                }
            }

            if (DRAW_LIST != null) {
                return new Mesh(0, compile(buffer, runs, runCount), vertexCount, Arrays.copyOf(runs, runCount * 3),
                        animatedSprites == null ? NO_SPRITES : animatedSprites.toArray(NO_SPRITES), ENTRY_OVERHEAD_BYTES + vertexCount * VERTEX_BYTES);
            }

            int vbo = OpenGlHelper.glGenBuffers();
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, vbo);
            OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, buffer, OpenGlHelper.GL_STATIC_DRAW);
            OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);

            return new Mesh(vbo, 0, vertexCount, Arrays.copyOf(runs, runCount * 3),
                    animatedSprites == null ? NO_SPRITES : animatedSprites.toArray(NO_SPRITES), ENTRY_OVERHEAD_BYTES + vertexCount * VERTEX_BYTES);
        } finally {
            builder.reset();
        }
    }

    private static int compile(ByteBuffer buffer, int[] runs, int runCount) {
        int lists = GL11.glGenLists(runCount);
        GlStateManager.glVertexPointer(3, GL11.GL_FLOAT, VERTEX_BYTES, slice(buffer, 0));
        GlStateManager.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.glTexCoordPointer(2, GL11.GL_FLOAT, VERTEX_BYTES, slice(buffer, TEXTURE_OFFSET));
        GlStateManager.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glNormalPointer(GL11.GL_BYTE, VERTEX_BYTES, slice(buffer, NORMAL_OFFSET));
        GlStateManager.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        for (int i = 0; i < runCount; i++) {
            GL11.glNewList(lists + i, GL11.GL_COMPILE);
            GlStateManager.glDrawArrays(GL11.GL_QUADS, runs[i * 3], runs[i * 3 + 1]);
            GL11.glEndList();
        }
        GlStateManager.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlStateManager.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GlStateManager.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        return lists;
    }

    private static ByteBuffer slice(ByteBuffer buffer, int offset) {
        ByteBuffer part = buffer.duplicate().order(buffer.order());
        ((java.nio.Buffer) part).position(offset);
        return part;
    }

    private static int tinted(int tint, ItemStack stack, ItemColors itemColors) {
        if (tint == -1) {
            return -1;
        }
        int argb = itemColors.colorMultiplier(stack, tint);
        if (EntityRenderer.anaglyphEnable) {
            argb = TextureUtil.anaglyphColor(argb);
        }
        return argb | 0xFF000000;
    }

    private static void drawLists(Mesh mesh, int color, ItemStack stack, ItemColors itemColors) {
        boolean tints = color == -1 && !stack.isEmpty();
        int[] runs = mesh.runs;
        for (int i = 0; i * 3 < runs.length; i++) {
            int argb = tints ? tinted(runs[i * 3 + 2], stack, itemColors) : color;
            try {
                if ((boolean) DRAW_LIST.invokeExact(mesh.lists + i, argb)) {
                    continue;
                }
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
            GL11.glPushAttrib(GL11.GL_CURRENT_BIT);
            setColor(argb);
            GL11.glCallList(mesh.lists + i);
            GL11.glPopAttrib();
        }
        GlStateManager.resetColor();
    }

    private static void draw(Mesh mesh, int color, ItemStack stack, ItemColors itemColors) {
        for (TextureAtlasSprite sprite : mesh.animatedSprites) {
            SpriteUtil.markSpriteActive(sprite);
        }

        if (mesh.lists != 0) {
            drawLists(mesh, color, stack, itemColors);
            return;
        }

        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, mesh.vbo);
        GlStateManager.glVertexPointer(3, GL11.GL_FLOAT, VERTEX_BYTES, 0);
        GlStateManager.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.glTexCoordPointer(2, GL11.GL_FLOAT, VERTEX_BYTES, TEXTURE_OFFSET);
        GlStateManager.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glNormalPointer(GL11.GL_BYTE, VERTEX_BYTES, NORMAL_OFFSET);
        GlStateManager.glEnableClientState(GL11.GL_NORMAL_ARRAY);

        // Later draws may rely on the current colour set before the item was drawn, so the tints must not leak.
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT);

        // Mirrors RenderItem.renderQuads: only a draw in the stack's own colours is tinted per quad.
        if (color == -1 && !stack.isEmpty()) {
            int[] runs = mesh.runs;
            for (int r = 0; r < runs.length; r += 3) {
                int tint = runs[r + 2];
                setColor(tinted(tint, stack, itemColors));
                GlStateManager.glDrawArrays(GL11.GL_QUADS, runs[r], runs[r + 1]);
            }
        } else {
            setColor(color);
            GlStateManager.glDrawArrays(GL11.GL_QUADS, 0, mesh.vertexCount);
        }

        GL11.glPopAttrib();

        GlStateManager.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GlStateManager.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GlStateManager.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        // Vanilla draws from client memory, so it expects no array buffer to be bound.
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        // Forge's postDraw does this after any draw with a colour array.
        GlStateManager.resetColor();
    }

    private static void setColor(int argb) {
        GL11.glColor4ub((byte) (argb >> 16), (byte) (argb >> 8), (byte) argb, (byte) (argb >>> 24));
    }

    private static final class Mesh {
        final int vbo;
        final int lists;
        final int vertexCount;
        final int[] runs;
        final TextureAtlasSprite[] animatedSprites;
        // The entry's cost against the budget.
        final int bytes;

        Mesh(int vbo, int lists, int vertexCount, int[] runs, TextureAtlasSprite[] animatedSprites, int bytes) {
            this.vbo = vbo;
            this.lists = lists;
            this.vertexCount = vertexCount;
            this.runs = runs;
            this.animatedSprites = animatedSprites;
            this.bytes = bytes;
        }

        void delete() {
            if (this.vbo != 0) {
                OpenGlHelper.glDeleteBuffers(this.vbo);
            }
            if (this.lists != 0) {
                GL11.glDeleteLists(this.lists, this.runs.length / 3);
            }
        }
    }
}
