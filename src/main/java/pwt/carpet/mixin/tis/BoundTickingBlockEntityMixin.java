package pwt.carpet.mixin.tis;

import carpettisaddition.logging.loggers.microtiming.MicroTimingLogger;
import carpettisaddition.logging.loggers.microtiming.MicroTimingLoggerManager;
import carpettisaddition.logging.loggers.microtiming.interfaces.IWorldTileEntity;
import carpettisaddition.logging.loggers.microtiming.interfaces.ServerWorldWithMicroTimingLogger;
import carpettisaddition.logging.loggers.microtiming.tickphase.substages.TileEntitySubStage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.compat.tis.LazyMicroTimingLogger;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin<T extends BlockEntity> {
	@Shadow
	@Final
	private T blockEntity;

	@Inject(method = "tick()V", at = @At("HEAD"))
	private void pwt$startTileEntitySection(CallbackInfo ci) {
		BlockEntity blockEntity = this.blockEntity;
		Level world = blockEntity.getLevel();
		if (world != null) {
			int counter = ((IWorldTileEntity) world).getTileEntityOrderCounter$TISCM();
			((IWorldTileEntity) world).setTileEntityOrderCounter$TISCM(counter + 1);
			if (PwtCarpetSettings.lazyTisTileEntitySubStage) {
				if (world instanceof ServerLevel serverLevel) {
					MicroTimingLogger logger = ((ServerWorldWithMicroTimingLogger) serverLevel).getMicroTimingLogger$TISCM();
					if (logger != null) {
						((LazyMicroTimingLogger) logger).pwt$setLazyTileEntitySubStage(
							blockEntity,
							world,
							blockEntity.getBlockPos().immutable(),
							blockEntity.getBlockState().getBlock(),
							counter
						);
					}
				}
			} else {
				MicroTimingLoggerManager.setSubTickStage(world, new TileEntitySubStage(blockEntity, counter));
			}
		}
	}
}
