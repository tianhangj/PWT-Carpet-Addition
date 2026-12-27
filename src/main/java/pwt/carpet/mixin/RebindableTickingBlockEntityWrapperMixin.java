package pwt.carpet.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.BlockEntityRemovedCache;

/**
 * Caches {@code isRemoved()} in a local 1-byte field on
 * {@code LevelChunk$RebindableTickingBlockEntityWrapper} to avoid 3-hop pointer chasing
 * ({@code wrapper -> BoundTickingBlockEntity -> BlockEntity -> remove}) on sleeping or idle
 * block entities during {@code Level.tickBlockEntities()}.
 *
 * <p>Lifecycle hooks ({@code <init>} and {@code rebind}) stay active regardless of the Carpet
 * rule so toggling {@link PwtCarpetSettings#optimizeBlockEntityTickerRemoval} at runtime requires
 * no dimension-wide rebuild.
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
public abstract class RebindableTickingBlockEntityWrapperMixin
	implements BlockEntityRemovedCache.CachedWrapper {

	@Shadow
	private TickingBlockEntity ticker;

	@Unique
	private byte pwt$removedState = BlockEntityRemovedCache.STATE_DYNAMIC;

	@Override
	public byte pwt$getRemovedState() {
		return this.pwt$removedState;
	}

	@Override
	public void pwt$setRemovedState(byte state) {
		this.pwt$removedState = state;
	}

	@Inject(
		method = "<init>(Lnet/minecraft/world/level/block/entity/TickingBlockEntity;)V",
		at = @At("RETURN")
	)
	private void pwt$onInit(TickingBlockEntity ticker, CallbackInfo ci) {
		BlockEntityRemovedCache.bind(this, this.ticker, LevelChunkAccessor.pwt$getNullTicker());
	}

	@Inject(
		method = "rebind(Lnet/minecraft/world/level/block/entity/TickingBlockEntity;)V",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/world/level/chunk/LevelChunk$RebindableTickingBlockEntityWrapper;ticker:Lnet/minecraft/world/level/block/entity/TickingBlockEntity;",
			opcode = Opcodes.PUTFIELD
		)
	)
	private void pwt$beforeRebind(TickingBlockEntity newTicker, CallbackInfo ci) {
		BlockEntityRemovedCache.unbind(this, this.ticker);
	}

	@Inject(
		method = "rebind(Lnet/minecraft/world/level/block/entity/TickingBlockEntity;)V",
		at = @At("RETURN")
	)
	private void pwt$afterRebind(TickingBlockEntity newTicker, CallbackInfo ci) {
		BlockEntityRemovedCache.bind(this, this.ticker, LevelChunkAccessor.pwt$getNullTicker());
	}

	@WrapOperation(
		method = "isRemoved()Z",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/TickingBlockEntity;isRemoved()Z"
		)
	)
	private boolean pwt$useCachedRemovedState(TickingBlockEntity instance, Operation<Boolean> original) {
		if (PwtCarpetSettings.optimizeBlockEntityTickerRemoval) {
			byte state = this.pwt$removedState;
			if (state != BlockEntityRemovedCache.STATE_DYNAMIC) {
				return state == BlockEntityRemovedCache.STATE_TRUE_CACHED;
			}
		}
		return original.call(instance);
	}
}
