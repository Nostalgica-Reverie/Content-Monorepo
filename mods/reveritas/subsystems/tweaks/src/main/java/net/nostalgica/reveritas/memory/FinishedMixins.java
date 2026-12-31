package net.nostalgica.reveritas.memory;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;
import org.objectweb.asm.tree.ClassNode;

final class FinishedMixins {
    private FinishedMixins() {
    }

    static void pack(Collection<?> classes, Map<String, Class<?>> loaded) throws ReflectiveOperationException {
        Class<?> type = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo");
        Class<?> mixinType = Class.forName("org.spongepowered.asm.mixin.transformer.MixinInfo");
        Field mixinField = Fields.find(type, "mixin"), name = Fields.find(type, "name");
        Field targets = Fields.find(mixinType, "targetClasses"), state = Fields.find(mixinType, "state");
        Field code = Fields.find(Class.forName("org.spongepowered.asm.mixin.transformer.MixinInfo$State"), "classNode");
        for (Object info : classes) {
            Object mixin = info == null ? null : mixinField.get(info);
            if (mixin == null || state.get(mixin) == null || !isFinished((Collection<?>) targets.get(mixin), name, loaded)) continue;
            ClassNode node = (ClassNode) code.get(state.get(mixin));
            if (node.methods instanceof PackedMethods) continue;
            PackedMethods packed = PackedMethods.pack(node);
            if (packed != null) node.methods = packed;
        }
    }

    private static boolean isFinished(Collection<?> targets, Field name, Map<String, Class<?>> loaded) throws IllegalAccessException {
        for (Object target : targets) {
            if (!loaded.containsKey(((String) name.get(target)).replace('/', '.'))) return false;
        }
        return !targets.isEmpty();
    }
}
