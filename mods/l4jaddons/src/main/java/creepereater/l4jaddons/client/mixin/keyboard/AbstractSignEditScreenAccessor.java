package creepereater.l4jaddons.client.mixin.keyboard;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSignEditScreen.class)
public interface AbstractSignEditScreenAccessor {
   @Accessor("messages")
   String[] l4jaddons$getMessages();

   @Accessor("line")
   int l4jaddons$getLine();

   @Accessor("signField")
   TextFieldHelper l4jaddons$getSignField();
}
