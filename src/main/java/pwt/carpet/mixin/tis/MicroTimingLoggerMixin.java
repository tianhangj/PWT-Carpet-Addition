package pwt.carpet.mixin.tis;

import carpettisaddition.logging.loggers.microtiming.MicroTimingLogger;
import carpettisaddition.logging.loggers.microtiming.enums.TickStage;
import carpettisaddition.logging.loggers.microtiming.tickphase.TickPhase;
import carpettisaddition.logging.loggers.microtiming.tickphase.substages.AbstractSubStage;
import carpettisaddition.logging.loggers.microtiming.tickphase.substages.TileEntitySubStage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
import pwt.carpet.compat.tis.TileEntitySubStageSnapshot;

@Mixin(value = MicroTimingLogger.class, remap = false)
public abstract class MicroTimingLoggerMixin implements LazyMicroTimingLogger {
	@Shadow
	private TickPhase tickPhase;

	@Unique
	private @Nullable BlockEntity pwt$pendingTileEntity;

	@Unique
	private @Nullable Level pwt$pendingWorld;

	@Unique
	private @Nullable BlockPos pwt$pendingPos;

	@Unique
	private @Nullable Block pwt$pendingBlock;

	@Unique
	private int pwt$pendingTileEntityOrder;

	@Override
	public void pwt$setLazyTileEntitySubStage(
		BlockEntity blockEntity,
		Level world,
		BlockPos immutablePos,
		Block block,
		int order
	) {
		this.pwt$pendingTileEntity = blockEntity;
		this.pwt$pendingWorld = world;
		this.pwt$pendingPos = immutablePos;
		this.pwt$pendingBlock = block;
		this.pwt$pendingTileEntityOrder = order;
	}

	@Unique
	private void pwt$clearLazySubStage() {
		this.pwt$pendingTileEntity = null;
		this.pwt$pendingWorld = null;
		this.pwt$pendingPos = null;
		this.pwt$pendingBlock = null;
	}

	@Inject(method = "setTickStage", at = @At("HEAD"), remap = false)
	private void pwt$clearLazySubStageOnTickStage(TickStage stage, CallbackInfo ci) {
		this.pwt$clearLazySubStage();
	}

	@Inject(method = "setSubTickStage", at = @At("HEAD"), remap = false)
	private void pwt$clearLazySubStageOnSubTickStage(AbstractSubStage subStage, CallbackInfo ci) {
		this.pwt$clearLazySubStage();
	}

	@Inject(method = "getTickPhase", at = @At("HEAD"), remap = false)
	private void pwt$materializeLazyTileEntitySubStage(CallbackInfoReturnable<TickPhase> cir) {
		BlockEntity pending = this.pwt$pendingTileEntity;
		if (pending != null) {
			Level world = this.pwt$pendingWorld;
			BlockPos pos = this.pwt$pendingPos;
			Block block = this.pwt$pendingBlock;
			int order = this.pwt$pendingTileEntityOrder;
			this.pwt$clearLazySubStage();

			TileEntitySubStage subStage = new TileEntitySubStage(pending, order);
			((TileEntitySubStageSnapshot) subStage).pwt$applySnapshot(world, pos, block);
			this.tickPhase = this.tickPhase.withSubStage(subStage);
		}
	}
}
