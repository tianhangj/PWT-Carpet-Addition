package pwt.carpet.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetAddition;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.CompactingTickerList;

import java.util.ArrayList;
import java.util.List;

/**
 * Replaces {@link Level#blockEntityTickers} with {@link CompactingTickerList} without touching
 * any bytecode inside {@link Level#tickBlockEntities()}, preserving full compatibility with
 * Lithium ({@code chunk_tickable/LevelMixin}, {@code sleeping/LevelMixin}) and Carpet extensions.
 */
@Mixin(Level.class)
public abstract class LevelBlockEntityTickersMixin {
	@Shadow
	@Final
	@Mutable
	protected List<TickingBlockEntity> blockEntityTickers;

	@Unique
	private boolean pwt$warnedReplacedTickerList = false;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pwt$replaceBlockEntityTickers(CallbackInfo ci) {
		if (((Level) (Object) this).isClientSide()) {
			return;
		}
		if (this.blockEntityTickers != null
			&& this.blockEntityTickers.getClass() != ArrayList.class
			&& this.blockEntityTickers.getClass() != ObjectArrayList.class) {
			PwtCarpetAddition.LOGGER.warn(
				"[PWT-Carpet-Addition] Level.blockEntityTickers was already replaced by {} before PWT initialized; "
					+ "keeping existing list to avoid breaking another mod.",
				this.blockEntityTickers.getClass().getName()
			);
			return;
		}
		CompactingTickerList compacting = new CompactingTickerList();
		if (this.blockEntityTickers != null && !this.blockEntityTickers.isEmpty()) {
			compacting.addAll(this.blockEntityTickers);
		}
		this.blockEntityTickers = compacting;
	}

	@WrapMethod(method = "tickBlockEntities")
	private void pwt$finishTickerCompaction(Operation<Void> original) {
		if (this.blockEntityTickers instanceof CompactingTickerList compacting) {
			compacting.beginTickPass();
			try {
				original.call();
			} finally {
				compacting.endTickPass();
			}
			return;
		}
		if (PwtCarpetSettings.optimizeBlockEntityTickerRemoval
			&& !((Level) (Object) this).isClientSide()
			&& !this.pwt$warnedReplacedTickerList) {
			this.pwt$warnedReplacedTickerList = true;
			PwtCarpetAddition.LOGGER.warn(
				"[PWT-Carpet-Addition] optimizeBlockEntityTickerRemoval is enabled, but Level.blockEntityTickers "
					+ "is {} instead of CompactingTickerList (likely replaced by another mod); optimization is inactive for this level.",
				this.blockEntityTickers != null ? this.blockEntityTickers.getClass().getName() : "null"
			);
		}
		original.call();
	}
}
