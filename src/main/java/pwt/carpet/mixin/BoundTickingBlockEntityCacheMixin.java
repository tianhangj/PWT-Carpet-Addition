package pwt.carpet.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import pwt.carpet.util.BlockEntityRemovedCache;
import pwt.carpet.util.BlockEntityRemovedSupport;

/**
 * Exposes the underlying {@link BlockEntity} of {@code LevelChunk$BoundTickingBlockEntity} to
 * {@link RebindableTickingBlockEntityWrapperMixin} when caching is guaranteed vanilla-equivalent
 * (server-side level, trusted vanilla {@link BlockEntity} subclass, and unoverridden
 * {@link BlockEntity#isRemoved()}, {@link BlockEntity#setRemoved()}, and
 * {@link BlockEntity#clearRemoved()}).
 */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityCacheMixin<T extends BlockEntity>
	implements BlockEntityRemovedCache.BoundTicker {

	@Shadow
	@Final
	private T blockEntity;

	@Shadow
	@Final
	LevelChunk this$0;

	@Override
	@Nullable
	public BlockEntityRemovedCache.TrackedTarget pwt$getCacheableTarget() {
		LevelChunk chunk = this.this$0;
		if (chunk == null) {
			return null;
		}
		Level level = chunk.getLevel();
		if (level == null || level.isClientSide()) {
			return null;
		}
		T be = this.blockEntity;
		if (be == null || !BlockEntityRemovedSupport.isSafelyCacheable(be.getClass())) {
			return null;
		}
		return (BlockEntityRemovedCache.TrackedTarget) be;
	}
}
