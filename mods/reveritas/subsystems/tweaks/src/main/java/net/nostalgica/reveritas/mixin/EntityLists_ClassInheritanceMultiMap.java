package net.nostalgica.reveritas.mixin;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.ClassInheritanceMultiMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A chunk has 16 of these lists and most never hold an entity, so the maps wait for the first one. */
@Mixin(ClassInheritanceMultiMap.class)
public abstract class EntityLists_ClassInheritanceMultiMap<T> {
    @Shadow
    @Final
    private static Set<Class<?>> ALL_KNOWN;
    @Shadow
    @Final
    @Mutable
    private Map<Class<?>, List<T>> map;
    @Shadow
    @Final
    @Mutable
    private Set<Class<?>> knownKeys;
    @Shadow
    @Final
    private Class<T> baseClass;
    @Shadow
    @Final
    private List<T> values;

    @Shadow
    public abstract <S> Iterable<S> getByClass(Class<S> type);

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Maps;newHashMap()Ljava/util/HashMap;", remap = false))
    private HashMap<?, ?> reveritas$noMap() {
        return null;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newIdentityHashSet()Ljava/util/Set;", remap = false))
    private Set<?> reveritas$noKeys() {
        return null;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z", remap = false))
    private boolean reveritas$addNoKey(Set<?> keys, Object type) {
        return false;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap = false))
    private Object reveritas$putNothing(Map<?, ?> map, Object type, Object list) {
        return null;
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Set;iterator()Ljava/util/Iterator;", remap = false))
    private Iterator<?> reveritas$knowNothing(Set<?> known) {
        return Collections.emptyIterator();
    }

    @Inject(method = "add", at = @At("HEAD"), remap = false)
    private void reveritas$open(CallbackInfoReturnable<Boolean> cir) {
        if (this.map != null) return;
        Set<Class<?>> keys = Collections.newSetFromMap(new IdentityHashMap<>());
        keys.add(this.baseClass);
        keys.addAll(ALL_KNOWN);
        Map<Class<?>, List<T>> lists = new HashMap<>();
        lists.put(this.baseClass, this.values);
        this.knownKeys = keys;
        this.map = lists;
    }

    @Inject(method = "remove", at = @At("HEAD"), cancellable = true, remap = false)
    private void reveritas$removeNothing(CallbackInfoReturnable<Boolean> cir) {
        if (this.map == null) cir.setReturnValue(false);
    }

    @Inject(method = "getByClass", at = @At("HEAD"), cancellable = true)
    private <S> void reveritas$findNothing(Class<S> type, CallbackInfoReturnable<Iterable<S>> cir) {
        if (this.map == null) cir.setReturnValue(() -> this.reveritas$search(type));
    }

    @Unique
    private <S> Iterator<S> reveritas$search(Class<S> type) {
        if (this.map != null) return this.getByClass(type).iterator();
        if (!this.baseClass.isAssignableFrom(type)) throw new IllegalArgumentException("Don't know how to search for " + type);
        return Collections.emptyIterator();
    }
}
