package org.taumc.celeritas.mixin.core.collections;

import net.minecraft.util.ClassInheritanceMultiMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.taumc.celeritas.impl.render.entity.EntityListChanges;

import java.util.AbstractSet;
import java.util.List;
import java.util.function.Consumer;

@Mixin(ClassInheritanceMultiMap.class)
public abstract class ClassInheritanceMultiMapMixin<T> extends AbstractSet<T> {
    @Shadow
    @Final
    private List<T> values;


    /**
     * @author embeddedt
     * @reason avoid iterator allocation when forEach is called
     */
    @Override
    public void forEach(Consumer<? super T> action) {
        this.values.forEach(action);
    }

    @Inject(method = {"add", "remove"}, at = @At("RETURN"), remap = false)
    private void celeritas$countChange(CallbackInfoReturnable<Boolean> cir) {
        EntityListChanges.changed();
    }
}
