package pwt.carpet.navigation;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Spatial hash index for active {@link net.minecraft.world.entity.ai.navigation.PathNavigation}
 * instances, partitioned into 64x64-block (4x4-chunk) regions.
 *
 * <p>Eliminates O(block_updates * navigating_mobs) full-dimension scans in
 * {@code ServerLevel.sendBlockUpdated()} while guaranteeing zero false negatives relative to
 * vanilla {@code PathNavigation.shouldRecomputePath(BlockPos)}.
 */
public class SpatialNavigationIndex<T extends SpatialNavigationEntry> {
	public static final int REGION_SHIFT = 6;
	public static final int DRIFT_MARGIN = 16;
	public static final int MAX_BUCKET_COUNT = 9;

	private final Long2ObjectOpenHashMap<DenseReferenceSet<T>> regionMap = new Long2ObjectOpenHashMap<>();
	private final DenseReferenceSet<T> globalNavigations = new DenseReferenceSet<>();
	private boolean synced = false;

	public static long packRegion(int rx, int rz) {
		return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
	}

	public static int toRegionCoord(int blockCoord) {
		return blockCoord >> REGION_SHIFT;
	}

	public boolean isSynced() {
		return this.synced;
	}

	public void setSynced(boolean synced) {
		this.synced = synced;
	}

	public boolean isEmpty() {
		return this.regionMap.isEmpty() && this.globalNavigations.isEmpty();
	}

	/**
	 * Inserts, updates, or removes {@code nav} based on its current world-registration,
	 * mob-riding exclusion, and active-path state.
	 */
	public void update(T nav) {
		if (!nav.pwt$isRegisteredInWorld() || nav.pwt$isRidingMob() || !nav.pwt$hasActivePath()) {
			remove(nav);
			return;
		}

		double mobX = nav.pwt$getMobX();
		double mobZ = nav.pwt$getMobZ();
		int mobFloorX = Mth.floor(mobX);
		int mobCeilX = Mth.ceil(mobX);
		int mobFloorZ = Mth.floor(mobZ);
		int mobCeilZ = Mth.ceil(mobZ);

		int endX = nav.pwt$getPathEndX();
		int endZ = nav.pwt$getPathEndZ();
		int radius = Math.max(0, nav.pwt$getPathMaxRadius());

		int driftMinX = mobFloorX - DRIFT_MARGIN;
		int driftMaxX = mobCeilX + DRIFT_MARGIN;
		int driftMinZ = mobFloorZ - DRIFT_MARGIN;
		int driftMaxZ = mobCeilZ + DRIFT_MARGIN;

		// Conservative static XZ bounding box around the midpoint (mob + end) / 2:
		// While mob stays within [driftMin, driftMax], midpoint lies in
		// [(end + driftMin) / 2.0, (end + driftMax) / 2.0].
		// Any pos satisfying pos.closerToCenterThan(mid, R) has |pos + 0.5 - mid| < R, so:
		//   pos >= floor((end + driftMin) / 2) - R - 1
		//   pos <= ceil((end + driftMax) / 2) + R
		long minBlockX = Math.floorDiv((long) endX + driftMinX, 2L) - (long) radius - 1L;
		long maxBlockX = Math.floorDiv((long) endX + driftMaxX + 1L, 2L) + (long) radius;
		long minBlockZ = Math.floorDiv((long) endZ + driftMinZ, 2L) - (long) radius - 1L;
		long maxBlockZ = Math.floorDiv((long) endZ + driftMaxZ + 1L, 2L) + (long) radius;

		int minRx = (int) (minBlockX >> REGION_SHIFT);
		int maxRx = (int) (maxBlockX >> REGION_SHIFT);
		int minRz = (int) (minBlockZ >> REGION_SHIFT);
		int maxRz = (int) (maxBlockZ >> REGION_SHIFT);

		long spanX = (long) maxRx - (long) minRx + 1L;
		long spanZ = (long) maxRz - (long) minRz + 1L;
		boolean useGlobal = spanX > MAX_BUCKET_COUNT
			|| spanZ > MAX_BUCKET_COUNT
			|| (spanX * spanZ) > MAX_BUCKET_COUNT;

		nav.pwt$setDriftBounds(driftMinX, driftMaxX, driftMinZ, driftMaxZ);

		if (nav.pwt$isIndexed()) {
			if (useGlobal && nav.pwt$isGlobalOverflow()) {
				return;
			}
			if (!useGlobal
				&& !nav.pwt$isGlobalOverflow()
				&& nav.pwt$getMinRx() == minRx
				&& nav.pwt$getMaxRx() == maxRx
				&& nav.pwt$getMinRz() == minRz
				&& nav.pwt$getMaxRz() == maxRz) {
				return;
			}
			remove(nav);
		}

		if (useGlobal) {
			this.globalNavigations.add(nav);
			nav.pwt$setGlobalOverflow(true);
			nav.pwt$setIndexed(true);
		} else {
			for (int rx = minRx; rx <= maxRx; rx++) {
				for (int rz = minRz; rz <= maxRz; rz++) {
					long key = packRegion(rx, rz);
					DenseReferenceSet<T> bucket = this.regionMap.get(key);
					if (bucket == null) {
						bucket = new DenseReferenceSet<>(4);
						this.regionMap.put(key, bucket);
					}
					bucket.add(nav);
				}
			}
			nav.pwt$setRegionBounds(minRx, maxRx, minRz, maxRz);
			nav.pwt$setGlobalOverflow(false);
			nav.pwt$setIndexed(true);
		}
	}

	/**
	 * Removes {@code nav} from its cached region buckets or global overflow set and cleans up empty buckets.
	 */
	public void remove(T nav) {
		if (!nav.pwt$isIndexed()) {
			return;
		}
		if (nav.pwt$isGlobalOverflow()) {
			this.globalNavigations.remove(nav);
		} else {
			int minRx = nav.pwt$getMinRx();
			int maxRx = nav.pwt$getMaxRx();
			int minRz = nav.pwt$getMinRz();
			int maxRz = nav.pwt$getMaxRz();
			for (int rx = minRx; rx <= maxRx; rx++) {
				for (int rz = minRz; rz <= maxRz; rz++) {
					long key = packRegion(rx, rz);
					DenseReferenceSet<T> bucket = this.regionMap.get(key);
					if (bucket != null) {
						bucket.remove(nav);
						if (bucket.isEmpty()) {
							this.regionMap.remove(key);
						}
					}
				}
			}
			if (this.regionMap.isEmpty()) {
				this.regionMap.trim(16);
			}
		}
		nav.pwt$setIndexed(false);
		nav.pwt$setGlobalOverflow(false);
	}

	/**
	 * O(1) drift check called on navigation ticks and position updates. Re-indexes immediately if
	 * the mob moved outside its reserved drift bounding box (e.g., pushed by water, pistons, or teleportation).
	 */
	public void checkDriftAndReinsert(T nav) {
		if (!nav.pwt$isIndexed()) {
			return;
		}
		double x = nav.pwt$getMobX();
		double z = nav.pwt$getMobZ();
		if (x < nav.pwt$getDriftMinX()
			|| x > nav.pwt$getDriftMaxX()
			|| z < nav.pwt$getDriftMinZ()
			|| z > nav.pwt$getDriftMaxZ()) {
			update(nav);
		}
	}

	/**
	 * Collects all indexed navigations whose {@code shouldRecomputePath(pos)} returns {@code true},
	 * using zero-allocation dense array traversal.
	 */
	public void collectAffected(BlockPos pos, List<T> out) {
		if (!this.regionMap.isEmpty()) {
			long key = packRegion(toRegionCoord(pos.getX()), toRegionCoord(pos.getZ()));
			DenseReferenceSet<T> bucket = this.regionMap.get(key);
			if (bucket != null) {
				collectBucket(bucket, pos, out);
			}
		}
		if (!this.globalNavigations.isEmpty()) {
			collectBucket(this.globalNavigations, pos, out);
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends SpatialNavigationEntry> void collectBucket(
		DenseReferenceSet<T> bucket,
		BlockPos pos,
		List<T> out
	) {
		Object[] elements = bucket.rawElements();
		int size = bucket.size();
		for (int i = 0; i < size; i++) {
			T nav = (T) elements[i];
			if (nav.pwt$shouldRecomputePath(pos)) {
				out.add(nav);
			}
		}
	}

	/**
	 * Clears all buckets and global entries, resetting cached flags on every tracked navigation.
	 */
	public void clear() {
		for (DenseReferenceSet<T> bucket : this.regionMap.values()) {
			resetBucketFlags(bucket);
		}
		resetBucketFlags(this.globalNavigations);
		this.regionMap.clear();
		this.regionMap.trim(16);
		this.globalNavigations.clear();
		this.synced = false;
	}

	@SuppressWarnings("unchecked")
	private static <T extends SpatialNavigationEntry> void resetBucketFlags(DenseReferenceSet<T> bucket) {
		Object[] elements = bucket.rawElements();
		int size = bucket.size();
		for (int i = 0; i < size; i++) {
			T nav = (T) elements[i];
			nav.pwt$setIndexed(false);
			nav.pwt$setGlobalOverflow(false);
		}
	}

	public int getBucketCount() {
		return this.regionMap.size();
	}

	public int getGlobalCount() {
		return this.globalNavigations.size();
	}

	public boolean containsInGlobal(T nav) {
		return this.globalNavigations.contains(nav);
	}

	public boolean containsInBucket(int rx, int rz, T nav) {
		DenseReferenceSet<T> bucket = this.regionMap.get(packRegion(rx, rz));
		return bucket != null && bucket.contains(nav);
	}
}
