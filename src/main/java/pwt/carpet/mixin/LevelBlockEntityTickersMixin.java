package pwt.carpet.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.util.CompactingTickerList;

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

	@Inject(method = "<init>", at = @At("RETURN"))
	private void pwt$replaceBlockEntityTickers(CallbackInfo ci) {
		CompactingTickerList compacting = new CompactingTickerList();
		if (this.blockEntityTickers != null && !this.blockEntityTickers.isEmpty()) {
			compacting.addAll(this.blockEntityTickers);
		}
		this.blockEntityTickers = compacting;
	}

	@WrapMethod(method = "tickBlockEntities")
	private void pwt$finishTickerCompaction(Operation<Void> original) {
		try {
			original.call();
		} finally {
			if (this.blockEntityTickers instanceof CompactingTickerList compacting) {
				compacting.finishCompaction();
			}
		}
	}
}
