package pwt.carpet.mixin.tis;

import carpettisaddition.logging.loggers.microtiming.MicroTimingLogger;
import carpettisaddition.logging.loggers.microtiming.enums.TickStage;
import carpettisaddition.logging.loggers.microtiming.tickphase.TickPhase;
import carpettisaddition.logging.loggers.microtiming.tickphase.substages.AbstractSubStage;
import carpettisaddition.logging.loggers.microtiming.tickphase.substages.TileEntitySubStage;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pwt.carpet.compat.tis.LazyMicroTimingLogger;

@Mixin(value = MicroTimingLogger.class, remap = false)
public abstract class MicroTimingLoggerMixin implements LazyMicroTimingLogger {
	@Shadow
	private TickPhase tickPhase;

	@Unique
	private @Nullable BlockEntity pwt$pendingTileEntity;

	@Unique
	private int pwt$pendingTileEntityOrder;

	@Override
	public void pwt$setLazyTileEntitySubStage(BlockEntity blockEntity, int order) {
		this.pwt$pendingTileEntity = blockEntity;
		this.pwt$pendingTileEntityOrder = order;
	}

	@Inject(method = "setTickStage", at = @At("HEAD"), remap = false)
	private void pwt$clearLazySubStageOnTickStage(TickStage stage, CallbackInfo ci) {
		this.pwt$pendingTileEntity = null;
	}

	@Inject(method = "setSubTickStage", at = @At("HEAD"), remap = false)
	private void pwt$clearLazySubStageOnSubTickStage(AbstractSubStage subStage, CallbackInfo ci) {
		this.pwt$pendingTileEntity = null;
	}

	@Inject(method = "getTickPhase", at = @At("HEAD"), remap = false)
	private void pwt$materializeLazyTileEntitySubStage(CallbackInfoReturnable<TickPhase> cir) {
		BlockEntity pending = this.pwt$pendingTileEntity;
		if (pending != null) {
			this.pwt$pendingTileEntity = null;
			this.tickPhase = this.tickPhase.withSubStage(
				new TileEntitySubStage(pending, this.pwt$pendingTileEntityOrder)
			);
		}
	}
}
