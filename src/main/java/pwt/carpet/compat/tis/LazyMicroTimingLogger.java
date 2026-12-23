package pwt.carpet.compat.tis;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Duck interface mixed into Carpet TIS Addition's {@code MicroTimingLogger}
 * to support zero-allocation lazy construction of {@code TileEntitySubStage}.
 */
public interface LazyMicroTimingLogger {
	void pwt$setLazyTileEntitySubStage(BlockEntity blockEntity, int order);
}
