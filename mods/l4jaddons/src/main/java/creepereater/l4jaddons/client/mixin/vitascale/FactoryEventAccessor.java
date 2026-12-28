package creepereater.l4jaddons.client.mixin.vitascale;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import wily.factoryapi.FactoryEvent;

import java.util.List;

@Mixin(FactoryEvent.class)
public interface FactoryEventAccessor<T> {
	@Accessor("listeners")
	List<T> l4jaddons$getListeners();
}
