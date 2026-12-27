package pwt.carpet.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Coordinates the disjoint partition of tracked mobs for a single dimension:
 * <ul>
 *     <li>Mobs NOT riding another {@code Mob} (including mobs on foot or riding non-{@code Mob}
 *     vehicles such as minecarts and boats) have their own active {@code PathNavigation} indexed
 *     in {@link SpatialNavigationIndex}. Because vanilla {@code Mob.getNavigation()} only delegates
 *     when {@code getControlledVehicle() instanceof Mob}, their effective navigation is guaranteed
 *     to be their own {@code navigation} field without any vehicle checks on the query hot path.</li>
 *     <li>Mobs riding another {@code Mob} (e.g., spider/chicken/horse jockeys) are tracked in
 *     {@code mobVehicleRiders} and excluded from {@link SpatialNavigationIndex}, preserving 100%
 *     vanilla delegation semantics across dynamic passenger reordering, {@code NoAI} toggles,
 *     multi-level mob stacks, and untracked mounts.</li>
 * </ul>
 */
public final class NavigationTracker<M, E extends SpatialNavigationEntry> {
	public interface Host<M, E extends SpatialNavigationEntry> {
		boolean isRidingMob(M mob);

		@Nullable
		E getOwnNavigation(M mob);

		@Nullable
		E getEffectiveNavigation(M mob);

		@Nullable
		M getOwnerMob(E nav);
	}

	private static final Host<Mob, SpatialNavigationEntry> SERVER_LEVEL_HOST = new Host<>() {
		@Override
		public boolean isRidingMob(Mob mob) {
			return mob.getVehicle() instanceof Mob;
		}

		@Override
		@Nullable
		public SpatialNavigationEntry getOwnNavigation(Mob mob) {
			return (SpatialNavigationEntry) ((SpatialNavigationMob) mob).pwt$getOwnNavigation();
		}

		@Override
		@Nullable
		public SpatialNavigationEntry getEffectiveNavigation(Mob mob) {
			return (SpatialNavigationEntry) mob.getNavigation();
		}

		@Override
		@Nullable
		public Mob getOwnerMob(SpatialNavigationEntry nav) {
			return (Mob) nav.pwt$getOwnerMob();
		}
	};

	private final SpatialNavigationIndex<E> index;
	private final DenseReferenceSet<M> mobVehicleRiders = new DenseReferenceSet<>();
	private final Host<M, E> host;

	public static NavigationTracker<Mob, SpatialNavigationEntry> forServerLevel() {
		return new NavigationTracker<>(SERVER_LEVEL_HOST);
	}

	public NavigationTracker(Host<M, E> host) {
		this(new SpatialNavigationIndex<>(), host);
	}

	public NavigationTracker(SpatialNavigationIndex<E> index, Host<M, E> host) {
		this.index = index;
		this.host = host;
	}

	public SpatialNavigationIndex<E> getIndex() {
		return this.index;
	}

	public boolean isSynced() {
		return this.index.isSynced();
	}

	public boolean isEmpty() {
		return this.index.isEmpty() && this.mobVehicleRiders.isEmpty();
	}

	public int getMobVehicleRiderCount() {
		return this.mobVehicleRiders.size();
	}

	public boolean isTrackedMobVehicleRider(M mob) {
		return this.mobVehicleRiders.contains(mob);
	}

	public void onMobTrackingStart(M mob, @Nullable E ownNav) {
		if (ownNav != null) {
			ownNav.pwt$setRegisteredInWorld(true);
		}
		if (!this.index.isSynced()) {
			return;
		}
		if (this.host.isRidingMob(mob)) {
			this.mobVehicleRiders.add(mob);
			if (ownNav != null) {
				this.index.remove(ownNav);
			}
		} else {
			if (!this.mobVehicleRiders.isEmpty()) {
				this.mobVehicleRiders.remove(mob);
			}
			if (ownNav != null) {
				this.index.update(ownNav);
			}
		}
	}

	public void onMobTrackingEnd(M mob, @Nullable E ownNav) {
		if (ownNav != null) {
			ownNav.pwt$setRegisteredInWorld(false);
		}
		if (!this.mobVehicleRiders.isEmpty()) {
			this.mobVehicleRiders.remove(mob);
		}
		if (ownNav != null) {
			this.index.remove(ownNav);
		}
	}

	public void refreshRider(M mob, boolean tracked) {
		if (!this.index.isSynced()) {
			return;
		}
		if (tracked && this.host.isRidingMob(mob)) {
			this.mobVehicleRiders.add(mob);
			E ownNav = this.host.getOwnNavigation(mob);
			if (ownNav != null) {
				this.index.remove(ownNav);
			}
		} else if (!this.mobVehicleRiders.isEmpty() && this.mobVehicleRiders.remove(mob)) {
			E ownNav = this.host.getOwnNavigation(mob);
			if (ownNav != null) {
				this.index.update(ownNav);
			}
		}
	}

	public void rebuild(Iterable<M> trackedMobs) {
		this.index.clear();
		this.mobVehicleRiders.clear();
		this.index.setSynced(true);
		for (M mob : trackedMobs) {
			E ownNav = this.host.getOwnNavigation(mob);
			if (ownNav != null) {
				ownNav.pwt$setRegisteredInWorld(true);
			}
			if (this.host.isRidingMob(mob)) {
				this.mobVehicleRiders.add(mob);
			} else if (ownNav != null) {
				this.index.update(ownNav);
			}
		}
	}

	public void clear() {
		this.index.clear();
		this.mobVehicleRiders.clear();
	}

	/**
	 * Collects all navigations affected by a collision-shape change at {@code pos},
	 * short-circuiting immediately when both the spatial index and mob-vehicle riders are empty.
	 */
	public void collectAffected(BlockPos pos, List<E> out) {
		collectAffected(pos, null, out);
	}

	/**
	 * Collects all navigations affected by a collision-shape change at {@code pos}, restoring exact
	 * {@code navigatingMobs} iteration order whenever two or more distinct navigations are hit.
	 * Zero-hit, single-hit, and single-unique-navigation queries take the zero-allocation fast path.
	 */
	@SuppressWarnings("unchecked")
	public void collectAffected(BlockPos pos, @Nullable Set<M> navigatingMobs, List<E> out) {
		int baseSize = out.size();
		if (!this.index.isEmpty()) {
			this.index.collectAffected(pos, out);
		}
		int afterIndexSize = out.size();

		M firstRiderOwner = null;
		ArrayList<M> extraRiderOwners = null;
		if (!this.mobVehicleRiders.isEmpty()) {
			Object[] elements = this.mobVehicleRiders.rawElements();
			int size = this.mobVehicleRiders.size();
			int riderHits = 0;
			for (int i = 0; i < size; i++) {
				M rider = (M) elements[i];
				E nav = this.host.getEffectiveNavigation(rider);
				if (nav != null && nav.pwt$shouldRecomputePath(pos)) {
					out.add(nav);
					if (navigatingMobs != null) {
						if (riderHits == 0) {
							firstRiderOwner = rider;
						} else {
							if (extraRiderOwners == null) {
								extraRiderOwners = new ArrayList<>(4);
							}
							extraRiderOwners.add(rider);
						}
						riderHits++;
					}
				}
			}
		}

		int totalHits = out.size() - baseSize;
		if (navigatingMobs == null || totalHits <= 1) {
			return;
		}
		E firstNav = out.get(baseSize);
		boolean hasMultipleDistinct = false;
		for (int i = baseSize + 1; i < baseSize + totalHits; i++) {
			if (out.get(i) != firstNav) {
				hasMultipleDistinct = true;
				break;
			}
		}
		if (!hasMultipleDistinct) {
			return;
		}

		M[] owners = (M[]) new Object[totalHits];
		int indexHits = afterIndexSize - baseSize;
		for (int i = 0; i < indexHits; i++) {
			owners[i] = this.host.getOwnerMob(out.get(baseSize + i));
		}
		if (totalHits > indexHits) {
			owners[indexHits] = firstRiderOwner;
			if (extraRiderOwners != null) {
				for (int i = 0; i < extraRiderOwners.size(); i++) {
					owners[indexHits + 1 + i] = extraRiderOwners.get(i);
				}
			}
		}
		NavigationOrder.reorderToSetOrder(navigatingMobs, owners, out, baseSize, totalHits);
	}
}
