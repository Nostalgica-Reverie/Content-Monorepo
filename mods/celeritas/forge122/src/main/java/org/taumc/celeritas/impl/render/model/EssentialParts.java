package org.taumc.celeritas.impl.render.model;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.model.ModelRenderer;

final class EssentialParts {
    static final String MIXIN = "gg.essential.mixins.transformers.client.model.geom.Mixin_ExtraTransform_ModelPart";

    private static final MethodHandle EXTRA = find();

    private EssentialParts() {
    }

    static boolean isKnown() {
        return EXTRA != null;
    }

    static boolean isBent(ModelRenderer part) {
        if (EXTRA == null) return false;
        try {
            return (Object) EXTRA.invokeExact(part) != null;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static MethodHandle find() {
        try {
            Class<?> holder = Class.forName("gg.essential.mixins.ext.client.model.geom.ExtraTransformHolder");
            for (java.lang.reflect.Method method : holder.getMethods()) {
                if (!method.getName().equals("getExtra")) continue;
                return MethodHandles.publicLookup().unreflect(method).asType(MethodType.methodType(Object.class, ModelRenderer.class));
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return null;
    }
}
