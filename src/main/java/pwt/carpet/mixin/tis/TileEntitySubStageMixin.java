package pwt.carpet.mixin.tis;

import carpettisaddition.logging.loggers.microtiming.tickphase.substages.TileEntitySubStage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import pwt.carpet.compat.tis.TileEntitySubStageSnapshot;

@Mixin(value = TileEntitySubStage.class, remap = false)
public abstract class TileEntitySubStageMixin implements TileEntitySubStageSnapshot {
	@Shadow
	@Final
	@Mutable
	private Level world;

	@Shadow
	@Final
	@Mutable
	private BlockPos pos;

	@Shadow
	@Final
	@Mutable
	private Block block;

	@Override
	public void pwt$applySnapshot(Level world, BlockPos pos, Block block) {
		this.world = world;
		this.pos = pos;
		this.block = block;
	}
}
