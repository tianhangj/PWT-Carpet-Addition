package pwt.carpet.navigation;

import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;

import java.util.Arrays;

/**
 * Compact identity-based ({@code ==}) set backed by a dense {@code Object[]} array for
 * zero-allocation, cache-contiguous iteration in {@code sendBlockUpdated()} hot paths.
 *
 * <p>Uses linear scan up to {@link #MAP_THRESHOLD} elements (avoiding hash-table overhead for small
 * spatial buckets) and promotes to an auxiliary {@link Reference2IntOpenHashMap} above the threshold
 * to guarantee O(1) membership and swap-removal even under large entity spikes.
 */
public final class DenseReferenceSet<T> {
	private static final Object[] EMPTY = new Object[0];
	private static final int DEFAULT_CAPACITY = 4;
	static final int MAP_THRESHOLD = 32;
	static final int MAP_SHRINK_THRESHOLD = 16;

	private Object[] elements;
	private int size;
	private Reference2IntOpenHashMap<T> indexMap;

	public DenseReferenceSet() {
		this.elements = EMPTY;
	}

	public DenseReferenceSet(int initialCapacity) {
		this.elements = initialCapacity > 0 ? new Object[initialCapacity] : EMPTY;
	}

	public boolean add(T item) {
		if (item == null) {
			throw new NullPointerException("DenseReferenceSet does not permit null elements");
		}
		if (indexOf(item) >= 0) {
			return false;
		}
		int idx = this.size;
		if (idx == this.elements.length) {
			int newCapacity = this.elements.length == 0
				? DEFAULT_CAPACITY
				: Math.max(DEFAULT_CAPACITY, this.elements.length << 1);
			this.elements = Arrays.copyOf(this.elements, newCapacity);
		}
		this.elements[idx] = item;
		this.size = idx + 1;
		if (this.indexMap != null) {
			this.indexMap.put(item, idx);
		} else if (this.size > MAP_THRESHOLD) {
			promoteToMap();
		}
		return true;
	}

	@SuppressWarnings("unchecked")
	public boolean remove(T item) {
		if (item == null || this.size == 0) {
			return false;
		}
		int idx = indexOf(item);
		if (idx < 0) {
			return false;
		}
		int lastIdx = --this.size;
		Object last = this.elements[lastIdx];
		this.elements[lastIdx] = null;
		if (idx != lastIdx) {
			this.elements[idx] = last;
			if (this.indexMap != null) {
				this.indexMap.put((T) last, idx);
			}
		}
		if (this.indexMap != null) {
			this.indexMap.removeInt(item);
			if (this.size <= MAP_SHRINK_THRESHOLD) {
				this.indexMap = null;
			}
		}
		maybeTrim();
		return true;
	}

	public boolean contains(T item) {
		return item != null && indexOf(item) >= 0;
	}

	public boolean isEmpty() {
		return this.size == 0;
	}

	public int size() {
		return this.size;
	}

	/**
	 * Returns the backing array containing active entries in {@code [0, size())}.
	 * Callers must not mutate the returned array.
	 */
	public Object[] rawElements() {
		return this.elements;
	}

	public void clear() {
		this.elements = EMPTY;
		this.size = 0;
		this.indexMap = null;
	}

	boolean hasIndexMap() {
		return this.indexMap != null;
	}

	int backingLength() {
		return this.elements.length;
	}

	private int indexOf(T item) {
		if (this.indexMap != null) {
			return this.indexMap.getInt(item);
		}
		Object[] arr = this.elements;
		int len = this.size;
		for (int i = 0; i < len; i++) {
			if (arr[i] == item) {
				return i;
			}
		}
		return -1;
	}

	@SuppressWarnings("unchecked")
	private void promoteToMap() {
		Reference2IntOpenHashMap<T> map = new Reference2IntOpenHashMap<>(this.size);
		map.defaultReturnValue(-1);
		Object[] arr = this.elements;
		int len = this.size;
		for (int i = 0; i < len; i++) {
			map.put((T) arr[i], i);
		}
		this.indexMap = map;
	}

	private void maybeTrim() {
		if (this.size == 0) {
			if (this.elements.length > 16) {
				this.elements = EMPTY;
			}
		} else if (this.elements.length >= 32 && this.size * 4 <= this.elements.length) {
			int target = Math.max(16, this.size * 2);
			if (this.elements.length > target) {
				this.elements = Arrays.copyOf(this.elements, target);
			}
		}
	}
}
