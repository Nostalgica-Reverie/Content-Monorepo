package net.nostalgica.celeritas.vulkan.gl;

import static org.lwjgl.system.MemoryUtil.memGetByte;
import static org.lwjgl.system.MemoryUtil.memGetDouble;
import static org.lwjgl.system.MemoryUtil.memGetFloat;
import static org.lwjgl.system.MemoryUtil.memGetInt;
import static org.lwjgl.system.MemoryUtil.memGetShort;
import static org.lwjgl.system.MemoryUtil.memPutInt;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import net.nostalgica.celeritas.vulkan.vk.Vk;

/** Framebuffer and renderbuffer objects, clears, blits and pixel reads. */
public final class GlFramebuffers {
    /** VkFormats of the attachments: one per draw buffer (0 = unused), depth and stencil (0 = none). */
    public record Formats(int[] color, int depth, int stencil) {
    }

    private static final ArrayList<Formats> FORMATS = new ArrayList<>();

    private static GlFramebuffer[] framebuffers = new GlFramebuffer[64];
    private static final ArrayDeque<Integer> FREE_FRAMEBUFFERS = new ArrayDeque<>();
    private static int nextFramebuffer = 1;
    private static GlTexture[] renderbuffers = new GlTexture[64];
    private static final ArrayDeque<Integer> FREE_RENDERBUFFERS = new ArrayDeque<>();
    private static int nextRenderbuffer = 1;
    static GlTexture renderbuffer;

    /** Bumped whenever a texture gets new storage, because framebuffers cache size and formats. */
    static int storageVersion;

    private static float zoomX = 1f, zoomY = 1f;
    /** Current raster position in window coordinates. */
    static float rasterX, rasterY, rasterZ;
    static boolean rasterValid = true;

    private static final int[] CLEAR = new int[4];

    private GlFramebuffers() {
    }

    /** Attachment formats of {@link GlFramebuffer#formatId}. */
    public static Formats formats(int id) {
        return FORMATS.get(id);
    }

    /** (Re)creates the images behind framebuffer 0. */
    public static void resizeDefault(int width, int height) {
        width = Math.max(1, width);
        height = Math.max(1, height);
        GlFramebuffer framebuffer = GlState.defaultFramebuffer;
        if (framebuffer.color[0] == null) {
            framebuffer.color[0] = new GlTexture(0);
            framebuffer.depth = framebuffer.stencil = new GlTexture(0);
            framebuffer.color[0].target = framebuffer.depth.target = GL30C.GL_RENDERBUFFER;
        } else if (framebuffer.color[0].width == width && framebuffer.color[0].height == height) {
            return;
        }
        GlTextures.storage(framebuffer.color[0], GL11C.GL_RGBA8, width, height, 1, 1);
        GlTextures.storage(framebuffer.depth, GL30C.GL_DEPTH24_STENCIL8, width, height, 1, 1);
        changed(framebuffer);
        update(framebuffer);
    }

    /** Texture that draw buffer {@code output} renders to, or null. */
    static GlTexture colorAttachment(GlFramebuffer framebuffer, int output) {
        int attachment = output < framebuffer.drawBufferCount ? framebuffer.drawBuffers[output] : -1;
        return attachment < 0 ? null : usable(framebuffer.color[attachment], PixelFormats.COLOR, framebuffer.colorLevel[attachment], framebuffer.colorLayer[attachment]);
    }

    static GlTexture depthAttachment(GlFramebuffer framebuffer) {
        return usable(framebuffer.depth, PixelFormats.DEPTH, framebuffer.depthLevel, framebuffer.depthLayer);
    }

    /** Vulkan needs depth and stencil in one image. */
    static GlTexture stencilAttachment(GlFramebuffer framebuffer) {
        GlTexture stencil = usable(framebuffer.stencil, PixelFormats.STENCIL, framebuffer.depthLevel, framebuffer.depthLayer);
        GlTexture depth = depthAttachment(framebuffer);
        return depth == null || depth == stencil ? stencil : null;
    }

    private static GlTexture usable(GlTexture texture, int plane, int level, int layer) {
        return texture != null && texture.image != 0 && level < texture.levels && layer < Math.max(texture.layers, texture.depth) && (texture.format.planes() & plane) != 0 && GlTextures.attachable(texture) ? texture : null;
    }

    /** Recomputes size and format id when attachments or their storage changed. */
    static void update(GlFramebuffer framebuffer) {
        if (!framebuffer.dirty && framebuffer.storageVersion == storageVersion) return;
        framebuffer.dirty = false;
        framebuffer.storageVersion = storageVersion;
        int[] formats = new int[GlFramebuffer.MAX_COLOR];
        int count = 0;
        framebuffer.width = framebuffer.height = Integer.MAX_VALUE;
        for (int i = 0; i < GlFramebuffer.MAX_COLOR; i++) {
            GlTexture texture = colorAttachment(framebuffer, i);
            if (texture != null) {
                formats[i] = texture.vkFormat;
                count = i + 1;
            }
            shrink(framebuffer, usable(framebuffer.color[i], PixelFormats.COLOR, framebuffer.colorLevel[i], framebuffer.colorLayer[i]), framebuffer.colorLevel[i]);
        }
        GlTexture depth = depthAttachment(framebuffer), stencil = stencilAttachment(framebuffer);
        shrink(framebuffer, depth, framebuffer.depthLevel);
        shrink(framebuffer, stencil, framebuffer.depthLevel);
        if (framebuffer.width == Integer.MAX_VALUE) framebuffer.width = framebuffer.height = 1;
        framebuffer.formatId = intern(Arrays.copyOf(formats, count), depth == null ? 0 : depth.vkFormat, stencil == null ? 0 : stencil.vkFormat);
    }

    private static void shrink(GlFramebuffer framebuffer, GlTexture texture, int level) {
        if (texture == null) return;
        framebuffer.width = Math.min(framebuffer.width, Math.max(1, texture.width >> level));
        framebuffer.height = Math.min(framebuffer.height, Math.max(1, texture.height >> level));
    }

    static int intern(int[] color, int depth, int stencil) {
        for (int i = 0; i < FORMATS.size(); i++) {
            Formats known = FORMATS.get(i);
            if (known.depth == depth && known.stencil == stencil && Arrays.equals(known.color, color)) return i;
        }
        FORMATS.add(new Formats(color, depth, stencil));
        return FORMATS.size() - 1;
    }

    private static void changed(GlFramebuffer framebuffer) {
        framebuffer.dirty = true;
        framebuffer.version++;
        if (framebuffer == GlState.drawFramebuffer) GlState.dirty |= Dirty.FRAMEBUFFER | Dirty.VIEWPORT | Dirty.SCISSOR;
    }

    private static void error(int code) {
        if (GlState.error == 0) GlState.error = code;
    }

    private static GlFramebuffer framebuffer(int name) {
        return name == 0 ? GlState.defaultFramebuffer : name > 0 && name < framebuffers.length ? framebuffers[name] : null;
    }

    private static GlFramebuffer createFramebuffer(int name) {
        GlFramebuffer known = framebuffer(name);
        if (known != null) return known;
        if (name >= framebuffers.length) framebuffers = Arrays.copyOf(framebuffers, Math.max(name + 1, framebuffers.length * 2));
        if (name >= nextFramebuffer) nextFramebuffer = name + 1;
        return framebuffers[name] = new GlFramebuffer(name);
    }

    public static void nglGenFramebuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            Integer reused = FREE_FRAMEBUFFERS.poll();
            memPutInt(names + i * 4L, reused != null ? reused : nextFramebuffer++);
        }
    }

    public static void nglCreateFramebuffers(int count, long names) {
        nglGenFramebuffers(count, names);
        for (int i = 0; i < count; i++) createFramebuffer(memGetInt(names + i * 4L));
    }

    public static void nglDeleteFramebuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            GlFramebuffer framebuffer = name == 0 ? null : framebuffer(name);
            if (framebuffer == null) continue;
            if (GlState.drawFramebuffer == framebuffer) glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, 0);
            if (GlState.readFramebuffer == framebuffer) GlState.readFramebuffer = GlState.defaultFramebuffer;
            framebuffers[name] = null;
            FREE_FRAMEBUFFERS.add(name);
        }
    }

    public static boolean glIsFramebuffer(int name) {
        return name != 0 && framebuffer(name) != null;
    }

    public static void glBindFramebuffer(int target, int name) {
        if (GlLists.recording && GlLists.add(() -> glBindFramebuffer(target, name))) return;
        if (name < 0) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlFramebuffer framebuffer = createFramebuffer(name);
        if (target != GL30C.GL_DRAW_FRAMEBUFFER) GlState.readFramebuffer = framebuffer;
        if (target != GL30C.GL_READ_FRAMEBUFFER && GlState.drawFramebuffer != framebuffer) {
            GlState.drawFramebuffer = framebuffer;
            GlState.dirty |= Dirty.FRAMEBUFFER | Dirty.VIEWPORT | Dirty.SCISSOR;
        }
    }

    private static GlFramebuffer bound(int target) {
        return target == GL30C.GL_READ_FRAMEBUFFER ? GlState.readFramebuffer : GlState.drawFramebuffer;
    }

    public static int glCheckFramebufferStatus(int target) {
        return status(bound(target));
    }

    public static int glCheckNamedFramebufferStatus(int name, int target) {
        return status(framebuffer(name));
    }

    private static int status(GlFramebuffer framebuffer) {
        if (framebuffer == null || framebuffer.name == 0) return GL30C.GL_FRAMEBUFFER_COMPLETE;
        boolean any = false;
        for (int i = 0; i < GlFramebuffer.MAX_COLOR; i++) {
            if (framebuffer.color[i] == null) continue;
            if (usable(framebuffer.color[i], PixelFormats.COLOR, framebuffer.colorLevel[i], framebuffer.colorLayer[i]) == null) return GL30C.GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT;
            any = true;
        }
        if (framebuffer.depth != null) {
            if (usable(framebuffer.depth, PixelFormats.DEPTH, framebuffer.depthLevel, framebuffer.depthLayer) == null) return GL30C.GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT;
            any = true;
        }
        if (framebuffer.stencil != null) {
            if (usable(framebuffer.stencil, PixelFormats.STENCIL, framebuffer.depthLevel, framebuffer.depthLayer) == null) return GL30C.GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT;
            if (stencilAttachment(framebuffer) == null) return GL30C.GL_FRAMEBUFFER_UNSUPPORTED;
            any = true;
        }
        return any ? GL30C.GL_FRAMEBUFFER_COMPLETE : GL30C.GL_FRAMEBUFFER_INCOMPLETE_MISSING_ATTACHMENT;
    }

    private static void attach(GlFramebuffer framebuffer, int attachment, GlTexture texture, int level, int layer) {
        if (framebuffer == null || framebuffer.name == 0) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        int color = attachment - GL30C.GL_COLOR_ATTACHMENT0;
        if (color >= 0 && color < GlFramebuffer.MAX_COLOR) {
            if (framebuffer.color[color] == texture && framebuffer.colorLevel[color] == level && framebuffer.colorLayer[color] == layer) return;
            if (texture != null) texture.attached = true;
            framebuffer.color[color] = texture;
            framebuffer.colorLevel[color] = level;
            framebuffer.colorLayer[color] = layer;
        } else {
            boolean depth = attachment != GL30C.GL_STENCIL_ATTACHMENT, stencil = attachment != GL30C.GL_DEPTH_ATTACHMENT;
            if (attachment != GL30C.GL_DEPTH_STENCIL_ATTACHMENT && depth && stencil) {
                error(GL11C.GL_INVALID_ENUM);
                return;
            }
            if ((!depth || framebuffer.depth == texture) && (!stencil || framebuffer.stencil == texture)
                    && framebuffer.depthLevel == level && framebuffer.depthLayer == layer)
                return;
            if (depth) framebuffer.depth = texture;
            if (stencil) framebuffer.stencil = texture;
            if (texture != null) {
                texture.attached = true;
                framebuffer.depthLevel = level;
                framebuffer.depthLayer = layer;
            }
        }
        changed(framebuffer);
    }

    /** Drops the texture from the bound framebuffers, as glDeleteTextures does. */
    static void detach(GlTexture texture) {
        detach(GlState.drawFramebuffer, texture);
        if (GlState.readFramebuffer != GlState.drawFramebuffer) detach(GlState.readFramebuffer, texture);
    }

    private static void detach(GlFramebuffer framebuffer, GlTexture texture) {
        boolean found = false;
        for (int i = 0; i < GlFramebuffer.MAX_COLOR; i++) {
            if (framebuffer.color[i] != texture) continue;
            framebuffer.color[i] = null;
            found = true;
        }
        if (framebuffer.depth == texture) {
            framebuffer.depth = null;
            found = true;
        }
        if (framebuffer.stencil == texture) {
            framebuffer.stencil = null;
            found = true;
        }
        if (found) changed(framebuffer);
    }

    private static int face(int target) {
        int face = target - GL13C.GL_TEXTURE_CUBE_MAP_POSITIVE_X;
        return face >= 0 && face < 6 ? face : 0;
    }

    public static void glFramebufferTexture1D(int target, int attachment, int textureTarget, int texture, int level) {
        glFramebufferTexture2D(target, attachment, textureTarget, texture, level);
    }

    public static void glFramebufferTexture2D(int target, int attachment, int textureTarget, int texture, int level) {
        attach(bound(target), attachment, GlTextures.get(texture), level, face(textureTarget));
    }

    public static void glFramebufferTexture3D(int target, int attachment, int textureTarget, int texture, int level, int layer) {
        attach(bound(target), attachment, GlTextures.get(texture), level, layer);
    }

    public static void glFramebufferTextureLayer(int target, int attachment, int texture, int level, int layer) {
        attach(bound(target), attachment, GlTextures.get(texture), level, layer);
    }

    // shortcut: layered attachments render to layer 0 only, set layerCount in Passes when a geometry shader mod needs gl_Layer
    public static void glFramebufferTexture(int target, int attachment, int texture, int level) {
        attach(bound(target), attachment, GlTextures.get(texture), level, 0);
    }

    public static void glFramebufferTextureFaceARB(int target, int attachment, int texture, int level, int face) {
        attach(bound(target), attachment, GlTextures.get(texture), level, face(face));
    }

    public static void glNamedFramebufferTexture(int framebuffer, int attachment, int texture, int level) {
        attach(framebuffer(framebuffer), attachment, GlTextures.get(texture), level, 0);
    }

    public static void glNamedFramebufferTextureLayer(int framebuffer, int attachment, int texture, int level, int layer) {
        attach(framebuffer(framebuffer), attachment, GlTextures.get(texture), level, layer);
    }

    public static void glFramebufferRenderbuffer(int target, int attachment, int renderbufferTarget, int renderbuffer) {
        attach(bound(target), attachment, renderbuffer(renderbuffer), 0, 0);
    }

    public static void glNamedFramebufferRenderbuffer(int framebuffer, int attachment, int renderbufferTarget, int renderbuffer) {
        attach(framebuffer(framebuffer), attachment, renderbuffer(renderbuffer), 0, 0);
    }

    public static void glFramebufferParameteri(int target, int name, int value) {
    }

    public static void glNamedFramebufferParameteri(int framebuffer, int name, int value) {
    }

    public static void nglGetFramebufferParameteriv(int target, int name, long out) {
        memPutInt(out, 0);
    }

    public static void nglGetNamedFramebufferParameteriv(int framebuffer, int name, long out) {
        memPutInt(out, 0);
    }

    private static int output(int buffer) {
        int attachment = buffer - GL30C.GL_COLOR_ATTACHMENT0;
        if (attachment >= 0 && attachment < GlFramebuffer.MAX_COLOR) return attachment;
        return buffer == GL11C.GL_NONE ? -1 : 0;
    }

    private static void drawBuffer(GlFramebuffer framebuffer, int buffer) {
        int output = output(buffer);
        if (framebuffer.drawBufferCount == 1 && framebuffer.drawBuffers[0] == output) return;
        Arrays.fill(framebuffer.drawBuffers, -1);
        framebuffer.drawBuffers[0] = output;
        framebuffer.drawBufferCount = 1;
        changed(framebuffer);
    }

    private static void drawBuffers(GlFramebuffer framebuffer, int count, long buffers) {
        if (count < 0 || count > GlFramebuffer.MAX_COLOR) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        boolean same = framebuffer.drawBufferCount == count;
        for (int i = 0; i < GlFramebuffer.MAX_COLOR; i++) {
            int output = i < count ? output(memGetInt(buffers + i * 4L)) : -1;
            same &= framebuffer.drawBuffers[i] == output;
            framebuffer.drawBuffers[i] = output;
        }
        framebuffer.drawBufferCount = count;
        if (!same) changed(framebuffer);
    }

    public static void glDrawBuffer(int buffer) {
        if (GlLists.recording && GlLists.add(() -> glDrawBuffer(buffer))) return;
        drawBuffer(GlState.drawFramebuffer, buffer);
    }

    public static void nglDrawBuffers(int count, long buffers) {
        drawBuffers(GlState.drawFramebuffer, count, buffers);
    }

    public static void glReadBuffer(int buffer) {
        if (GlLists.recording && GlLists.add(() -> glReadBuffer(buffer))) return;
        GlState.readFramebuffer.readBuffer = output(buffer);
    }

    public static void glNamedFramebufferDrawBuffer(int framebuffer, int buffer) {
        if (framebuffer(framebuffer) != null) drawBuffer(framebuffer(framebuffer), buffer);
    }

    public static void nglNamedFramebufferDrawBuffers(int framebuffer, int count, long buffers) {
        if (framebuffer(framebuffer) != null) drawBuffers(framebuffer(framebuffer), count, buffers);
    }

    public static void glNamedFramebufferReadBuffer(int framebuffer, int buffer) {
        if (framebuffer(framebuffer) != null) framebuffer(framebuffer).readBuffer = output(buffer);
    }

    public static void nglGetFramebufferAttachmentParameteriv(int target, int attachment, int name, long out) {
        attachmentParameter(bound(target), attachment, name, out);
    }

    public static void nglGetNamedFramebufferAttachmentParameteriv(int framebuffer, int attachment, int name, long out) {
        attachmentParameter(framebuffer(framebuffer), attachment, name, out);
    }

    private static void attachmentParameter(GlFramebuffer framebuffer, int attachment, int name, long out) {
        if (framebuffer == null) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        int color = framebuffer.name == 0 && attachment >= GL11C.GL_FRONT_LEFT && attachment <= GL11C.GL_BACK ? 0 : attachment - GL30C.GL_COLOR_ATTACHMENT0;
        boolean isColor = color >= 0 && color < GlFramebuffer.MAX_COLOR;
        GlTexture texture = isColor ? framebuffer.color[color]
                : attachment == GL30C.GL_STENCIL_ATTACHMENT || attachment == GL11C.GL_STENCIL ? framebuffer.stencil : framebuffer.depth;
        int level = isColor ? framebuffer.colorLevel[color] : framebuffer.depthLevel;
        int layer = isColor ? framebuffer.colorLayer[color] : framebuffer.depthLayer;
        PixelFormats.Format format = texture == null ? null : texture.format;
        memPutInt(out, switch (name) {
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE -> texture == null ? GL11C.GL_NONE : framebuffer.name == 0 ? GL30C.GL_FRAMEBUFFER_DEFAULT
                    : texture.target == GL30C.GL_RENDERBUFFER ? GL30C.GL_RENDERBUFFER : GL11C.GL_TEXTURE;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME -> texture == null ? 0 : texture.name;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL -> level;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_CUBE_MAP_FACE ->
                texture != null && texture.target == GL13C.GL_TEXTURE_CUBE_MAP ? GL13C.GL_TEXTURE_CUBE_MAP_POSITIVE_X + layer : 0;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LAYER -> layer;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING -> format != null && format.view() != format.vk() ? GL21C.GL_SRGB : GL11C.GL_LINEAR;
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE -> format == null ? GL11C.GL_NONE : GlTextures.componentType(format);
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_RED_SIZE -> format == null ? 0 : format.red();
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_GREEN_SIZE -> format == null ? 0 : format.green();
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_BLUE_SIZE -> format == null ? 0 : format.blue();
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE -> format == null ? 0 : format.alpha();
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE -> format == null ? 0 : format.depthBits();
            case GL30C.GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE -> format == null ? 0 : format.stencilBits();
            default -> {
                error(GL11C.GL_INVALID_ENUM);
                yield 0;
            }
        });
    }

    public static void nglInvalidateFramebuffer(int target, int count, long attachments) {
    }

    public static void nglInvalidateSubFramebuffer(int target, int count, long attachments, int x, int y, int width, int height) {
    }

    public static void nglInvalidateNamedFramebufferData(int framebuffer, int count, long attachments) {
    }

    public static void nglInvalidateNamedFramebufferSubData(int framebuffer, int count, long attachments, int x, int y, int width, int height) {
    }

    public static void glTextureBarrier() {
        Passes.textureBarrier();
    }

    static GlTexture renderbuffer(int name) {
        return name > 0 && name < renderbuffers.length ? renderbuffers[name] : null;
    }

    private static GlTexture createRenderbuffer(int name) {
        if (name == 0) return null;
        if (name >= renderbuffers.length) renderbuffers = Arrays.copyOf(renderbuffers, Math.max(name + 1, renderbuffers.length * 2));
        if (name >= nextRenderbuffer) nextRenderbuffer = name + 1;
        if (renderbuffers[name] == null) {
            renderbuffers[name] = new GlTexture(name);
            renderbuffers[name].target = GL30C.GL_RENDERBUFFER;
        }
        return renderbuffers[name];
    }

    public static void nglGenRenderbuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            Integer reused = FREE_RENDERBUFFERS.poll();
            memPutInt(names + i * 4L, reused != null ? reused : nextRenderbuffer++);
        }
    }

    public static void nglCreateRenderbuffers(int count, long names) {
        nglGenRenderbuffers(count, names);
        for (int i = 0; i < count; i++) createRenderbuffer(memGetInt(names + i * 4L));
    }

    public static void nglDeleteRenderbuffers(int count, long names) {
        for (int i = 0; i < count; i++) {
            int name = memGetInt(names + i * 4L);
            GlTexture texture = renderbuffer(name);
            if (texture == null) continue;
            if (renderbuffer == texture) renderbuffer = null;
            detach(texture);
            GlTextures.release(texture);
            renderbuffers[name] = null;
            FREE_RENDERBUFFERS.add(name);
        }
    }

    public static boolean glIsRenderbuffer(int name) {
        return renderbuffer(name) != null;
    }

    public static void glBindRenderbuffer(int target, int name) {
        renderbuffer = createRenderbuffer(name);
    }

    public static void glRenderbufferStorage(int target, int internalFormat, int width, int height) {
        renderbufferStorage(renderbuffer, internalFormat, width, height);
    }

    // shortcut: multisampled storage has one sample, add real MSAA images when a mod depends on antialiased framebuffers
    public static void glRenderbufferStorageMultisample(int target, int samples, int internalFormat, int width, int height) {
        renderbufferStorage(renderbuffer, internalFormat, width, height);
    }

    public static void glNamedRenderbufferStorage(int name, int internalFormat, int width, int height) {
        renderbufferStorage(renderbuffer(name), internalFormat, width, height);
    }

    public static void glNamedRenderbufferStorageMultisample(int name, int samples, int internalFormat, int width, int height) {
        renderbufferStorage(renderbuffer(name), internalFormat, width, height);
    }

    private static void renderbufferStorage(GlTexture texture, int internalFormat, int width, int height) {
        PixelFormats.Format format = PixelFormats.of(internalFormat);
        if (texture == null || format == null || width < 0 || height < 0 || width > Vk.maxTextureSize || height > Vk.maxTextureSize) {
            error(texture == null ? GL11C.GL_INVALID_OPERATION : format == null ? GL11C.GL_INVALID_ENUM : GL11C.GL_INVALID_VALUE);
            return;
        }
        if (texture.image != 0 && texture.width == width && texture.height == height && texture.internalFormat == internalFormat) return;
        if (width == 0 || height == 0) GlTextures.release(texture);
        else GlTextures.storage(texture, internalFormat, width, height, 1, 1);
    }

    public static void nglGetRenderbufferParameteriv(int target, int name, long out) {
        renderbufferParameter(renderbuffer, name, out);
    }

    public static void nglGetNamedRenderbufferParameteriv(int renderbuffer, int name, long out) {
        renderbufferParameter(renderbuffer(renderbuffer), name, out);
    }

    private static void renderbufferParameter(GlTexture texture, int name, long out) {
        if (texture == null) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        PixelFormats.Format format = texture.format;
        memPutInt(out, switch (name) {
            case GL30C.GL_RENDERBUFFER_WIDTH -> texture.width;
            case GL30C.GL_RENDERBUFFER_HEIGHT -> texture.height;
            case GL30C.GL_RENDERBUFFER_INTERNAL_FORMAT -> format == null ? GL11C.GL_RGBA : format.internal();
            case GL30C.GL_RENDERBUFFER_RED_SIZE -> format == null ? 0 : format.red();
            case GL30C.GL_RENDERBUFFER_GREEN_SIZE -> format == null ? 0 : format.green();
            case GL30C.GL_RENDERBUFFER_BLUE_SIZE -> format == null ? 0 : format.blue();
            case GL30C.GL_RENDERBUFFER_ALPHA_SIZE -> format == null ? 0 : format.alpha();
            case GL30C.GL_RENDERBUFFER_DEPTH_SIZE -> format == null ? 0 : format.depthBits();
            case GL30C.GL_RENDERBUFFER_STENCIL_SIZE -> format == null ? 0 : format.stencilBits();
            default -> 0;
        });
    }

    public static void glClear(int mask) {
        if (GlLists.recording && GlLists.add(() -> glClear(mask))) return;
        for (int i = 0; i < 4; i++) CLEAR[i] = Float.floatToRawIntBits(GlState.clearColor[i]);
        Passes.clear((mask & GL11C.GL_COLOR_BUFFER_BIT) != 0 ? 255 : 0, (mask & GL11C.GL_DEPTH_BUFFER_BIT) != 0, (mask & GL11C.GL_STENCIL_BUFFER_BIT) != 0,
                CLEAR, GlState.clearDepth, GlState.clearStencil);
    }

    public static void nglClearBufferfv(int buffer, int index, long value) {
        clearBuffer(buffer, index, value);
    }

    public static void nglClearBufferiv(int buffer, int index, long value) {
        clearBuffer(buffer, index, value);
    }

    public static void nglClearBufferuiv(int buffer, int index, long value) {
        clearBuffer(buffer, index, value);
    }

    private static void clearBuffer(int buffer, int index, long value) {
        switch (buffer) {
            case GL11C.GL_COLOR -> {
                for (int i = 0; i < 4; i++) CLEAR[i] = memGetInt(value + i * 4L);
                Passes.clear(1 << index, false, false, CLEAR, 0f, 0);
            }
            case GL11C.GL_DEPTH -> Passes.clear(0, true, false, CLEAR, Math.clamp(memGetFloat(value), 0f, 1f), 0);
            case GL11C.GL_STENCIL -> Passes.clear(0, false, true, CLEAR, 0f, memGetInt(value));
            default -> error(GL11C.GL_INVALID_ENUM);
        }
    }

    public static void glClearBufferfi(int buffer, int index, float depth, int stencil) {
        Passes.clear(0, true, true, CLEAR, Math.clamp(depth, 0f, 1f), stencil);
    }

    public static void nglClearNamedFramebufferfv(int framebuffer, int buffer, int index, long value) {
        on(framebuffer, () -> clearBuffer(buffer, index, value));
    }

    public static void nglClearNamedFramebufferiv(int framebuffer, int buffer, int index, long value) {
        on(framebuffer, () -> clearBuffer(buffer, index, value));
    }

    public static void nglClearNamedFramebufferuiv(int framebuffer, int buffer, int index, long value) {
        on(framebuffer, () -> clearBuffer(buffer, index, value));
    }

    public static void glClearNamedFramebufferfi(int framebuffer, int buffer, int index, float depth, int stencil) {
        on(framebuffer, () -> glClearBufferfi(buffer, index, depth, stencil));
    }

    private static void on(int name, Runnable action) {
        GlFramebuffer before = GlState.drawFramebuffer;
        GlFramebuffer framebuffer = framebuffer(name);
        if (framebuffer == null) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        GlState.drawFramebuffer = framebuffer;
        action.run();
        GlState.drawFramebuffer = before;
        GlState.dirty |= Dirty.FRAMEBUFFER | Dirty.VIEWPORT | Dirty.SCISSOR;
    }

    static GlTexture readColor(GlFramebuffer framebuffer) {
        return framebuffer.readBuffer < 0 ? null : usable(framebuffer.color[framebuffer.readBuffer], PixelFormats.COLOR, framebuffer.colorLevel[framebuffer.readBuffer], framebuffer.colorLayer[framebuffer.readBuffer]);
    }

    public static void glBlitFramebuffer(int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        blit(GlState.readFramebuffer, GlState.drawFramebuffer, sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
    }

    public static void glBlitNamedFramebuffer(int read, int draw, int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        if (framebuffer(read) == null || framebuffer(draw) == null) error(GL11C.GL_INVALID_OPERATION);
        else blit(framebuffer(read), framebuffer(draw), sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
    }

    private static void blit(GlFramebuffer read, GlFramebuffer draw, int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        int planes = (mask & GL11C.GL_DEPTH_BUFFER_BIT) != 0 ? PixelFormats.DEPTH : 0;
        if ((mask & GL11C.GL_STENCIL_BUFFER_BIT) != 0) planes |= PixelFormats.STENCIL;
        if (planes != 0 && filter == GL11C.GL_LINEAR) {
            error(GL11C.GL_INVALID_OPERATION);
            return;
        }
        update(read);
        update(draw);
        GlTexture source = readColor(read);
        if ((mask & GL11C.GL_COLOR_BUFFER_BIT) != 0 && source != null) {
            for (int i = 0; i < draw.drawBufferCount; i++) {
                GlTexture target = colorAttachment(draw, i);
                if (target == null) continue;
                int at = draw.drawBuffers[i];
                PixelTransfer.blit(source, read.colorLevel[read.readBuffer], read.colorLayer[read.readBuffer], target, draw.colorLevel[at], draw.colorLayer[at],
                        sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, PixelFormats.COLOR, filter == GL11C.GL_LINEAR, true);
            }
        }
        if ((planes & PixelFormats.DEPTH) != 0 && (depthAttachment(read) == null || depthAttachment(draw) == null)) planes &= ~PixelFormats.DEPTH;
        if ((planes & PixelFormats.STENCIL) != 0 && (stencilAttachment(read) == null || stencilAttachment(draw) == null)) planes &= ~PixelFormats.STENCIL;
        if (planes == 0) return;
        GlTexture from = (planes & PixelFormats.DEPTH) != 0 ? depthAttachment(read) : stencilAttachment(read);
        GlTexture to = (planes & PixelFormats.DEPTH) != 0 ? depthAttachment(draw) : stencilAttachment(draw);
        PixelTransfer.blit(from, read.depthLevel, read.depthLayer, to, draw.depthLevel, draw.depthLayer, sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, planes, false, true);
    }

    public static void nglReadPixels(int x, int y, int width, int height, int format, int type, long pixels) {
        nglReadnPixels(x, y, width, height, format, type, Integer.MAX_VALUE, pixels);
    }

    public static void nglReadnPixels(int x, int y, int width, int height, int format, int type, int size, long pixels) {
        if (width < 0 || height < 0) {
            error(GL11C.GL_INVALID_VALUE);
            return;
        }
        GlFramebuffer framebuffer = GlState.readFramebuffer;
        boolean depth = format == GL11C.GL_DEPTH_COMPONENT || format == GL30C.GL_DEPTH_STENCIL;
        boolean stencil = format == GL11C.GL_STENCIL_INDEX;
        GlTexture source = depth ? depthAttachment(framebuffer) : stencil ? stencilAttachment(framebuffer) : readColor(framebuffer);
        if (source == null) {
            error(depth || stencil || framebuffer.readBuffer < 0 ? GL11C.GL_INVALID_OPERATION : GL30C.GL_INVALID_FRAMEBUFFER_OPERATION);
            return;
        }
        int level = depth || stencil ? framebuffer.depthLevel : framebuffer.colorLevel[framebuffer.readBuffer];
        int layer = depth || stencil ? framebuffer.depthLayer : framebuffer.colorLayer[framebuffer.readBuffer];
        PixelTransfer.download(source, level, x, y, layer, width, height, 1, format, type, pixels);
    }

    public static void glPixelZoom(float x, float y) {
        if (GlLists.recording && GlLists.add(() -> glPixelZoom(x, y))) return;
        zoomX = x;
        zoomY = y;
    }

    // shortcut: pixel rectangles are blitted, so blending, depth test and texturing do not apply; draw a textured quad if a mod needs them
    public static void glCopyPixels(int x, int y, int width, int height, int type) {
        if (GlLists.recording && GlLists.add(() -> glCopyPixels(x, y, width, height, type))) return;
        if (!rasterValid) return;
        int mask = switch (type) {
            case GL11C.GL_DEPTH -> GL11C.GL_DEPTH_BUFFER_BIT;
            case GL11C.GL_STENCIL -> GL11C.GL_STENCIL_BUFFER_BIT;
            case GL30C.GL_DEPTH_STENCIL -> GL11C.GL_DEPTH_BUFFER_BIT | GL11C.GL_STENCIL_BUFFER_BIT;
            default -> GL11C.GL_COLOR_BUFFER_BIT;
        };
        int left = Math.round(rasterX), bottom = Math.round(rasterY);
        glBlitFramebuffer(x, y, x + width, y + height, left, bottom, left + Math.round(width * zoomX), bottom + Math.round(height * zoomY), mask, GL11C.GL_NEAREST);
    }

    public static void nglDrawPixels(int width, int height, int format, int type, long pixels) {
        if (!rasterValid || width <= 0 || height <= 0) return;
        boolean depth = format == GL11C.GL_DEPTH_COMPONENT || format == GL30C.GL_DEPTH_STENCIL, stencil = format == GL11C.GL_STENCIL_INDEX;
        GlFramebuffer framebuffer = GlState.drawFramebuffer;
        update(framebuffer);
        GlTexture target = depth ? depthAttachment(framebuffer) : stencil ? stencilAttachment(framebuffer) : colorAttachment(framebuffer, 0);
        if (target == null) return;
        GlTexture image = new GlTexture(0);
        image.target = GL11C.GL_TEXTURE_2D;
        GlTextures.storage(image, target.internalFormat, width, height, 1, 1);
        PixelTransfer.upload(image, 0, 0, 0, 0, width, height, 1, format, type, pixels);
        int at = framebuffer.drawBuffers[0];
        int planes = !depth && !stencil ? PixelFormats.COLOR : stencil ? PixelFormats.STENCIL : format == GL30C.GL_DEPTH_STENCIL ? target.format.planes() : PixelFormats.DEPTH;
        int left = Math.round(rasterX), bottom = Math.round(rasterY);
        PixelTransfer.blit(image, 0, 0, target, planes == PixelFormats.COLOR ? framebuffer.colorLevel[at] : framebuffer.depthLevel,
                planes == PixelFormats.COLOR ? framebuffer.colorLayer[at] : framebuffer.depthLayer,
                0, 0, width, height, left, bottom, left + Math.round(width * zoomX), bottom + Math.round(height * zoomY), planes, false, true);
        GlTextures.release(image);
    }

    // shortcut: bitmaps are filled run by run without blending or scissor, use a texture if a mod draws text this way
    public static void nglBitmap(int width, int height, float originX, float originY, float moveX, float moveY, long bitmap) {
        if (rasterValid && bitmap != 0 && GlState.pixelUnpackBuffer == null) {
            int[] store = PixelTransfer.STORE;
            int[] color = {Float.floatToRawIntBits(GlState.colorR), Float.floatToRawIntBits(GlState.colorG), Float.floatToRawIntBits(GlState.colorB), Float.floatToRawIntBits(GlState.colorA)};
            int alignment = store[PixelTransfer.ALIGNMENT], length = store[PixelTransfer.ROW_LENGTH] > 0 ? store[PixelTransfer.ROW_LENGTH] : width;
            int stride = (length + 7) / 8 + alignment - 1 & -alignment, skip = store[PixelTransfer.SKIP_PIXELS], flip = store[PixelTransfer.LSB_FIRST] != 0 ? 0 : 7;
            int left = (int) Math.floor(rasterX - originX), bottom = (int) Math.floor(rasterY - originY);
            for (int y = 0; y < height; y++) {
                long row = bitmap + (long) (y + store[PixelTransfer.SKIP_ROWS]) * stride;
                for (int x = 0, start = -1; x <= width; x++) {
                    int bit = x + skip;
                    boolean set = x < width && (memGetByte(row + (bit >> 3)) >> ((bit & 7) ^ flip) & 1) != 0;
                    if (set && start < 0) start = x;
                    if (set || start < 0) continue;
                    Passes.fill(left + start, bottom + y, x - start, color);
                    start = -1;
                }
            }
        }
        rasterX += moveX;
        rasterY += moveY;
    }

    private static void rasterPos(float x, float y, float z, float w) {
        if (GlLists.recording && GlLists.add(() -> rasterPos(x, y, z, w))) return;
        float[] m = Matrices.modelview, p = Matrices.projection;
        float ex = m[0] * x + m[4] * y + m[8] * z + m[12] * w, ey = m[1] * x + m[5] * y + m[9] * z + m[13] * w;
        float ez = m[2] * x + m[6] * y + m[10] * z + m[14] * w, ew = m[3] * x + m[7] * y + m[11] * z + m[15] * w;
        float cx = p[0] * ex + p[4] * ey + p[8] * ez + p[12] * ew, cy = p[1] * ex + p[5] * ey + p[9] * ez + p[13] * ew;
        float cz = p[2] * ex + p[6] * ey + p[10] * ez + p[14] * ew, cw = p[3] * ex + p[7] * ey + p[11] * ez + p[15] * ew;
        rasterValid = cw > 0f && Math.abs(cx) <= cw && Math.abs(cy) <= cw && Math.abs(cz) <= cw;
        if (!rasterValid) return;
        rasterX = GlState.viewportX + (cx / cw + 1f) * 0.5f * GlState.viewportWidth;
        rasterY = GlState.viewportY + (cy / cw + 1f) * 0.5f * GlState.viewportHeight;
        rasterZ = GlState.depthNear + (cz / cw + 1f) * 0.5f * (GlState.depthFar - GlState.depthNear);
    }

    private static void windowPos(float x, float y, float z) {
        if (GlLists.recording && GlLists.add(() -> windowPos(x, y, z))) return;
        rasterValid = true;
        rasterX = x;
        rasterY = y;
        rasterZ = GlState.depthNear + Math.clamp(z, 0f, 1f) * (GlState.depthFar - GlState.depthNear);
    }

    public static void glRasterPos2i(int x, int y) {
        rasterPos(x, y, 0f, 1f);
    }

    public static void nglRasterPos2iv(long v) {
        rasterPos(memGetInt(v), memGetInt(v + 4), 0f, 1f);
    }

    public static void glRasterPos2s(short x, short y) {
        rasterPos(x, y, 0f, 1f);
    }

    public static void nglRasterPos2sv(long v) {
        rasterPos(memGetShort(v), memGetShort(v + 2), 0f, 1f);
    }

    public static void glRasterPos2f(float x, float y) {
        rasterPos(x, y, 0f, 1f);
    }

    public static void nglRasterPos2fv(long v) {
        rasterPos(memGetFloat(v), memGetFloat(v + 4), 0f, 1f);
    }

    public static void glRasterPos2d(double x, double y) {
        rasterPos((float) x, (float) y, 0f, 1f);
    }

    public static void nglRasterPos2dv(long v) {
        rasterPos((float) memGetDouble(v), (float) memGetDouble(v + 8), 0f, 1f);
    }

    public static void glRasterPos3i(int x, int y, int z) {
        rasterPos(x, y, z, 1f);
    }

    public static void nglRasterPos3iv(long v) {
        rasterPos(memGetInt(v), memGetInt(v + 4), memGetInt(v + 8), 1f);
    }

    public static void glRasterPos3s(short x, short y, short z) {
        rasterPos(x, y, z, 1f);
    }

    public static void nglRasterPos3sv(long v) {
        rasterPos(memGetShort(v), memGetShort(v + 2), memGetShort(v + 4), 1f);
    }

    public static void glRasterPos3f(float x, float y, float z) {
        rasterPos(x, y, z, 1f);
    }

    public static void nglRasterPos3fv(long v) {
        rasterPos(memGetFloat(v), memGetFloat(v + 4), memGetFloat(v + 8), 1f);
    }

    public static void glRasterPos3d(double x, double y, double z) {
        rasterPos((float) x, (float) y, (float) z, 1f);
    }

    public static void nglRasterPos3dv(long v) {
        rasterPos((float) memGetDouble(v), (float) memGetDouble(v + 8), (float) memGetDouble(v + 16), 1f);
    }

    public static void glRasterPos4i(int x, int y, int z, int w) {
        rasterPos(x, y, z, w);
    }

    public static void nglRasterPos4iv(long v) {
        rasterPos(memGetInt(v), memGetInt(v + 4), memGetInt(v + 8), memGetInt(v + 12));
    }

    public static void glRasterPos4s(short x, short y, short z, short w) {
        rasterPos(x, y, z, w);
    }

    public static void nglRasterPos4sv(long v) {
        rasterPos(memGetShort(v), memGetShort(v + 2), memGetShort(v + 4), memGetShort(v + 6));
    }

    public static void glRasterPos4f(float x, float y, float z, float w) {
        rasterPos(x, y, z, w);
    }

    public static void nglRasterPos4fv(long v) {
        rasterPos(memGetFloat(v), memGetFloat(v + 4), memGetFloat(v + 8), memGetFloat(v + 12));
    }

    public static void glRasterPos4d(double x, double y, double z, double w) {
        rasterPos((float) x, (float) y, (float) z, (float) w);
    }

    public static void nglRasterPos4dv(long v) {
        rasterPos((float) memGetDouble(v), (float) memGetDouble(v + 8), (float) memGetDouble(v + 16), (float) memGetDouble(v + 24));
    }

    public static void glWindowPos2i(int x, int y) {
        windowPos(x, y, 0f);
    }

    public static void nglWindowPos2iv(long v) {
        windowPos(memGetInt(v), memGetInt(v + 4), 0f);
    }

    public static void glWindowPos2s(short x, short y) {
        windowPos(x, y, 0f);
    }

    public static void nglWindowPos2sv(long v) {
        windowPos(memGetShort(v), memGetShort(v + 2), 0f);
    }

    public static void glWindowPos2f(float x, float y) {
        windowPos(x, y, 0f);
    }

    public static void nglWindowPos2fv(long v) {
        windowPos(memGetFloat(v), memGetFloat(v + 4), 0f);
    }

    public static void glWindowPos2d(double x, double y) {
        windowPos((float) x, (float) y, 0f);
    }

    public static void nglWindowPos2dv(long v) {
        windowPos((float) memGetDouble(v), (float) memGetDouble(v + 8), 0f);
    }

    public static void glWindowPos3i(int x, int y, int z) {
        windowPos(x, y, z);
    }

    public static void nglWindowPos3iv(long v) {
        windowPos(memGetInt(v), memGetInt(v + 4), memGetInt(v + 8));
    }

    public static void glWindowPos3s(short x, short y, short z) {
        windowPos(x, y, z);
    }

    public static void nglWindowPos3sv(long v) {
        windowPos(memGetShort(v), memGetShort(v + 2), memGetShort(v + 4));
    }

    public static void glWindowPos3f(float x, float y, float z) {
        windowPos(x, y, z);
    }

    public static void nglWindowPos3fv(long v) {
        windowPos(memGetFloat(v), memGetFloat(v + 4), memGetFloat(v + 8));
    }

    public static void glWindowPos3d(double x, double y, double z) {
        windowPos((float) x, (float) y, (float) z);
    }

    public static void nglWindowPos3dv(long v) {
        windowPos((float) memGetDouble(v), (float) memGetDouble(v + 8), (float) memGetDouble(v + 16));
    }
}
