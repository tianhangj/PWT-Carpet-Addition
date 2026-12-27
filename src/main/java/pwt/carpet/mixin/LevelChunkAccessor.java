package pwt.carpet.mixin;

import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes {@link LevelChunk#NULL_TICKER} so {@link RebindableTickingBlockEntityWrapperMixin}
 * can identify detached wrappers without needing an access widener.
 */
@Mixin(LevelChunk.class)
public interface LevelChunkAccessor {
	@Accessor("NULL_TICKER")
	static TickingBlockEntity pwt$getNullTicker() {
		throw new AssertionError();
	}
}
