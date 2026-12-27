package pwt.carpet.util;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import it.unimi.dsi.fastutil.objects.ObjectSpliterator;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import pwt.carpet.PwtCarpetSettings;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.NoSuchElementException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * An {@link ObjectArrayList} of {@link TickingBlockEntity} that performs O(N) single-pass
 * two-pointer in-place compaction during iteration instead of O(N^2) per-removal
 * {@link System#arraycopy} shifts.
 *
 * <p>Strictly preserves iteration order (no swap-remove), maintains a typed
 * {@code TickingBlockEntity[]} backing array across construction, growth, trimming, and cloning
 * (so {@link #elements()} never throws {@link ClassCastException}), and enforces fail-fast
 * {@link ConcurrentModificationException} semantics matching {@link java.util.ArrayList}.
 */
public class CompactingTickerList extends ObjectArrayList<TickingBlockEntity> {
	private static final TickingBlockEntity[] EMPTY_TICKERS = new TickingBlockEntity[0];

	private final BooleanSupplier enabledSupplier;
	private CompactingIterator activeIterator;
	private int tickPassDepth = 0;
	private int modCount = 0;

	public CompactingTickerList() {
		this(() -> PwtCarpetSettings.optimizeBlockEntityTickerRemoval, DEFAULT_INITIAL_CAPACITY);
	}

	public CompactingTickerList(BooleanSupplier enabledSupplier) {
		this(enabledSupplier, DEFAULT_INITIAL_CAPACITY);
	}

	public CompactingTickerList(BooleanSupplier enabledSupplier, int initialCapacity) {
		super(createTypedBackingArray(initialCapacity), true);
		this.enabledSupplier = enabledSupplier;
	}

	private static TickingBlockEntity[] createTypedBackingArray(int initialCapacity) {
		if (initialCapacity < 0) {
			throw new IllegalArgumentException("Initial capacity (" + initialCapacity + ") is negative");
		}
		return initialCapacity == 0 ? EMPTY_TICKERS : new TickingBlockEntity[initialCapacity];
	}

	/**
	 * Marks entry into a {@code Level.tickBlockEntities()} pass so {@link #iterator()} may
	 * activate single-pass compaction. External iterations outside a tick pass always use
	 * {@link FailFastListIterator} to avoid leaving a dangling {@link CompactingIterator}
	 * if the caller breaks out of a loop early.
	 */
	public void beginTickPass() {
		this.tickPassDepth++;
	}

	/**
	 * Marks exit from a {@code Level.tickBlockEntities()} pass and finalizes any in-progress
	 * compaction when the outermost pass completes.
	 */
	public void endTickPass() {
		if (this.tickPassDepth > 0) {
			this.tickPassDepth--;
		}
		if (this.tickPassDepth == 0) {
			finishCompaction();
		}
	}

	/**
	 * Finalizes any in-progress compacting iteration and detaches the active iterator.
	 * Safe to call multiple times or when no compacting iteration is active.
	 * If an exception interrupted iteration mid-way, shifts the remaining unread tail
	 * in a single {@link System#arraycopy}, nulls out vacated slots, and updates {@code size}.
	 */
	public void finishCompaction() {
		CompactingIterator iterator = this.activeIterator;
		if (iterator != null) {
			iterator.finish();
		}
	}

	/**
	 * Flushes any pending in-place compaction so the backing array and {@code size} reflect
	 * the exact logical list state, while keeping an active {@link CompactingIterator} alive
	 * so it can continue iterating remaining elements without skipping any.
	 */
	private void flushCompaction() {
		CompactingIterator iterator = this.activeIterator;
		if (iterator != null) {
			iterator.flush();
		}
	}

	/**
	 * Flushes pending compaction and detaches the active iterator when a structural modification
	 * occurs externally during iteration. If the caller has already abandoned the old iterator
	 * (e.g. broke out of a loop early), this is harmless; if the old iterator is used again,
	 * it fails fast with {@link ConcurrentModificationException} instead of silently skipping
	 * remaining tickers.
	 */
	private void abortByConcurrentModification() {
		CompactingIterator iterator = this.activeIterator;
		if (iterator != null) {
			iterator.abortByConcurrentModification();
		}
	}

	public boolean isCompacting() {
		return this.activeIterator != null;
	}

	@Override
	public ObjectListIterator<TickingBlockEntity> iterator() {
		if (this.activeIterator != null) {
			// Nested iteration (e.g. a mod inspecting blockEntityTickers during ticker.tick()):
			// flush logical state without terminating the outer compacting iterator.
			this.activeIterator.flush();
			return new FailFastListIterator(0);
		}
		if (this.tickPassDepth == 0 || !this.enabledSupplier.getAsBoolean()) {
			return new FailFastListIterator(0);
		}
		CompactingIterator iterator = new CompactingIterator();
		this.activeIterator = iterator;
		return iterator;
	}

	@Override
	public ObjectListIterator<TickingBlockEntity> listIterator(int index) {
		flushCompaction();
		return new FailFastListIterator(index);
	}

	@Override
	public void ensureCapacity(int capacity) {
		flushCompaction();
		super.ensureCapacity(capacity);
	}

	@Override
	public int size() {
		flushCompaction();
		return super.size();
	}

	@Override
	public boolean isEmpty() {
		flushCompaction();
		return super.isEmpty();
	}

	@Override
	public TickingBlockEntity get(int index) {
		flushCompaction();
		return super.get(index);
	}

	@Override
	public int indexOf(Object k) {
		flushCompaction();
		return super.indexOf(k);
	}

	@Override
	public int lastIndexOf(Object k) {
		flushCompaction();
		return super.lastIndexOf(k);
	}

	@Override
	public boolean contains(Object k) {
		flushCompaction();
		return super.contains(k);
	}

	@Override
	public Object[] toArray() {
		flushCompaction();
		return super.toArray();
	}

	@Override
	public <T> T[] toArray(T[] a) {
		flushCompaction();
		return super.toArray(a);
	}

	@Override
	public void forEach(Consumer<? super TickingBlockEntity> action) {
		flushCompaction();
		super.forEach(action);
	}

	@Override
	public ObjectList<TickingBlockEntity> subList(int from, int to) {
		flushCompaction();
		return super.subList(from, to);
	}

	@Override
	public ObjectSpliterator<TickingBlockEntity> spliterator() {
		flushCompaction();
		return super.spliterator();
	}

	@Override
	public TickingBlockEntity[] elements() {
		flushCompaction();
		return super.elements();
	}

	@Override
	public void getElements(int from, Object[] a, int offset, int length) {
		flushCompaction();
		super.getElements(from, a, offset, length);
	}

	@Override
	public TickingBlockEntity top() {
		flushCompaction();
		return super.top();
	}

	@Override
	public TickingBlockEntity peek(int i) {
		flushCompaction();
		return super.peek(i);
	}

	@Override
	public boolean equals(Object o) {
		flushCompaction();
		return super.equals(o);
	}

	@Override
	public int hashCode() {
		flushCompaction();
		return super.hashCode();
	}

	@Override
	public String toString() {
		flushCompaction();
		return super.toString();
	}

	@Override
	public CompactingTickerList clone() {
		flushCompaction();
		CompactingTickerList cloned = new CompactingTickerList(this.enabledSupplier, this.size);
		if (this.size > 0) {
			System.arraycopy(this.a, 0, cloned.a, 0, this.size);
			cloned.size = this.size;
		}
		return cloned;
	}

	@Override
	public boolean add(TickingBlockEntity ticker) {
		abortByConcurrentModification();
		this.modCount++;
		return super.add(ticker);
	}

	@Override
	public void add(int index, TickingBlockEntity ticker) {
		abortByConcurrentModification();
		this.modCount++;
		super.add(index, ticker);
	}

	@Override
	public boolean addAll(Collection<? extends TickingBlockEntity> c) {
		abortByConcurrentModification();
		boolean changed = super.addAll(c);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public boolean addAll(int index, Collection<? extends TickingBlockEntity> c) {
		abortByConcurrentModification();
		boolean changed = super.addAll(index, c);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public boolean addAll(int index, ObjectList<? extends TickingBlockEntity> l) {
		abortByConcurrentModification();
		boolean changed = super.addAll(index, l);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public void addElements(int index, TickingBlockEntity[] a, int offset, int length) {
		abortByConcurrentModification();
		super.addElements(index, a, offset, length);
		if (length > 0) {
			this.modCount++;
		}
	}

	@Override
	public void setElements(int index, TickingBlockEntity[] a, int offset, int length) {
		flushCompaction();
		super.setElements(index, a, offset, length);
	}

	@Override
	public void push(TickingBlockEntity k) {
		abortByConcurrentModification();
		super.push(k);
	}

	@Override
	public TickingBlockEntity pop() {
		abortByConcurrentModification();
		return super.pop();
	}

	@Override
	public TickingBlockEntity remove(int index) {
		abortByConcurrentModification();
		TickingBlockEntity removed = super.remove(index);
		this.modCount++;
		return removed;
	}

	@Override
	public boolean remove(Object k) {
		abortByConcurrentModification();
		boolean removed = super.remove(k);
		if (removed) {
			this.modCount++;
		}
		return removed;
	}

	@Override
	public void removeElements(int from, int to) {
		abortByConcurrentModification();
		super.removeElements(from, to);
		if (from != to) {
			this.modCount++;
		}
	}

	@Override
	public boolean removeAll(Collection<?> c) {
		abortByConcurrentModification();
		boolean changed = super.removeAll(c);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public boolean retainAll(Collection<?> c) {
		abortByConcurrentModification();
		boolean changed = super.retainAll(c);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public boolean removeIf(Predicate<? super TickingBlockEntity> filter) {
		abortByConcurrentModification();
		boolean changed = super.removeIf(filter);
		if (changed) {
			this.modCount++;
		}
		return changed;
	}

	@Override
	public TickingBlockEntity set(int index, TickingBlockEntity k) {
		flushCompaction();
		return super.set(index, k);
	}

	@Override
	public void replaceAll(UnaryOperator<TickingBlockEntity> operator) {
		abortByConcurrentModification();
		super.replaceAll(operator);
		this.modCount++;
	}

	@Override
	public void sort(Comparator<? super TickingBlockEntity> comp) {
		abortByConcurrentModification();
		super.sort(comp);
		this.modCount++;
	}

	@Override
	public void unstableSort(Comparator<? super TickingBlockEntity> comp) {
		abortByConcurrentModification();
		super.unstableSort(comp);
		this.modCount++;
	}

	@Override
	public void size(int size) {
		abortByConcurrentModification();
		int previous = this.size;
		super.size(size);
		if (previous != size) {
			this.modCount++;
		}
	}

	@Override
	public void trim(int n) {
		flushCompaction();
		if (n >= this.a.length || this.size == this.a.length) {
			return;
		}
		int newLength = Math.max(n, this.size);
		TickingBlockEntity[] trimmed = newLength == 0 ? EMPTY_TICKERS : new TickingBlockEntity[newLength];
		if (this.size > 0) {
			System.arraycopy(this.a, 0, trimmed, 0, this.size);
		}
		this.a = trimmed;
	}

	@Override
	public void clear() {
		abortByConcurrentModification();
		super.clear();
		this.modCount++;
	}

	private final class FailFastListIterator implements ObjectListIterator<TickingBlockEntity> {
		private int pos;
		private int last = -1;
		private int expectedModCount;

		private FailFastListIterator(int index) {
			if (index < 0 || index > CompactingTickerList.this.size) {
				throw new IndexOutOfBoundsException(
					"Index (" + index + ") is greater than list size (" + CompactingTickerList.this.size + ")"
				);
			}
			this.pos = index;
			this.expectedModCount = CompactingTickerList.this.modCount;
		}

		private void checkForComodification() {
			if (CompactingTickerList.this.modCount != this.expectedModCount) {
				throw new ConcurrentModificationException();
			}
		}

		@Override
		public boolean hasNext() {
			return this.pos < CompactingTickerList.this.size;
		}

		@Override
		public boolean hasPrevious() {
			return this.pos > 0;
		}

		@Override
		public TickingBlockEntity next() {
			checkForComodification();
			if (!hasNext()) {
				throw new NoSuchElementException();
			}
			CompactingTickerList.this.flushCompaction();
			int i = this.pos;
			if (i >= CompactingTickerList.this.size) {
				throw new ConcurrentModificationException();
			}
			this.pos = i + 1;
			this.last = i;
			return CompactingTickerList.this.a[i];
		}

		@Override
		public TickingBlockEntity previous() {
			checkForComodification();
			if (!hasPrevious()) {
				throw new NoSuchElementException();
			}
			CompactingTickerList.this.flushCompaction();
			int i = this.pos - 1;
			if (i >= CompactingTickerList.this.size) {
				throw new ConcurrentModificationException();
			}
			this.pos = i;
			this.last = i;
			return CompactingTickerList.this.a[i];
		}

		@Override
		public int nextIndex() {
			return this.pos;
		}

		@Override
		public int previousIndex() {
			return this.pos - 1;
		}

		@Override
		public void add(TickingBlockEntity k) {
			checkForComodification();
			int i = this.pos;
			CompactingTickerList.this.add(i, k);
			this.pos = i + 1;
			this.last = -1;
			this.expectedModCount = CompactingTickerList.this.modCount;
		}

		@Override
		public void set(TickingBlockEntity k) {
			if (this.last == -1) {
				throw new IllegalStateException();
			}
			checkForComodification();
			CompactingTickerList.this.set(this.last, k);
		}

		@Override
		public void remove() {
			if (this.last == -1) {
				throw new IllegalStateException();
			}
			checkForComodification();
			CompactingTickerList.this.remove(this.last);
			if (this.last < this.pos) {
				this.pos--;
			}
			this.last = -1;
			this.expectedModCount = CompactingTickerList.this.modCount;
		}
	}

	private final class CompactingIterator implements ObjectListIterator<TickingBlockEntity> {
		private int oldSize;
		private int read = 0;
		private int write = 0;
		private boolean canRemove = false;
		private boolean committedCurrent = false;
		private boolean finished = false;
		private boolean concurrentlyModified = false;

		private CompactingIterator() {
			this.oldSize = CompactingTickerList.this.size;
		}

		private void checkForComodification() {
			if (this.concurrentlyModified) {
				throw new ConcurrentModificationException();
			}
		}

		@Override
		public boolean hasNext() {
			checkForComodification();
			if (this.read < this.oldSize) {
				return true;
			}
			// Probing exhaustion must not revoke remove() for the last successful next().
			if (this.canRemove) {
				flush();
			} else {
				finish();
			}
			return false;
		}

		@Override
		public TickingBlockEntity next() {
			checkForComodification();
			if (!hasNext()) {
				throw new NoSuchElementException();
			}
			Object[] array = CompactingTickerList.this.a;
			if (this.canRemove && !this.committedCurrent) {
				int prevIndex = this.read - 1;
				if (this.write != prevIndex) {
					array[this.write] = array[prevIndex];
				}
				this.write++;
			}
			this.committedCurrent = false;
			TickingBlockEntity current = (TickingBlockEntity) array[this.read++];
			this.canRemove = true;
			return current;
		}

		@Override
		public void remove() {
			checkForComodification();
			if (!this.canRemove) {
				throw new IllegalStateException();
			}
			if (this.committedCurrent) {
				// Current element was already written at write - 1 by flush(); un-commit it.
				this.write--;
				this.committedCurrent = false;
			}
			this.canRemove = false;
			CompactingTickerList.this.modCount++;
		}

		/**
		 * Compacts the backing array in place so external readers see the exact logical list,
		 * while keeping this iterator positioned at the next unread element.
		 */
		private void flush() {
			if (this.finished) {
				return;
			}
			Object[] array = CompactingTickerList.this.a;
			if (this.canRemove && !this.committedCurrent) {
				int prevIndex = this.read - 1;
				if (this.write != prevIndex) {
					array[this.write] = array[prevIndex];
				}
				this.write++;
				this.committedCurrent = true;
			}
			int remaining = this.oldSize - this.read;
			int newSize = this.write + remaining;
			if (this.write != this.read) {
				if (remaining > 0) {
					System.arraycopy(array, this.read, array, this.write, remaining);
				}
				Arrays.fill(array, newSize, this.oldSize, null);
				CompactingTickerList.this.size = newSize;
				this.read = this.write;
				this.oldSize = newSize;
			}
		}

		private void finish() {
			if (this.finished) {
				return;
			}
			flush();
			this.finished = true;
			this.canRemove = false;
			this.committedCurrent = false;
			this.read = this.oldSize;
			if (CompactingTickerList.this.activeIterator == this) {
				CompactingTickerList.this.activeIterator = null;
			}
		}

		private void abortByConcurrentModification() {
			finish();
			this.concurrentlyModified = true;
		}

		@Override
		public boolean hasPrevious() {
			return false;
		}

		@Override
		public TickingBlockEntity previous() {
			throw new UnsupportedOperationException();
		}

		@Override
		public int nextIndex() {
			return this.write + (this.canRemove && !this.committedCurrent ? 1 : 0);
		}

		@Override
		public int previousIndex() {
			return nextIndex() - 1;
		}
	}
}
