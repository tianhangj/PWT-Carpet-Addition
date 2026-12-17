package pwt.carpet.util;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import pwt.carpet.PwtCarpetSettings;

import java.util.Arrays;
import java.util.Collection;
import java.util.NoSuchElementException;
import java.util.function.BooleanSupplier;

/**
 * An {@link ObjectArrayList} of {@link TickingBlockEntity} that performs O(N) single-pass
 * two-pointer in-place compaction during iteration instead of O(N^2) per-removal
 * {@link System#arraycopy} shifts.
 *
 * <p>Strictly preserves iteration order (no swap-remove) for 100% vanilla parity.
 */
public class CompactingTickerList extends ObjectArrayList<TickingBlockEntity> {
	private final BooleanSupplier enabledSupplier;
	private CompactingIterator activeIterator;

	public CompactingTickerList() {
		this(() -> PwtCarpetSettings.optimizeBlockEntityTickerRemoval);
	}

	public CompactingTickerList(BooleanSupplier enabledSupplier) {
		super();
		this.enabledSupplier = enabledSupplier;
	}

	/**
	 * Finalizes any in-progress compacting iteration.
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

	public boolean isCompacting() {
		return this.activeIterator != null;
	}

	@Override
	public ObjectListIterator<TickingBlockEntity> iterator() {
		finishCompaction();
		if (!this.enabledSupplier.getAsBoolean()) {
			return super.iterator();
		}
		CompactingIterator iterator = new CompactingIterator();
		this.activeIterator = iterator;
		return iterator;
	}

	@Override
	public boolean add(TickingBlockEntity ticker) {
		finishCompaction();
		return super.add(ticker);
	}

	@Override
	public void add(int index, TickingBlockEntity ticker) {
		finishCompaction();
		super.add(index, ticker);
	}

	@Override
	public boolean addAll(Collection<? extends TickingBlockEntity> c) {
		finishCompaction();
		return super.addAll(c);
	}

	@Override
	public boolean addAll(int index, Collection<? extends TickingBlockEntity> c) {
		finishCompaction();
		return super.addAll(index, c);
	}

	@Override
	public TickingBlockEntity remove(int index) {
		finishCompaction();
		return super.remove(index);
	}

	@Override
	public boolean remove(Object k) {
		finishCompaction();
		return super.remove(k);
	}

	@Override
	public void removeElements(int from, int to) {
		finishCompaction();
		super.removeElements(from, to);
	}

	@Override
	public TickingBlockEntity set(int index, TickingBlockEntity k) {
		finishCompaction();
		return super.set(index, k);
	}

	@Override
	public void clear() {
		finishCompaction();
		super.clear();
	}

	private final class CompactingIterator implements ObjectListIterator<TickingBlockEntity> {
		private final int oldSize;
		private int read = 0;
		private int write = 0;
		private boolean canRemove = false;
		private boolean finished = false;

		private CompactingIterator() {
			this.oldSize = CompactingTickerList.this.size;
		}

		@Override
		public boolean hasNext() {
			if (this.read < this.oldSize) {
				return true;
			}
			finish();
			return false;
		}

		@Override
		public TickingBlockEntity next() {
			if (this.read >= this.oldSize) {
				finish();
				throw new NoSuchElementException();
			}
			TickingBlockEntity[] array = CompactingTickerList.this.a;
			if (this.canRemove) {
				int prevIndex = this.read - 1;
				if (this.write != prevIndex) {
					array[this.write] = array[prevIndex];
				}
				this.write++;
			}
			TickingBlockEntity current = array[this.read++];
			this.canRemove = true;
			return current;
		}

		@Override
		public void remove() {
			if (!this.canRemove) {
				throw new IllegalStateException();
			}
			this.canRemove = false;
		}

		private void finish() {
			if (this.finished) {
				return;
			}
			this.finished = true;
			TickingBlockEntity[] array = CompactingTickerList.this.a;
			if (this.canRemove) {
				int prevIndex = this.read - 1;
				if (this.write != prevIndex) {
					array[this.write] = array[prevIndex];
				}
				this.write++;
				this.canRemove = false;
			}
			int remaining = this.oldSize - this.read;
			if (remaining > 0) {
				if (this.write != this.read) {
					System.arraycopy(array, this.read, array, this.write, remaining);
				}
				this.write += remaining;
				this.read = this.oldSize;
			}
			if (this.write < this.oldSize) {
				Arrays.fill(array, this.write, this.oldSize, null);
				CompactingTickerList.this.size = this.write;
			}
			if (CompactingTickerList.this.activeIterator == this) {
				CompactingTickerList.this.activeIterator = null;
			}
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
			return this.read;
		}

		@Override
		public int previousIndex() {
			return this.read - 1;
		}
	}
}
