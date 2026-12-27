package pwt.carpet.compat.tis;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Duck interface mixed into Carpet TIS Addition's {@code MicroTimingLogger}
 * to support zero-allocation lazy construction of {@code TileEntitySubStage}
 * while preserving the exact tick-entry snapshot ({@code world}, immutable {@code pos},
 * {@code block}, and {@code order}).
 */
public interface LazyMicroTimingLogger {
	void pwt$setLazyTileEntitySubStage(
		BlockEntity blockEntity,
		Level world,
		BlockPos immutablePos,
		Block block,
		int order
	);
}
