package pwt.carpet.util;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Runtime support bridge for {@link BlockEntityRemovedCache} that holds Minecraft-specific
 * metadata outside Mixin target classes.
 */
public final class BlockEntityRemovedSupport {
	private static final ClassValue<Boolean> USES_VANILLA_IS_REMOVED =
		BlockEntityRemovedCache.createUnoverriddenMethodCache(BlockEntity.class, "isRemoved");

	private BlockEntityRemovedSupport() {
	}

	/**
	 * Returns {@code true} iff {@code type} inherits {@link BlockEntity#isRemoved()} directly from
	 * {@link BlockEntity} without overriding it.
	 */
	public static boolean usesVanillaIsRemoved(Class<? extends BlockEntity> type) {
		return USES_VANILLA_IS_REMOVED.get(type);
	}
}
