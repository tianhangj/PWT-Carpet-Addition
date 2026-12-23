package pwt.carpet.mixin;

import com.bawnorton.mixinsquared.api.MixinCanceller;
import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

/**
 * Cancels Carpet TIS Addition's {@code DirectBlockEntityTickInvokerMixin} when
 * {@code carpet-tis-addition} is installed, so PWT's {@code BoundTickingBlockEntityMixin}
 * can cleanly replace it with a toggleable lazy construction path.
 */
public class PwtMixinCanceller implements MixinCanceller {
	static final String TIS_MOD_ID = "carpet-tis-addition";
	static final String TIS_DIRECT_BE_TICK_INVOKER_MIXIN =
		"carpettisaddition.mixins.logger.microtiming.tickstages.tileentity.DirectBlockEntityTickInvokerMixin";

	@Override
	public boolean shouldCancel(List<String> targetClassNames, String mixinClassName) {
		return shouldCancel(FabricLoader.getInstance().isModLoaded(TIS_MOD_ID), mixinClassName);
	}

	static boolean shouldCancel(boolean tisLoaded, String mixinClassName) {
		return tisLoaded && TIS_DIRECT_BE_TICK_INVOKER_MIXIN.equals(mixinClassName);
	}
}
