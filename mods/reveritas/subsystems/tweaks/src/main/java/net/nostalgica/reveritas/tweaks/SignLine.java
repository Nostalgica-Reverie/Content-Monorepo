package net.nostalgica.reveritas.tweaks;

import java.util.List;
import net.minecraft.util.text.ITextComponent;

public interface SignLine {
    int KEPT_MILLISECONDS = 1000;

    List<ITextComponent> reveritas$getSplit(long now);

    void reveritas$setSplit(List<ITextComponent> split, long now);

    String reveritas$getFormatted();

    void reveritas$setFormatted(String formatted);
}
