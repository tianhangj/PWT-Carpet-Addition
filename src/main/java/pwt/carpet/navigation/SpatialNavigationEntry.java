package pwt.carpet.navigation;

import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface implemented by {@link net.minecraft.world.entity.ai.navigation.PathNavigation}
 * to cache spatial bucket coordinates and drift bounds directly on each navigation instance
 * without wrapper object allocation.
 */
public interface SpatialNavigationEntry {
	/**
	 * Returns the owning {@code Mob} of this {@code PathNavigation}, or {@code null} in standalone
	 * unit tests without a backing mob.
	 */
	@Nullable
	default Object pwt$getOwnerMob() {
		return null;
	}

	boolean pwt$isIndexed();

	void pwt$setIndexed(boolean indexed);

	boolean pwt$isGlobalOverflow();

	void pwt$setGlobalOverflow(boolean global);

	int pwt$getMinRx();

	int pwt$getMaxRx();

	int pwt$getMinRz();

	int pwt$getMaxRz();

	void pwt$setRegionBounds(int minRx, int maxRx, int minRz, int maxRz);

	int pwt$getDriftMinX();

	int pwt$getDriftMaxX();

	int pwt$getDriftMinZ();

	int pwt$getDriftMaxZ();

	void pwt$setDriftBounds(int minX, int maxX, int minZ, int maxZ);

	boolean pwt$isRegisteredInWorld();

	void pwt$setRegisteredInWorld(boolean registered);

	/**
	 * Returns {@code true} if the owner mob is currently riding another {@code Mob},
	 * meaning its navigation is tracked via {@link NavigationTracker}'s mob-vehicle rider set
	 * rather than {@link SpatialNavigationIndex}.
	 */
	default boolean pwt$isRidingMob() {
		return false;
	}

	boolean pwt$hasActivePath();

	double pwt$getMobX();

	double pwt$getMobZ();

	int pwt$getPathEndX();

	int pwt$getPathEndZ();

	int pwt$getPathMaxRadius();

	boolean pwt$shouldRecomputePath(BlockPos pos);

	void pwt$onNavigationTicked();
}
