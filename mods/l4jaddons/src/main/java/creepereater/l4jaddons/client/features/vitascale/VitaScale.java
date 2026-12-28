package creepereater.l4jaddons.client.features.vitascale;

import creepereater.l4jaddons.client.config.L4JAddonsConfig;
import creepereater.l4jaddons.client.mixin.vitascale.FactoryEventAccessor;
import creepereater.l4jaddons.config.Tweak;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import wily.factoryapi.FactoryEvent;

public class VitaScale {
	public static final FactoryEvent<ExtractionEvent> EXTRACTION =  new FactoryEvent<>(e -> (minecraft, extractor) -> {
		((FactoryEventAccessor<ExtractionEvent>) e).l4jaddons$getListeners().removeIf(event -> {
			event.extractRenderState(minecraft, extractor);
			return event instanceof OneOffExtractionEvent;
		});
	});

	public static void extractRenderState(Minecraft minecraft, GuiGraphicsExtractor extractor) {
		EXTRACTION.invoker.extractRenderState(minecraft, extractor);
	}

	public static void registerOneOff(ExtractionEvent event) {
		EXTRACTION.register((OneOffExtractionEvent) event::extractRenderState);
	}

	public static boolean isEnabled() {
		return L4JAddonsConfig.isEnabled(Tweak.VITA_SCALE);
	}

	private interface OneOffExtractionEvent extends ExtractionEvent {}

	public interface ExtractionEvent {
		void extractRenderState(Minecraft minecraft, GuiGraphicsExtractor extractor);
	}
}
