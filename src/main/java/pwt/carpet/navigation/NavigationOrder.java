package pwt.carpet.navigation;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Restores exact {@code ServerLevel.navigatingMobs} traversal order when a block update affects
 * two or more distinct {@code PathNavigation} instances.
 *
 * <p>For vanilla's {@link ObjectOpenHashSet}, each hit mob's hash-table slot is probed in O(1)
 * and the affected navigations are sorted by slot descending (matching
 * {@code ObjectOpenHashSet$SetIterator} exactly) without scanning idle mobs in {@code navigatingMobs}.
 * Falls back to iterating {@code navigatingMobs} when another {@link Set} implementation is used.
 */
final class NavigationOrder {
	private static final int INSERTION_SORT_THRESHOLD = 16;
	private static final VarHandle OOHS_KEY_HANDLE;
	private static final VarHandle OOHS_MASK_HANDLE;

	static {
		VarHandle keyHandle = null;
		VarHandle maskHandle = null;
		try {
			MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(
				ObjectOpenHashSet.class,
				MethodHandles.lookup()
			);
			keyHandle = lookup.findVarHandle(ObjectOpenHashSet.class, "key", Object[].class);
			maskHandle = lookup.findVarHandle(ObjectOpenHashSet.class, "mask", int.class);
		} catch (ReflectiveOperationException | SecurityException | IllegalArgumentException ignored) {
			keyHandle = null;
			maskHandle = null;
		}
		OOHS_KEY_HANDLE = keyHandle;
		OOHS_MASK_HANDLE = maskHandle;
	}

	private NavigationOrder() {
	}

	static boolean hasFastObjectOpenHashSetOrder() {
		return OOHS_KEY_HANDLE != null && OOHS_MASK_HANDLE != null;
	}

	static <M, E> void reorderToSetOrder(
		Set<M> navigatingMobs,
		M[] owners,
		List<E> out,
		int baseSize,
		int count
	) {
		if (count <= 1) {
			return;
		}
		if (navigatingMobs.getClass() == ObjectOpenHashSet.class && hasFastObjectOpenHashSetOrder()) {
			if (tryReorderObjectOpenHashSet(navigatingMobs, owners, out, baseSize, count)) {
				return;
			}
		}
		reorderByIteration(navigatingMobs, owners, out, baseSize, count);
	}

	private static <M, E> boolean tryReorderObjectOpenHashSet(
		Set<M> navigatingMobs,
		M[] owners,
		List<E> out,
		int baseSize,
		int count
	) {
		Object[] keys = (Object[]) OOHS_KEY_HANDLE.get(navigatingMobs);
		int mask = (int) OOHS_MASK_HANDLE.get(navigatingMobs);
		if (keys == null || mask < 0 || keys.length <= mask) {
			return false;
		}
		int[] slots = new int[count];
		for (int i = 0; i < count; i++) {
			int slot = findObjectOpenHashSetSlot(keys, mask, owners[i]);
			if (slot < 0) {
				return false;
			}
			slots[i] = slot;
		}
		if (count <= INSERTION_SORT_THRESHOLD) {
			insertionSortDescending(slots, out, baseSize, count);
		} else {
			mergeSortDescending(slots, out, baseSize, count);
		}
		return true;
	}

	private static int findObjectOpenHashSetSlot(Object[] keys, int mask, Object target) {
		if (target == null) {
			return -1;
		}
		int startPos = HashCommon.mix(target.hashCode()) & mask;
		int pos = startPos;
		Object curr = keys[pos];
		if (curr == null) {
			return -1;
		}
		if (curr == target || target.equals(curr)) {
			return pos;
		}
		while (true) {
			pos = (pos + 1) & mask;
			if (pos == startPos) {
				return -1;
			}
			curr = keys[pos];
			if (curr == null) {
				return -1;
			}
			if (curr == target || target.equals(curr)) {
				return pos;
			}
		}
	}

	private static <E> void insertionSortDescending(int[] slots, List<E> out, int baseSize, int count) {
		for (int i = 1; i < count; i++) {
			int keySlot = slots[i];
			E keyNav = out.get(baseSize + i);
			int j = i - 1;
			while (j >= 0 && slots[j] < keySlot) {
				slots[j + 1] = slots[j];
				out.set(baseSize + j + 1, out.get(baseSize + j));
				j--;
			}
			slots[j + 1] = keySlot;
			out.set(baseSize + j + 1, keyNav);
		}
	}

	@SuppressWarnings("unchecked")
	private static <E> void mergeSortDescending(int[] slots, List<E> out, int baseSize, int count) {
		Object[] navs = new Object[count];
		for (int i = 0; i < count; i++) {
			navs[i] = out.get(baseSize + i);
		}
		int[] tmpSlots = new int[count];
		Object[] tmpNavs = new Object[count];
		mergeSortRecursive(slots, navs, tmpSlots, tmpNavs, 0, count);
		for (int i = 0; i < count; i++) {
			out.set(baseSize + i, (E) navs[i]);
		}
	}

	private static void mergeSortRecursive(
		int[] slots,
		Object[] navs,
		int[] tmpSlots,
		Object[] tmpNavs,
		int from,
		int to
	) {
		int len = to - from;
		if (len <= INSERTION_SORT_THRESHOLD) {
			for (int i = from + 1; i < to; i++) {
				int keySlot = slots[i];
				Object keyNav = navs[i];
				int j = i - 1;
				while (j >= from && slots[j] < keySlot) {
					slots[j + 1] = slots[j];
					navs[j + 1] = navs[j];
					j--;
				}
				slots[j + 1] = keySlot;
				navs[j + 1] = keyNav;
			}
			return;
		}
		int mid = (from + to) >>> 1;
		mergeSortRecursive(slots, navs, tmpSlots, tmpNavs, from, mid);
		mergeSortRecursive(slots, navs, tmpSlots, tmpNavs, mid, to);
		if (slots[mid - 1] >= slots[mid]) {
			return;
		}
		int i = from;
		int j = mid;
		int k = from;
		while (i < mid && j < to) {
			if (slots[i] >= slots[j]) {
				tmpSlots[k] = slots[i];
				tmpNavs[k] = navs[i];
				i++;
			} else {
				tmpSlots[k] = slots[j];
				tmpNavs[k] = navs[j];
				j++;
			}
			k++;
		}
		while (i < mid) {
			tmpSlots[k] = slots[i];
			tmpNavs[k] = navs[i];
			i++;
			k++;
		}
		while (j < to) {
			tmpSlots[k] = slots[j];
			tmpNavs[k] = navs[j];
			j++;
			k++;
		}
		System.arraycopy(tmpSlots, from, slots, from, len);
		System.arraycopy(tmpNavs, from, navs, from, len);
	}

	@SuppressWarnings("unchecked")
	private static <M, E> void reorderByIteration(
		Set<M> navigatingMobs,
		M[] owners,
		List<E> out,
		int baseSize,
		int count
	) {
		IdentityHashMap<M, Object> byOwner = new IdentityHashMap<>(count);
		boolean[] placed = new boolean[count];
		for (int i = 0; i < count; i++) {
			M owner = owners[i];
			if (owner == null) {
				continue;
			}
			Object existing = byOwner.get(owner);
			if (existing == null) {
				byOwner.put(owner, i);
			} else if (existing instanceof Integer firstIdx) {
				ArrayList<Integer> indices = new ArrayList<>(2);
				indices.add(firstIdx);
				indices.add(i);
				byOwner.put(owner, indices);
			} else {
				((ArrayList<Integer>) existing).add(i);
			}
		}

		Object[] reordered = new Object[count];
		int write = 0;
		for (M mob : navigatingMobs) {
			Object mapped = byOwner.remove(mob);
			if (mapped == null) {
				continue;
			}
			if (mapped instanceof Integer idx) {
				reordered[write++] = out.get(baseSize + idx);
				placed[idx] = true;
			} else {
				ArrayList<Integer> indices = (ArrayList<Integer>) mapped;
				for (int j = 0; j < indices.size(); j++) {
					int idx = indices.get(j);
					reordered[write++] = out.get(baseSize + idx);
					placed[idx] = true;
				}
			}
			if (byOwner.isEmpty()) {
				break;
			}
		}
		// Preserve any unmatched entries (e.g. synthetic desync tests) so verification can detect them.
		if (write < count) {
			for (int i = 0; i < count; i++) {
				if (!placed[i]) {
					reordered[write++] = out.get(baseSize + i);
				}
			}
		}
		for (int i = 0; i < count; i++) {
			out.set(baseSize + i, (E) reordered[i]);
		}
	}
}
