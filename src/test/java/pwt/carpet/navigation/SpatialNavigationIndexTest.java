package pwt.carpet.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpatialNavigationIndexTest {

	/**
	 * Lightweight test double implementing the exact vanilla {@code PathNavigation.shouldRecomputePath}
	 * geometry without requiring a full Minecraft ServerLevel or Mob instance.
	 */
	private static final class FakeNavigation implements SpatialNavigationEntry {
		private boolean indexed;
		private boolean globalOverflow;
		private boolean registeredInWorld = true;
		private int minRx;
		private int maxRx;
		private int minRz;
		private int maxRz;
		private int driftMinX;
		private int driftMaxX;
		private int driftMinZ;
		private int driftMaxZ;

		private boolean hasPath;
		private boolean hasDelayedRecomputation;
		private boolean ridingMob;
		private double mobX;
		private double mobY;
		private double mobZ;
		private int endX;
		private int endY;
		private int endZ;
		private int nodeCount;
		private int nextNodeIndex;

		private FakeNavigation setMobPos(double x, double y, double z) {
			this.mobX = x;
			this.mobY = y;
			this.mobZ = z;
			return this;
		}

		private FakeNavigation setPath(int endX, int endY, int endZ, int nodeCount, int nextNodeIndex) {
			this.hasPath = true;
			this.endX = endX;
			this.endY = endY;
			this.endZ = endZ;
			this.nodeCount = nodeCount;
			this.nextNodeIndex = nextNodeIndex;
			return this;
		}

		private void clearPath() {
			this.hasPath = false;
			this.nodeCount = 0;
			this.nextNodeIndex = 0;
		}

		@Override
		public boolean pwt$isIndexed() {
			return this.indexed;
		}

		@Override
		public void pwt$setIndexed(boolean indexed) {
			this.indexed = indexed;
		}

		@Override
		public boolean pwt$isGlobalOverflow() {
			return this.globalOverflow;
		}

		@Override
		public void pwt$setGlobalOverflow(boolean global) {
			this.globalOverflow = global;
		}

		@Override
		public int pwt$getMinRx() {
			return this.minRx;
		}

		@Override
		public int pwt$getMaxRx() {
			return this.maxRx;
		}

		@Override
		public int pwt$getMinRz() {
			return this.minRz;
		}

		@Override
		public int pwt$getMaxRz() {
			return this.maxRz;
		}

		@Override
		public void pwt$setRegionBounds(int minRx, int maxRx, int minRz, int maxRz) {
			this.minRx = minRx;
			this.maxRx = maxRx;
			this.minRz = minRz;
			this.maxRz = maxRz;
		}

		@Override
		public int pwt$getDriftMinX() {
			return this.driftMinX;
		}

		@Override
		public int pwt$getDriftMaxX() {
			return this.driftMaxX;
		}

		@Override
		public int pwt$getDriftMinZ() {
			return this.driftMinZ;
		}

		@Override
		public int pwt$getDriftMaxZ() {
			return this.driftMaxZ;
		}

		@Override
		public void pwt$setDriftBounds(int minX, int maxX, int minZ, int maxZ) {
			this.driftMinX = minX;
			this.driftMaxX = maxX;
			this.driftMinZ = minZ;
			this.driftMaxZ = maxZ;
		}

		@Override
		public boolean pwt$isRegisteredInWorld() {
			return this.registeredInWorld;
		}

		@Override
		public void pwt$setRegisteredInWorld(boolean registered) {
			this.registeredInWorld = registered;
		}

		@Override
		public boolean pwt$isRidingMob() {
			return this.ridingMob;
		}

		@Override
		public boolean pwt$hasActivePath() {
			return !this.hasDelayedRecomputation
				&& this.hasPath
				&& this.nodeCount > 0
				&& this.nextNodeIndex < this.nodeCount;
		}

		@Override
		public double pwt$getMobX() {
			return this.mobX;
		}

		@Override
		public double pwt$getMobZ() {
			return this.mobZ;
		}

		@Override
		public int pwt$getPathEndX() {
			return this.endX;
		}

		@Override
		public int pwt$getPathEndZ() {
			return this.endZ;
		}

		@Override
		public int pwt$getPathMaxRadius() {
			return this.nodeCount;
		}

		@Override
		public boolean pwt$shouldRecomputePath(BlockPos pos) {
			if (this.hasDelayedRecomputation || !pwt$hasActivePath()) {
				return false;
			}
			Vec3 mid = new Vec3(
				(this.endX + this.mobX) / 2.0,
				(this.endY + this.mobY) / 2.0,
				(this.endZ + this.mobZ) / 2.0
			);
			return pos.closerToCenterThan(mid, (double) (this.nodeCount - this.nextNodeIndex));
		}

		@Override
		public void pwt$onNavigationTicked() {
		}
	}

	@Test
	void regionCoordAndPackRegionNegativeBoundaries() {
		assertEquals(-2, SpatialNavigationIndex.toRegionCoord(-65));
		assertEquals(-1, SpatialNavigationIndex.toRegionCoord(-64));
		assertEquals(-1, SpatialNavigationIndex.toRegionCoord(-1));
		assertEquals(0, SpatialNavigationIndex.toRegionCoord(0));
		assertEquals(0, SpatialNavigationIndex.toRegionCoord(63));
		assertEquals(1, SpatialNavigationIndex.toRegionCoord(64));

		long negNeg = SpatialNavigationIndex.packRegion(-1, -1);
		long zeroNeg = SpatialNavigationIndex.packRegion(0, -1);
		long negZero = SpatialNavigationIndex.packRegion(-1, 0);
		long zeroZero = SpatialNavigationIndex.packRegion(0, 0);

		assertNotEquals(negNeg, zeroNeg);
		assertNotEquals(negNeg, negZero);
		assertNotEquals(negNeg, zeroZero);
		assertNotEquals(zeroNeg, negZero);
		assertNotEquals(zeroNeg, zeroZero);
		assertNotEquals(negZero, zeroZero);
	}

	@Test
	void crossRegionPathHitsBothSidesAndCleansEmptyBucketsOnRemove() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		// Path straddling the x=0, z=0 region boundary (-10,-10) -> (10,10)
		FakeNavigation nav = new FakeNavigation()
			.setMobPos(-10.5, 64.0, -10.5)
			.setPath(10, 64, 10, 30, 0);

		index.update(nav);
		assertTrue(nav.pwt$isIndexed());
		assertFalse(nav.pwt$isGlobalOverflow());
		assertTrue(index.getBucketCount() >= 4, "Should span at least 4 regions around origin");
		assertTrue(index.containsInBucket(-1, -1, nav));
		assertTrue(index.containsInBucket(0, 0, nav));

		// Block updates on both negative and positive sides of origin should hit
		List<FakeNavigation> hitNeg = new ArrayList<>();
		index.collectAffected(new BlockPos(-5, 64, -5), hitNeg);
		assertEquals(List.of(nav), hitNeg);

		List<FakeNavigation> hitPos = new ArrayList<>();
		index.collectAffected(new BlockPos(5, 64, 5), hitPos);
		assertEquals(List.of(nav), hitPos);

		// Distant world-eater block update should return empty without hitting
		List<FakeNavigation> miss = new ArrayList<>();
		index.collectAffected(new BlockPos(500, 64, -500), miss);
		assertTrue(miss.isEmpty());

		// Remove / unregister cleans up all empty buckets
		index.remove(nav);
		assertFalse(nav.pwt$isIndexed());
		assertEquals(0, index.getBucketCount());
		assertEquals(0, index.getGlobalCount());
	}

	@Test
	void longPathUsesGlobalOverflowAndCleansUpOnStop() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		// Path spanning > 9 regions (e.g., 300 blocks across X and Z)
		FakeNavigation longNav = new FakeNavigation()
			.setMobPos(0.5, 64.0, 0.5)
			.setPath(300, 64, 300, 450, 0);

		index.update(longNav);
		assertTrue(longNav.pwt$isIndexed());
		assertTrue(longNav.pwt$isGlobalOverflow());
		assertTrue(index.containsInGlobal(longNav));
		assertEquals(0, index.getBucketCount());
		assertEquals(1, index.getGlobalCount());

		List<FakeNavigation> out = new ArrayList<>();
		index.collectAffected(new BlockPos(150, 64, 150), out);
		assertEquals(List.of(longNav), out);

		// Stopping path clears it from globalNavigations
		longNav.clearPath();
		index.update(longNav);
		assertFalse(longNav.pwt$isIndexed());
		assertFalse(longNav.pwt$isGlobalOverflow());
		assertEquals(0, index.getGlobalCount());
	}

	@Test
	void entityDriftBeyondMarginTriggersReinsert() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		FakeNavigation nav = new FakeNavigation()
			.setMobPos(10.0, 64.0, 10.0)
			.setPath(20, 64, 10, 15, 0);

		index.update(nav);
		int initialMaxRx = nav.pwt$getMaxRx();

		// Push mob far away beyond DRIFT_MARGIN (16 blocks) into another region
		nav.setMobPos(200.0, 64.0, 10.0);
		index.checkDriftAndReinsert(nav);

		assertTrue(nav.pwt$isIndexed());
		assertTrue(nav.pwt$getMaxRx() > initialMaxRx || nav.pwt$isGlobalOverflow());

		// Midpoint is now (20 + 200)/2 = 110, radius 15 -> block at (110, 64, 10) must be found
		List<FakeNavigation> out = new ArrayList<>();
		index.collectAffected(new BlockPos(110, 64, 10), out);
		assertEquals(List.of(nav), out);
	}

	@Test
	void randomizedFullParityAgainstVanillaScan() {
		Random random = new Random(2612026L);
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		List<FakeNavigation> allNavs = new ArrayList<>();

		for (int i = 0; i < 200; i++) {
			double mx = random.nextDouble() * 1000.0 - 500.0;
			double my = random.nextDouble() * 120.0 - 30.0;
			double mz = random.nextDouble() * 1000.0 - 500.0;
			int dx = random.nextInt(260) - 130;
			int dz = random.nextInt(260) - 130;
			int endX = (int) Math.floor(mx) + dx;
			int endY = (int) Math.floor(my) + random.nextInt(21) - 10;
			int endZ = (int) Math.floor(mz) + dz;
			int nodeCount = Math.max(1, (int) Math.hypot(dx, dz) + random.nextInt(25));
			int nextIdx = random.nextInt(nodeCount);

			FakeNavigation nav = new FakeNavigation()
				.setMobPos(mx, my, mz)
				.setPath(endX, endY, endZ, nodeCount, nextIdx);
			allNavs.add(nav);
			index.update(nav);
		}

		// Simulate mob movement & drift checks
		for (FakeNavigation nav : allNavs) {
			nav.setMobPos(
				nav.pwt$getMobX() + random.nextDouble() * 40.0 - 20.0,
				nav.mobY,
				nav.pwt$getMobZ() + random.nextDouble() * 40.0 - 20.0
			);
			index.checkDriftAndReinsert(nav);
		}

		// Compare spatial index against brute-force vanilla scan across 1,000 random block updates
		for (int q = 0; q < 1000; q++) {
			BlockPos pos = new BlockPos(
				random.nextInt(1200) - 600,
				random.nextInt(160) - 40,
				random.nextInt(1200) - 600
			);
			List<FakeNavigation> spatialOut = new ArrayList<>();
			index.collectAffected(pos, spatialOut);

			// Verify no duplicates
			Set<FakeNavigation> spatialSet = new HashSet<>(spatialOut);
			assertEquals(spatialOut.size(), spatialSet.size(), "Duplicate entry in spatial query at " + pos);

			// Brute-force vanilla scan
			Set<FakeNavigation> vanillaSet = new HashSet<>();
			for (FakeNavigation nav : allNavs) {
				if (nav.pwt$shouldRecomputePath(pos)) {
					vanillaSet.add(nav);
				}
			}

			assertEquals(vanillaSet, spatialSet, "Parity mismatch at " + pos);
		}

		// Unregister all and confirm zero leaked buckets or global entries
		for (FakeNavigation nav : allNavs) {
			nav.pwt$setRegisteredInWorld(false);
			index.update(nav);
		}
		assertEquals(0, index.getBucketCount());
		assertEquals(0, index.getGlobalCount());
	}

	@Test
	void transitionsBetweenGlobalOverflowAndRegionalBuckets() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		FakeNavigation nav = new FakeNavigation()
			.setMobPos(0.5, 64.0, 0.5)
			.setPath(300, 64, 300, 450, 0);

		// Long path -> global overflow
		index.update(nav);
		assertTrue(nav.pwt$isGlobalOverflow());
		assertEquals(1, index.getGlobalCount());
		assertEquals(0, index.getBucketCount());

		// Short path -> migrates back to regional buckets and removes from global overflow
		nav.setPath(10, 64, 10, 15, 0);
		index.update(nav);
		assertFalse(nav.pwt$isGlobalOverflow());
		assertEquals(0, index.getGlobalCount());
		assertTrue(index.getBucketCount() > 0);

		List<FakeNavigation> out = new ArrayList<>();
		index.collectAffected(new BlockPos(5, 64, 5), out);
		assertEquals(List.of(nav), out);

		// Long path again -> migrates back to global overflow and cleans buckets
		nav.setPath(300, 64, 300, 450, 0);
		index.update(nav);
		assertTrue(nav.pwt$isGlobalOverflow());
		assertEquals(1, index.getGlobalCount());
		assertEquals(0, index.getBucketCount());
	}

	@Test
	void largeWorldBorderNegativeCoordinatesParity() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		int border = 29_999_900;
		FakeNavigation negNav = new FakeNavigation()
			.setMobPos(-border - 0.5, 64.0, -border - 0.5)
			.setPath(-border + 20, 64, -border + 20, 35, 0);
		FakeNavigation posNav = new FakeNavigation()
			.setMobPos(border + 0.5, 64.0, border + 0.5)
			.setPath(border - 20, 64, border - 20, 35, 0);

		index.update(negNav);
		index.update(posNav);
		assertFalse(negNav.pwt$isGlobalOverflow());
		assertFalse(posNav.pwt$isGlobalOverflow());

		List<FakeNavigation> negOut = new ArrayList<>();
		index.collectAffected(new BlockPos(-border + 10, 64, -border + 10), negOut);
		assertEquals(List.of(negNav), negOut);

		List<FakeNavigation> posOut = new ArrayList<>();
		index.collectAffected(new BlockPos(border - 10, 64, border - 10), posOut);
		assertEquals(List.of(posNav), posOut);

		index.remove(negNav);
		index.remove(posNav);
		assertEquals(0, index.getBucketCount());
		assertEquals(0, index.getGlobalCount());
	}

	@Test
	void globalOverflowRemainsAccurateAfterLargeSpikeAndShrink() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		List<FakeNavigation> navs = new ArrayList<>();
		for (int i = 0; i < 200; i++) {
			FakeNavigation nav = new FakeNavigation()
				.setMobPos(i, 64.0, i)
				.setPath(i + 300, 64, i + 300, 450, 0);
			navs.add(nav);
			index.update(nav);
		}
		assertEquals(200, index.getGlobalCount());

		// Remove 195 entries to trigger peak-based trim on globalNavigations
		for (int i = 0; i < 195; i++) {
			index.remove(navs.get(i));
		}
		assertEquals(5, index.getGlobalCount());

		List<FakeNavigation> remaining = navs.subList(195, 200);
		List<FakeNavigation> out = new ArrayList<>();
		index.collectAffected(new BlockPos(347, 64, 347), out);
		assertEquals(new HashSet<>(remaining), new HashSet<>(out));

		// Remove remaining 5 entries to trigger empty trim
		for (FakeNavigation nav : remaining) {
			index.remove(nav);
		}
		assertEquals(0, index.getGlobalCount());
		assertEquals(0, index.getBucketCount());
		assertTrue(index.isEmpty());
	}

	@Test
	void ridingMobAndDelayedRecomputationEntriesAreExcludedFromSpatialIndex() {
		SpatialNavigationIndex<FakeNavigation> index = new SpatialNavigationIndex<>();
		FakeNavigation nav = new FakeNavigation()
			.setMobPos(5.0, 64.0, 5.0)
			.setPath(15, 64, 5, 15, 0);

		index.update(nav);
		assertTrue(nav.pwt$isIndexed());
		assertFalse(index.isEmpty());

		// Riding another mob evicts from spatial index
		nav.ridingMob = true;
		index.update(nav);
		assertFalse(nav.pwt$isIndexed());
		assertTrue(index.isEmpty());

		// Dismounting restores into spatial index
		nav.ridingMob = false;
		index.update(nav);
		assertTrue(nav.pwt$isIndexed());

		// Delayed recomputation evicts from spatial index
		nav.hasDelayedRecomputation = true;
		index.update(nav);
		assertFalse(nav.pwt$isIndexed());
		assertTrue(index.isEmpty());
	}
}
