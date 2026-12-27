package pwt.carpet.compat.tis;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Duck interface mixed into Carpet TIS Addition's {@code TileEntitySubStage} so lazy
 * materialization restores the exact tick-entry snapshot ({@code world}, immutable {@code pos},
 * and {@code block}) even if the block entity mutates mid-tick before {@code getTickPhase()}.
 */
public interface TileEntitySubStageSnapshot {
	void pwt$applySnapshot(Level world, BlockPos pos, Block block);
}
