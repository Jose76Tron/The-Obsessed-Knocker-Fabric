package io.github.jose76tron.obsessedknocker.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

/**
 * Optional-compatibility gate: PatPat mixins are only applied when the PatPat mod is installed.
 * Without PatPat the Knocker mod loads and works normally, with no dependency on it.
 */
public final class ObsessedKnockerMixinPlugin implements IMixinConfigPlugin {
	private static final String PATPAT_MIXIN_PREFIX = "io.github.jose76tron.obsessedknocker.mixin.compat.patpat.";

	private boolean patPatLoaded;

	@Override
	public void onLoad(String mixinPackage) {
		this.patPatLoaded = FabricLoader.getInstance().isModLoaded("patpat");
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName != null && mixinClassName.startsWith(PATPAT_MIXIN_PREFIX)) {
			return this.patPatLoaded;
		}
		return true;
	}
}
