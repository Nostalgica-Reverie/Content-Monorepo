package creepereater.l4jaddons.mixintarget;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.injection.selectors.ElementNode;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelector;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic;
import org.spongepowered.asm.mixin.injection.selectors.InvalidSelectorException;
import org.spongepowered.asm.mixin.injection.selectors.MatchResult;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

import java.util.List;

@ITargetSelectorDynamic.SelectorId("OptionsLFourJInit")
public class OptionsL4JInitSelector implements ITargetSelectorDynamic {
	@Override
	public ITargetSelector next() {
		return null;
	}

	@Override
	public ITargetSelector configure(Configure request, String... args) {
		return this;
	}

	@Override
	public ITargetSelector validate() throws InvalidSelectorException {
		return this;
	}

	@Override
	public ITargetSelector attach(ISelectorContext context) throws InvalidSelectorException {
		return this;
	}

	public static OptionsL4JInitSelector parse(String input, ISelectorContext context) {
		return new OptionsL4JInitSelector();
	}

	@Override
	public int getMinMatchCount() {
		return 0;
	}

	@Override
	public int getMaxMatchCount() {
		return 1;
	}

	@Override
	public <TNode> MatchResult match(ElementNode<TNode> node) {
		MethodNode method = node.getMethod();
		AnnotationNode visible = Annotations.getVisible(method, MixinMerged.class);
		if (visible == null) return MatchResult.NONE;
		if (visible.values == null) return MatchResult.NONE;
		String mixin = getMixin(visible.values);
		if ("wily.legacy.mixin.base.client.OptionsMixin".equals(mixin) && method.desc.equals("(Lnet/minecraft/client/Minecraft;Ljava/io/File;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")) return MatchResult.EXACT_MATCH;
		return MatchResult.NONE;
	}

	private String getMixin(List<Object> val) {
		String name = null;
		Object value = null;
		for (int i = 0; i < val.size(); i++) {
			if (name == null) name = (String) val.get(i);
			else {
				value = val.get(i);
				if (name.equals("mixin")) return (String) value;
			}
		}
		return null;
	}
}
