package net.nostalgica.reveritas.model;

import static org.taumc.celeritas.lwjgl.LWJGLServiceProvider.LWJGL;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.List;
import net.minecraft.client.model.ModelRenderer;
import org.embeddedt.embeddium.impl.render.ShaderModBridge;
import org.taumc.celeritas.core.VulkanLaunch;

final class VulkanParts {
    private static final int STRIDE = 32;
    private static final int CAPACITY = 256;
    private static final int DEPTH = 32;

    private static final MethodHandle DRAW = find();
    private static final long PARTS = DRAW == null ? 0 : LWJGL.nmemAlignedAlloc(32, (long) CAPACITY * STRIDE);

    private static int count;

    private VulkanParts() {
    }

    private static MethodHandle find() {
        if ("false".equals(System.getProperty("reveritas.vulkan.models")) || !VulkanLaunch.isActive() || !ModelBatch.isKnown()) return null;
        return VulkanLaunch.find("drawModel", MethodType.methodType(boolean.class, long.class, int.class));
    }

    static boolean isUsable() {
        return PARTS != 0;
    }

    static boolean render(ModelRenderer part, float scale) {
        if (ShaderModBridge.areShadersEnabled()) return false;
        count = 0;
        if (!add(part, scale, 0, -1)) return false;
        if (count == 0) return true;
        try {
            return (boolean) DRAW.invokeExact(PARTS, count);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean add(ModelRenderer part, float scale, int depth, int parent) {
        if (part.getClass() != ModelRenderer.class || depth == DEPTH || count == CAPACITY || EssentialParts.isBent(part)) return false;
        if (part.isHidden || !part.showModel) return true;
        int index = count++;
        long at = PARTS + (long) index * STRIDE;
        LWJGL.memPutInt(at, ((JoinedPart) part).reveritas$getList(scale));
        LWJGL.memPutInt(at + 4, parent);
        LWJGL.memPutFloat(at + 8, part.offsetX + part.rotationPointX * scale);
        LWJGL.memPutFloat(at + 12, part.offsetY + part.rotationPointY * scale);
        LWJGL.memPutFloat(at + 16, part.offsetZ + part.rotationPointZ * scale);
        LWJGL.memPutFloat(at + 20, part.rotateAngleX);
        LWJGL.memPutFloat(at + 24, part.rotateAngleY);
        LWJGL.memPutFloat(at + 28, part.rotateAngleZ);
        List<ModelRenderer> children = part.childModels;
        if (children == null) return true;
        for (int i = 0; i < children.size(); i++) {
            if (!add(children.get(i), scale, depth + 1, index)) return false;
        }
        return true;
    }
}
