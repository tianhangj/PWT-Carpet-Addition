package pwt.carpet.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.util.BlockEntityRemovedCache;

/**
 * Maintains the single-wrapper back-link on {@link BlockEntity} and pushes {@link #remove}
 * transitions immediately into the bound wrapper's local {@code pwt$removedState} cache.
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityRemovedCacheMixin implements BlockEntityRemovedCache.TrackedTarget {
	@Shadow
	protected boolean remove;

	@Unique
	@Nullable
	private Object pwt$removedWrapper;

	@Override
	@Nullable
	public Object pwt$getRemovedWrapper() {
		return this.pwt$removedWrapper;
	}

	@Override
	public void pwt$setRemovedWrapper(@Nullable Object wrapper) {
		this.pwt$removedWrapper = wrapper;
	}

	@Override
	public boolean pwt$isTargetRemoved() {
		return this.remove;
	}

	@Inject(
		method = "setRemoved()V",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/world/level/block/entity/BlockEntity;remove:Z",
			opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER
		)
	)
	private void pwt$onSetRemoved(CallbackInfo ci) {
		BlockEntityRemovedCache.onTargetRemovedChanged(this, this.remove);
	}

	@Inject(
		method = "clearRemoved()V",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/world/level/block/entity/BlockEntity;remove:Z",
			opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER
		)
	)
	private void pwt$onClearRemoved(CallbackInfo ci) {
		BlockEntityRemovedCache.onTargetRemovedChanged(this, this.remove);
	}
}
