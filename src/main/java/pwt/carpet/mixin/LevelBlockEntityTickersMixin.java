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
import pwt.carpet.PwtCarpetAddition;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.CompactingTickerList;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages {@link Level#blockEntityTickers} at the safe {@link Level#tickBlockEntities()} boundary
 * without modifying any bytecode inside the tick loop, preserving full compatibility with Lithium
 * ({@code chunk_tickable/LevelMixin}, {@code sleeping/LevelMixin}) and Carpet extensions.
 *
 * <p>When {@link PwtCarpetSettings#optimizeBlockEntityTickerRemoval} is {@code false}, server
 * levels retain their unmodified vanilla {@link ArrayList} (or original {@link ObjectArrayList});
 * toggling the rule at runtime swaps containers cleanly at the start of the next non-reentrant
 * {@link Level#tickBlockEntities()} pass.
 */
@Mixin(Level.class)
public abstract class LevelBlockEntityTickersMixin {
	@Shadow
	@Final
	@Mutable
	protected List<TickingBlockEntity> blockEntityTickers;

	@Shadow
	private boolean tickingBlockEntities;

	@Unique
	private boolean pwt$warnedReplacedTickerList = false;

	@Unique
	private boolean pwt$originalWasObjectArrayList = false;

	@WrapMethod(method = "tickBlockEntities")
	private void pwt$finishTickerCompaction(Operation<Void> original) {
		if (((Level) (Object) this).isClientSide()) {
			original.call();
			return;
		}

		if (!this.tickingBlockEntities) {
			if (PwtCarpetSettings.optimizeBlockEntityTickerRemoval) {
				pwt$ensureCompactingTickerList();
			} else {
				pwt$restoreOriginalTickerList();
			}
		}

		if (this.blockEntityTickers instanceof CompactingTickerList compacting) {
			compacting.beginTickPass();
			try {
				original.call();
			} finally {
				compacting.endTickPass();
			}
			return;
		}
		original.call();
	}

	@Unique
	private void pwt$ensureCompactingTickerList() {
		List<TickingBlockEntity> current = this.blockEntityTickers;
		if (current instanceof CompactingTickerList) {
			return;
		}
		if (current != null && current.getClass() != ArrayList.class && current.getClass() != ObjectArrayList.class) {
			if (!this.pwt$warnedReplacedTickerList) {
				this.pwt$warnedReplacedTickerList = true;
				PwtCarpetAddition.LOGGER.warn(
					"[PWT-Carpet-Addition] optimizeBlockEntityTickerRemoval is enabled, but Level.blockEntityTickers "
						+ "is {} instead of ArrayList/ObjectArrayList (likely replaced by another mod); optimization is inactive for this level.",
					current.getClass().getName()
				);
			}
			return;
		}
		this.pwt$originalWasObjectArrayList = current != null && current.getClass() == ObjectArrayList.class;
		int initialCapacity = current != null ? Math.max(ObjectArrayList.DEFAULT_INITIAL_CAPACITY, current.size())
			: ObjectArrayList.DEFAULT_INITIAL_CAPACITY;
		CompactingTickerList compacting = new CompactingTickerList(
			() -> PwtCarpetSettings.optimizeBlockEntityTickerRemoval,
			initialCapacity
		);
		if (current != null && !current.isEmpty()) {
			compacting.addAll(current);
		}
		this.blockEntityTickers = compacting;
	}

	@Unique
	private void pwt$restoreOriginalTickerList() {
		if (this.blockEntityTickers instanceof CompactingTickerList compacting) {
			compacting.finishCompaction();
			this.blockEntityTickers = this.pwt$originalWasObjectArrayList
				? new ObjectArrayList<>(compacting)
				: new ArrayList<>(compacting);
		}
	}
}
