package pwt.carpet.util;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Runtime support bridge for {@link BlockEntityRemovedCache} that holds Minecraft-specific
 * metadata outside Mixin target classes.
 */
public final class BlockEntityRemovedSupport {
	private static final ClassValue<Boolean> CACHEABLE_BLOCK_ENTITY_CLASS =
		BlockEntityRemovedCache.createSafeLifecycleCache(
			BlockEntity.class,
			BlockEntityRemovedSupport::isTrustedVanillaClass,
			"isRemoved",
			"setRemoved",
			"clearRemoved"
		);

	private BlockEntityRemovedSupport() {
	}

	static boolean isTrustedVanillaClass(Class<?> type) {
		return type != null && type.getName().startsWith("net.minecraft.");
	}

	/**
	 * Returns {@code true} iff {@code type} is a trusted vanilla {@link BlockEntity} class that
	 * inherits {@link BlockEntity#isRemoved()}, {@link BlockEntity#setRemoved()}, and
	 * {@link BlockEntity#clearRemoved()} directly from {@link BlockEntity} without overriding any
	 * of them (guaranteeing that protected {@code BlockEntity.remove} is only mutated through the
	 * hooked base methods).
	 */
	public static boolean isSafelyCacheable(Class<? extends BlockEntity> type) {
		return CACHEABLE_BLOCK_ENTITY_CLASS.get(type);
	}
}
