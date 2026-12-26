package pwt.carpet.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NavigationQueryTest {

	/**
	 * Minimal entity model mirroring vanilla {@code Entity}/{@code Mob} riding & delegation rules:
	 * <ul>
	 *     <li>Only {@link FakeMob} can be a controlling passenger of another {@link FakeMob}
	 *     (when {@code !vehicle.noAi && vehicle.firstPassenger == rider && rider.canControlVehicle}).</li>
	 *     <li>Non-mob vehicles ({@link FakeNonMobVehicle}, e.g. minecart/boat) NEVER delegate
	 *     {@code Mob.getNavigation()}, even if a boat reports a controlling passenger.</li>
	 * </ul>
	 */
	private static abstract class FakeEntity {
		FakeEntity vehicle;
		final List<FakeEntity> passengers = new ArrayList<>();

		FakeEntity getFirstPassenger() {
			return this.passengers.isEmpty() ? null : this.passengers.get(0);
		}

		FakeEntity getControllingPassenger() {
			return null;
		}

		FakeEntity getControlledVehicle() {
			if (this.vehicle != null && this.vehicle.getControllingPassenger() == this) {
				return this.vehicle;
			}
			return null;
		}

		void startRiding(FakeEntity target) {
			if (this.vehicle == target) {
				return;
			}
			if (this.vehicle != null) {
				stopRiding();
			}
			this.vehicle = target;
			target.passengers.add(this);
		}

		void stopRiding() {
			if (this.vehicle != null) {
				FakeEntity old = this.vehicle;
				this.vehicle = null;
				old.passengers.remove(this);
			}
		}

		void ejectPassengers() {
			for (int i = this.passengers.size() - 1; i >= 0; i--) {
				this.passengers.get(i).stopRiding();
			}
		}
	}

	private static final class FakeNonMobVehicle extends FakeEntity {
		private final boolean boatLike;

		FakeNonMobVehicle(boolean boatLike) {
			this.boatLike = boatLike;
		}

		@Override
		FakeEntity getControllingPassenger() {
			// Mirrors AbstractBoat returning its first passenger vs AbstractMinecart returning null
			return this.boatLike ? getFirstPassenger() : null;
		}
	}

	private static final class FakeMob extends FakeEntity {
		final FakeNav ownNav;
		boolean noAi;
		boolean canControlVehicle = true;
		int getNavigationCalls;

		FakeMob(double x, double y, double z) {
			this.ownNav = new FakeNav(this, x, y, z);
		}

		@Override
		FakeEntity getControllingPassenger() {
			FakeEntity first = getFirstPassenger();
			return !this.noAi && first instanceof FakeMob mob && mob.canControlVehicle ? mob : null;
		}

		FakeNav getNavigation() {
			this.getNavigationCalls++;
			FakeEntity controlled = getControlledVehicle();
			if (controlled instanceof FakeMob mobVehicle) {
				return mobVehicle.getNavigation();
			}
			return this.ownNav;
		}
	}

	private static final class FakeNav implements SpatialNavigationEntry {
		final FakeMob mob;
		private boolean indexed;
		private boolean globalOverflow;
		private boolean registeredInWorld;
		private int minRx;
		private int maxRx;
		private int minRz;
		private int maxRz;
		private int driftMinX;
		private int driftMaxX;
		private int driftMinZ;
		private int driftMaxZ;

		double x;
		double y;
		double z;
		boolean hasPath;
		boolean hasDelayedRecomputation;
		int endX;
		int endY;
		int endZ;
		int nodeCount;
		int nextNodeIndex;
		int shouldRecomputeCalls;

		FakeNav(FakeMob mob, double x, double y, double z) {
			this.mob = mob;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		void setPath(int endX, int endY, int endZ, int nodeCount, int nextNodeIndex) {
			this.hasPath = true;
			this.endX = endX;
			this.endY = endY;
			this.endZ = endZ;
			this.nodeCount = nodeCount;
			this.nextNodeIndex = nextNodeIndex;
		}

		void stop() {
			this.hasPath = false;
			this.nodeCount = 0;
			this.nextNodeIndex = 0;
		}

		void advanceToDone() {
			this.nextNodeIndex = this.nodeCount;
		}

		@Override public boolean pwt$isIndexed() { return this.indexed; }
		@Override public void pwt$setIndexed(boolean indexed) { this.indexed = indexed; }
		@Override public boolean pwt$isGlobalOverflow() { return this.globalOverflow; }
		@Override public void pwt$setGlobalOverflow(boolean global) { this.globalOverflow = global; }
		@Override public int pwt$getMinRx() { return this.minRx; }
		@Override public int pwt$getMaxRx() { return this.maxRx; }
		@Override public int pwt$getMinRz() { return this.minRz; }
		@Override public int pwt$getMaxRz() { return this.maxRz; }
		@Override public void pwt$setRegionBounds(int minRx, int maxRx, int minRz, int maxRz) {
			this.minRx = minRx; this.maxRx = maxRx; this.minRz = minRz; this.maxRz = maxRz;
		}
		@Override public int pwt$getDriftMinX() { return this.driftMinX; }
		@Override public int pwt$getDriftMaxX() { return this.driftMaxX; }
		@Override public int pwt$getDriftMinZ() { return this.driftMinZ; }
		@Override public int pwt$getDriftMaxZ() { return this.driftMaxZ; }
		@Override public void pwt$setDriftBounds(int minX, int maxX, int minZ, int maxZ) {
			this.driftMinX = minX; this.driftMaxX = maxX; this.driftMinZ = minZ; this.driftMaxZ = maxZ;
		}
		@Override public boolean pwt$isRegisteredInWorld() { return this.registeredInWorld; }
		@Override public void pwt$setRegisteredInWorld(boolean registered) { this.registeredInWorld = registered; }
		@Override public boolean pwt$isRidingMob() { return this.mob.vehicle instanceof FakeMob; }
		@Override public boolean pwt$hasActivePath() {
			return !this.hasDelayedRecomputation
				&& this.hasPath
				&& this.nodeCount > 0
				&& this.nextNodeIndex < this.nodeCount;
		}
		@Override public double pwt$getMobX() { return this.x; }
		@Override public double pwt$getMobZ() { return this.z; }
		@Override public int pwt$getPathEndX() { return this.endX; }
		@Override public int pwt$getPathEndZ() { return this.endZ; }
		@Override public int pwt$getPathMaxRadius() { return this.nodeCount; }

		@Override
		public boolean pwt$shouldRecomputePath(BlockPos pos) {
			this.shouldRecomputeCalls++;
			if (this.hasDelayedRecomputation || !this.hasPath || this.nodeCount <= 0 || this.nextNodeIndex >= this.nodeCount) {
				return false;
			}
			Vec3 mid = new Vec3(
				(this.endX + this.x) / 2.0,
				(this.endY + this.y) / 2.0,
				(this.endZ + this.z) / 2.0
			);
			return pos.closerToCenterThan(mid, (double) (this.nodeCount - this.nextNodeIndex));
		}

		@Override
		public void pwt$onNavigationTicked() {
		}
	}

	/**
	 * Lightweight ServerLevel simulator wiring {@link NavigationTracker} identically to the Mixins.
	 */
	private static final class FakeWorld {
		final Set<FakeMob> navigatingMobs = Collections.newSetFromMap(new IdentityHashMap<>());
		final NavigationTracker<FakeMob, FakeNav> tracker = new NavigationTracker<>(
			new NavigationTracker.Host<>() {
				@Override public boolean isRidingMob(FakeMob mob) { return mob.vehicle instanceof FakeMob; }
				@Override public FakeNav getOwnNavigation(FakeMob mob) { return mob.ownNav; }
				@Override public FakeNav getEffectiveNavigation(FakeMob mob) { return mob.getNavigation(); }
			}
		);

		FakeWorld() {
			this.tracker.getIndex().setSynced(true);
		}

		void track(FakeMob mob) {
			this.navigatingMobs.add(mob);
			this.tracker.onMobTrackingStart(mob, mob.ownNav);
		}

		void untrack(FakeMob mob) {
			this.navigatingMobs.remove(mob);
			this.tracker.onMobTrackingEnd(mob, mob.ownNav);
		}

		void mount(FakeMob rider, FakeEntity vehicle) {
			rider.startRiding(vehicle);
			this.tracker.refreshRider(rider, this.navigatingMobs.contains(rider));
		}

		void dismount(FakeMob rider) {
			rider.stopRiding();
			this.tracker.refreshRider(rider, this.navigatingMobs.contains(rider));
		}

		void killOrRemoveVehicle(FakeEntity vehicle) {
			// Mirrors Entity.setRemoved() calling stopRiding() on every passenger before untracking
			List<FakeEntity> snapshot = new ArrayList<>(vehicle.passengers);
			for (FakeEntity passenger : snapshot) {
				passenger.stopRiding();
				if (passenger instanceof FakeMob mob) {
					this.tracker.refreshRider(mob, this.navigatingMobs.contains(mob));
				}
			}
			if (vehicle instanceof FakeMob mobVehicle) {
				untrack(mobVehicle);
			}
		}

		void syncPath(FakeMob mob) {
			this.tracker.getIndex().update(mob.ownNav);
		}

		List<FakeNav> vanillaCollect(BlockPos pos) {
			List<FakeNav> expected = new ArrayList<>();
			for (FakeMob mob : this.navigatingMobs) {
				FakeNav nav = mob.getNavigation();
				if (nav.pwt$shouldRecomputePath(pos)) {
					expected.add(nav);
				}
			}
			return expected;
		}
	}

	@Test
	void mobsInMinecartsAndBoatsNeverEnterDelegatedAndAvoidExtraTraversal() {
		FakeWorld world = new FakeWorld();
		List<FakeMob> riders = new ArrayList<>();

		// Simulate Shulker farm: 445 endermites/snow golems in minecarts + 50 mobs in boats
		for (int i = 0; i < 495; i++) {
			FakeMob mob = new FakeMob(10.5, 64.0, 10.5);
			FakeNonMobVehicle vehicle = new FakeNonMobVehicle(i >= 445);
			world.track(mob);
			world.mount(mob, vehicle);
			riders.add(mob);
		}

		assertEquals(0, world.tracker.getMobVehicleRiderCount());
		assertTrue(world.tracker.isEmpty());

		// Trigger 100 block updates -> isEmpty() short-circuit and collectAffected() both avoid scanning
		BlockPos pos = new BlockPos(10, 64, 10);
		List<FakeNav> out = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			assertTrue(world.tracker.isEmpty());
			world.tracker.collectAffected(pos, out);
		}
		assertTrue(out.isEmpty());
		for (FakeMob mob : riders) {
			assertEquals(0, mob.getNavigationCalls, "Non-mob vehicle riders must never call getNavigation()");
			assertEquals(0, mob.ownNav.shouldRecomputeCalls, "Idle minecart/boat mobs must never be scanned");
		}

		// Even if one minecart mob DOES start an active path, it uses spatial index directly without getNavigation()
		FakeMob activeGolem = riders.get(0);
		activeGolem.ownNav.setPath(16, 64, 10, 10, 0);
		world.syncPath(activeGolem);
		assertEquals(0, world.tracker.getMobVehicleRiderCount());
		assertFalse(world.tracker.isEmpty());
		assertTrue(activeGolem.ownNav.pwt$isIndexed());

		out.clear();
		world.tracker.collectAffected(new BlockPos(13, 64, 10), out);
		assertEquals(List.of(activeGolem.ownNav), out);
		assertEquals(0, activeGolem.getNavigationCalls, "Indexed minecart mob must bypass Mob.getNavigation()");
	}

	@Test
	void mobRidingMobDelegatesNavigationAndTriggersRecomputeOnPathChange() {
		FakeWorld world = new FakeWorld();
		FakeMob horse = new FakeMob(0.5, 64.0, 0.5);
		FakeMob skeleton = new FakeMob(0.5, 65.0, 0.5);
		horse.ownNav.setPath(12, 64, 0, 12, 0);
		// Give skeleton a stale own path far from horse's path sphere: vanilla ignores it while skeleton controls horse
		skeleton.ownNav.setPath(0, 64, 60, 20, 0);

		world.track(horse);
		world.track(skeleton);
		world.mount(skeleton, horse);

		assertEquals(1, world.tracker.getMobVehicleRiderCount());
		assertTrue(world.tracker.isTrackedMobVehicleRider(skeleton));
		assertFalse(skeleton.ownNav.pwt$isIndexed(), "Mob-vehicle rider's own nav must be excluded from spatial index");
		assertTrue(horse.ownNav.pwt$isIndexed());

		// Block update on horse's path hits horse.ownNav TWICE (once for horse, once for skeleton delegating to horse)
		BlockPos horsePathPos = new BlockPos(6, 64, 0);
		List<FakeNav> actual = new ArrayList<>();
		world.tracker.collectAffected(horsePathPos, actual);
		assertEquals(List.of(horse.ownNav, horse.ownNav), actual);

		// Block update on skeleton's stale own path (midpoint z=30, radius 20) must NOT trigger while skeleton controls horse
		BlockPos skeletonStalePos = new BlockPos(0, 64, 30);
		actual.clear();
		world.tracker.collectAffected(skeletonStalePos, actual);
		assertTrue(actual.isEmpty());

		// Dynamic NoAI toggle on horse causes skeleton to stop controlling horse and fall back to skeleton.ownNav
		horse.noAi = true;
		actual.clear();
		world.tracker.collectAffected(skeletonStalePos, actual);
		assertEquals(List.of(skeleton.ownNav), actual);

		// Untracked mob mount still delegates when rider is tracked
		FakeMob untrackedChicken = new FakeMob(50.5, 64.0, 50.5);
		untrackedChicken.ownNav.setPath(60, 64, 50, 15, 0);
		FakeMob babyZombie = new FakeMob(50.5, 64.5, 50.5);
		world.track(babyZombie);
		world.mount(babyZombie, untrackedChicken);

		actual.clear();
		world.tracker.collectAffected(new BlockPos(55, 64, 50), actual);
		assertEquals(List.of(untrackedChicken.ownNav), actual);
	}

	@Test
	void dynamicMountDismountVehicleDeathAndUntrackLeaveZeroResidualsOrMisses() {
		FakeWorld world = new FakeWorld();
		FakeMob mount = new FakeMob(0.5, 64.0, 0.5);
		FakeMob rider1 = new FakeMob(0.5, 64.0, 0.5);
		FakeMob rider2 = new FakeMob(0.5, 64.0, 0.5);
		FakeNonMobVehicle minecart = new FakeNonMobVehicle(false);

		mount.ownNav.setPath(60, 64, 0, 15, 0);
		rider1.ownNav.setPath(0, 64, 60, 15, 0);
		rider2.ownNav.setPath(-60, 64, 0, 15, 0);

		world.track(mount);
		world.track(rider1);
		world.track(rider2);

		// Both riders mount the same Mob (e.g., camel): rider1 controls mount, rider2 uses own path
		world.mount(rider1, mount);
		world.mount(rider2, mount);
		assertEquals(2, world.tracker.getMobVehicleRiderCount());
		assertFalse(rider1.ownNav.pwt$isIndexed());
		assertFalse(rider2.ownNav.pwt$isIndexed());

		List<FakeNav> actual = new ArrayList<>();
		world.tracker.collectAffected(new BlockPos(-30, 64, 0), actual);
		assertEquals(List.of(rider2.ownNav), actual);

		// Rider1 dismounts -> rider1's own active path immediately returns to spatial index;
		// rider2 is promoted to first passenger and now delegates to mount!
		world.dismount(rider1);
		assertEquals(1, world.tracker.getMobVehicleRiderCount());
		assertFalse(world.tracker.isTrackedMobVehicleRider(rider1));
		assertTrue(rider1.ownNav.pwt$isIndexed());

		actual.clear();
		world.tracker.collectAffected(new BlockPos(0, 64, 30), actual);
		assertEquals(List.of(rider1.ownNav), actual);

		actual.clear();
		world.tracker.collectAffected(new BlockPos(30, 64, 0), actual);
		assertEquals(List.of(mount.ownNav, mount.ownNav), actual);

		// Rider2 transfers directly from Mob mount onto a Minecart
		world.mount(rider2, minecart);
		assertEquals(0, world.tracker.getMobVehicleRiderCount());
		assertTrue(rider2.ownNav.pwt$isIndexed());

		// Remount rider2 onto mount, then kill/remove mount -> rider2 cleanly returns to spatial index, 0 leaks
		world.mount(rider2, mount);
		assertEquals(1, world.tracker.getMobVehicleRiderCount());
		world.killOrRemoveVehicle(mount);
		assertEquals(0, world.tracker.getMobVehicleRiderCount());
		assertFalse(mount.ownNav.pwt$isIndexed());
		assertTrue(rider2.ownNav.pwt$isIndexed());

		actual.clear();
		world.tracker.collectAffected(new BlockPos(-30, 64, 0), actual);
		assertEquals(List.of(rider2.ownNav), actual);

		// Untrack remaining mobs -> zero buckets, zero riders
		world.untrack(rider1);
		world.untrack(rider2);
		assertTrue(world.tracker.isEmpty());
		assertEquals(0, world.tracker.getIndex().getBucketCount());
		assertEquals(0, world.tracker.getIndex().getGlobalCount());
		assertEquals(0, world.tracker.getMobVehicleRiderCount());
	}

	@Test
	void pathLifecycleNullActiveDelayedDoneAndStopStaysInSync() {
		FakeWorld world = new FakeWorld();
		FakeMob mob = new FakeMob(10.5, 64.0, 10.5);
		world.track(mob);

		// 1. null path -> not indexed
		assertFalse(mob.ownNav.pwt$isIndexed());
		assertTrue(world.tracker.isEmpty());

		// 2. active path -> indexed and hits
		mob.ownNav.setPath(20, 64, 10, 15, 0);
		world.syncPath(mob);
		assertTrue(mob.ownNav.pwt$isIndexed());

		BlockPos pos = new BlockPos(15, 64, 10);
		List<FakeNav> out = new ArrayList<>();
		world.tracker.collectAffected(pos, out);
		assertEquals(List.of(mob.ownNav), out);

		// 3. delayed recomputation -> immediately evicted from spatial index during 20-tick cooldown
		mob.ownNav.hasDelayedRecomputation = true;
		world.syncPath(mob);
		assertFalse(mob.ownNav.pwt$isIndexed());
		assertTrue(world.tracker.isEmpty());

		int callsBefore = mob.ownNav.shouldRecomputeCalls;
		out.clear();
		world.tracker.collectAffected(pos, out);
		assertTrue(out.isEmpty());
		assertEquals(callsBefore, mob.ownNav.shouldRecomputeCalls, "Delayed nav must not be scanned");

		// 4. recomputation completes -> re-indexed automatically
		mob.ownNav.hasDelayedRecomputation = false;
		world.syncPath(mob);
		assertTrue(mob.ownNav.pwt$isIndexed());

		// 5. path reaches done -> evicted on sync/tick
		mob.ownNav.advanceToDone();
		world.syncPath(mob);
		assertFalse(mob.ownNav.pwt$isIndexed());
		assertTrue(world.tracker.isEmpty());

		// 6. new active path then stop() -> evicted cleanly
		mob.ownNav.setPath(22, 64, 10, 15, 0);
		world.syncPath(mob);
		assertTrue(mob.ownNav.pwt$isIndexed());

		mob.ownNav.stop();
		world.syncPath(mob);
		assertFalse(mob.ownNav.pwt$isIndexed());
		assertEquals(0, world.tracker.getIndex().getBucketCount());
		assertTrue(world.tracker.isEmpty());
	}

	@Test
	void emptyShortCircuitTracksActivePathsAndMobVehicleRiders() {
		FakeWorld world = new FakeWorld();
		BlockPos pos = new BlockPos(10, 64, 5);
		List<FakeNav> out = new ArrayList<>();

		// Empty world -> isEmpty() short-circuits immediately
		assertTrue(world.tracker.isEmpty());

		// Tracked idle mobs (on foot and in minecart) keep tracker empty
		FakeMob idleMob = new FakeMob(5.5, 64.0, 5.5);
		FakeMob minecartMob = new FakeMob(6.5, 64.0, 5.5);
		world.track(idleMob);
		world.track(minecartMob);
		world.mount(minecartMob, new FakeNonMobVehicle(false));
		assertTrue(world.tracker.isEmpty());

		world.tracker.collectAffected(pos, out);
		assertTrue(out.isEmpty());
		assertEquals(0, idleMob.ownNav.shouldRecomputeCalls);
		assertEquals(0, minecartMob.getNavigationCalls);

		// Mob riding an untracked mob with an active path -> isEmpty() MUST be false
		FakeMob untrackedMount = new FakeMob(5.5, 64.0, 5.5);
		untrackedMount.ownNav.setPath(15, 64, 5, 15, 0);
		world.mount(idleMob, untrackedMount);
		assertTrue(world.tracker.getIndex().isEmpty());
		assertFalse(world.tracker.isEmpty(), "Mob-vehicle rider must prevent empty short-circuit");

		world.tracker.collectAffected(pos, out);
		assertEquals(List.of(untrackedMount.ownNav), out);

		// Dismounting returns tracker to empty
		world.dismount(idleMob);
		assertTrue(world.tracker.isEmpty());

		// Active own path makes tracker non-empty and hits via collectAffected
		idleMob.ownNav.setPath(15, 64, 5, 15, 0);
		world.syncPath(idleMob);
		assertFalse(world.tracker.isEmpty());

		out.clear();
		world.tracker.collectAffected(pos, out);
		assertEquals(List.of(idleMob.ownNav), out);

		// Stopping path restores empty state for early short-circuit
		idleMob.ownNav.stop();
		world.syncPath(idleMob);
		assertTrue(world.tracker.isEmpty());
	}

	@Test
	void randomizedMultiLevelRidingAndLifecycleMatchesVanillaExactly() {
		Random random = new Random(26122026L);
		for (int trial = 0; trial < 200; trial++) {
			FakeWorld world = new FakeWorld();
			List<FakeMob> mobs = new ArrayList<>();
			List<FakeNonMobVehicle> nonMobVehicles = new ArrayList<>();

			int mobCount = 5 + random.nextInt(25);
			for (int i = 0; i < mobCount; i++) {
				FakeMob mob = new FakeMob(
					random.nextDouble() * 120.0 - 60.0,
					64.0,
					random.nextDouble() * 120.0 - 60.0
				);
				mob.noAi = random.nextInt(5) == 0;
				mob.canControlVehicle = random.nextInt(5) != 0;
				if (random.nextBoolean()) {
					mob.ownNav.setPath(
						(int) mob.ownNav.x + random.nextInt(40) - 20,
						64,
						(int) mob.ownNav.z + random.nextInt(40) - 20,
						1 + random.nextInt(30),
						0
					);
					mob.ownNav.hasDelayedRecomputation = random.nextInt(4) == 0;
				}
				mobs.add(mob);
				if (random.nextInt(6) != 0) {
					world.track(mob);
				}
			}
			for (int i = 0; i < 6; i++) {
				nonMobVehicles.add(new FakeNonMobVehicle(random.nextBoolean()));
			}

			// Apply random dynamic mutations (mount, dismount, rebuild, path changes, vehicle deaths)
			for (int step = 0; step < 30; step++) {
				FakeMob mob = mobs.get(random.nextInt(mobs.size()));
				int op = random.nextInt(7);
				switch (op) {
					case 0 -> {
						// Mount non-mob vehicle (minecart/boat)
						FakeNonMobVehicle vehicle = nonMobVehicles.get(random.nextInt(nonMobVehicles.size()));
						world.mount(mob, vehicle);
					}
					case 1 -> {
						// Mount another mob (avoiding cycles)
						FakeMob candidate = mobs.get(random.nextInt(mobs.size()));
						if (!isAncestorOrSelf(candidate, mob)) {
							world.mount(mob, candidate);
						}
					}
					case 2 -> world.dismount(mob);
					case 3 -> {
						if (random.nextBoolean()) {
							mob.ownNav.setPath(
								(int) mob.ownNav.x + random.nextInt(50) - 25,
								64,
								(int) mob.ownNav.z + random.nextInt(50) - 25,
								1 + random.nextInt(35),
								0
							);
							mob.ownNav.hasDelayedRecomputation = random.nextInt(4) == 0;
						} else {
							mob.ownNav.stop();
						}
						world.syncPath(mob);
					}
					case 4 -> mob.noAi = !mob.noAi;
					case 5 -> world.killOrRemoveVehicle(mob);
					case 6 -> {
						if (world.navigatingMobs.contains(mob)) {
							world.untrack(mob);
						} else {
							world.track(mob);
						}
					}
				}
			}

			// Verify rebuild produces identical state too
			if (trial % 4 == 0) {
				world.tracker.rebuild(world.navigatingMobs);
			}

			// Assert disjoint invariant: no mob riding a non-mob is in mobVehicleRiders
			for (FakeMob mob : mobs) {
				boolean expectedRider = world.navigatingMobs.contains(mob) && mob.vehicle instanceof FakeMob;
				assertEquals(expectedRider, world.tracker.isTrackedMobVehicleRider(mob));
				if (expectedRider) {
					assertFalse(mob.ownNav.pwt$isIndexed());
				}
			}

			// Compare against brute-force vanilla scan across random block positions
			for (int q = 0; q < 10; q++) {
				BlockPos pos = new BlockPos(
					random.nextInt(140) - 70,
					64,
					random.nextInt(140) - 70
				);
				List<FakeNav> actual = new ArrayList<>();
				world.tracker.collectAffected(pos, actual);
				List<FakeNav> expected = world.vanillaCollect(pos);
				assertEquals(
					-1,
					NavigationQuery.firstDifference(actual, expected),
					"Vanilla parity mismatch on trial " + trial + " at " + pos
				);
			}
		}
	}

	private static boolean isAncestorOrSelf(FakeEntity candidate, FakeEntity rider) {
		for (FakeEntity cur = candidate; cur != null; cur = cur.vehicle) {
			if (cur == rider) {
				return true;
			}
		}
		return false;
	}

	@Test
	void comparesIdentityAndRepetitionsIgnoringOrder() {
		String a = new String("a");
		String b = new String("a");
		assertEquals(-1, NavigationQuery.firstDifference(List.of(a, b), List.of(b, a)));
		assertEquals(0, NavigationQuery.firstDifference(List.of(a, a), List.of(b, a)));
		assertEquals(1, NavigationQuery.firstDifference(List.of(a), List.of(a, a)));
		assertEquals(1, NavigationQuery.firstDifference(List.of(a, a), List.of(a)));
		assertEquals(-1, NavigationQuery.firstDifference(List.of(a, a), List.of(a, a)));
	}

	@Test
	void limiterRecoversAfterTwentyTicksAndClockReset() {
		VerificationLogLimiter limiter = new VerificationLogLimiter();
		for (int i = 0; i < 10; i++) assertTrue(limiter.allow(500));
		assertFalse(limiter.allow(519));
		assertTrue(limiter.allow(520));
		assertTrue(limiter.allow(1));
	}
}
