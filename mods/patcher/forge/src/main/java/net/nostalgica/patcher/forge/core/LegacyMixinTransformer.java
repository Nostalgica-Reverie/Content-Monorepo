package net.nostalgica.patcher.forge.core;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Essential's Mixin rejects an {@code @Inject} in the middle of a constructor unless its {@code @At} is marked unsafe. */
public final class LegacyMixinTransformer implements IClassTransformer {
    private static final Set<String> MIXINS = new HashSet<>(Arrays.asList(
        "wily.legacy.mixin.client.GameSettingsMixin",
        "wily.legacy.mixin.client.ResourcePackRepositoryMixin",
        "com.sumirelabs.pulsar.mixin.MixinSPacketChunkData",
        "com.sumirelabs.pulsar.mixin.MixinTerrainBuilderPool"
    ));
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !MIXINS.contains(transformedName)) return bytes;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (method.visibleAnnotations == null) continue;
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (INJECT.equals(annotation.desc) && targetsConstructor(annotation)) allowUnsafe(annotation);
            }
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean targetsConstructor(AnnotationNode inject) {
        for (Object method : list(inject, "method")) {
            if (((String) method).startsWith("<init>")) return true;
        }
        return false;
    }

    private static void allowUnsafe(AnnotationNode inject) {
        for (Object value : list(inject, "at")) {
            AnnotationNode at = (AnnotationNode) value;
            if (at.values.contains("unsafe")) continue;
            at.values.add("unsafe");
            at.values.add(true);
        }
    }

    private static List<?> list(AnnotationNode annotation, String key) {
        return (List<?>) annotation.values.get(annotation.values.indexOf(key) + 1);
    }
}
