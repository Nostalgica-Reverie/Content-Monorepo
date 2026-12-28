package creepereater.l4jaddons.client.mixin.keyboard;

import java.util.function.Supplier;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import wily.legacy.client.screen.KeyboardScreen;

@Mixin(KeyboardScreen.class)
public interface KeyboardScreenAccessor {
   @Accessor("listenerSupplier")
   Supplier<GuiEventListener> l4jaddons$getListenerSupplier();
}
