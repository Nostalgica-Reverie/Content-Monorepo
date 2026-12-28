package creepereater.l4jaddons.mixintarget;

import org.spongepowered.asm.mixin.injection.selectors.TargetSelector;

public class MixinExtensionBootstrap {
	private static boolean initialized;

	public static void init() {
		if (initialized) return;
		initialized = true;
		System.out.println("REGISTERED INI");
		TargetSelector.register(OptionsL4JInitSelector.class, "LFourJAddons");
	}
}
