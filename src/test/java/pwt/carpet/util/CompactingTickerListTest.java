package pwt.carpet.util;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompactingTickerListTest {

	private static final class StubTicker implements TickingBlockEntity {
		private final int id;
		private boolean removed;
		private boolean throwOnTick;

		private StubTicker(int id) {
			this.id = id;
		}

		@Override
		public void tick() {
			if (this.throwOnTick) {
				throw new RuntimeException("Simulated ticker crash at id=" + this.id);
			}
		}

		@Override
		public boolean isRemoved() {
			return this.removed;
		}

		@Override
		public BlockPos getPos() {
			return BlockPos.ZERO;
		}

		@Override
		public String getType() {
			return "stub:" + this.id;
		}

		@Override
		public String toString() {
			return "StubTicker(" + this.id + ")";
		}
	}

	private static void assertTailNulled(CompactingTickerList list) throws Exception {
		Field aField = list.getClass().getSuperclass().getDeclaredField("a");
		aField.setAccessible(true);
		Object[] backing = (Object[]) aField.get(list);
		for (int i = list.size(); i < backing.length; i++) {
			assertNull(backing[i], "Backing array slot " + i + " should be null to prevent memory leaks");
		}
	}

	private static void runTickPass(List<TickingBlockEntity> list) {
		if (list instanceof CompactingTickerList compacting) {
			compacting.beginTickPass();
			try {
				runTickLoop(list);
			} finally {
				compacting.endTickPass();
			}
		} else {
			runTickLoop(list);
		}
	}

	private static void runTickLoop(List<TickingBlockEntity> list) {
		Iterator<TickingBlockEntity> it = list.iterator();
		while (it.hasNext()) {
			TickingBlockEntity ticker = it.next();
			if (ticker.isRemoved()) {
				it.remove();
			} else {
				ticker.tick();
			}
		}
	}

	@Test
	void emptyList() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			assertFalse(it.hasNext());
			assertThrows(NoSuchElementException.class, it::next);
			assertFalse(list.isCompacting());
		} finally {
			list.endTickPass();
		}
		assertEquals(0, list.size());
		assertTailNulled(list);
	}

	@Test
	void singleElementKeptAndRemoved() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		list.add(t0);

		runTickPass(list);
		assertEquals(1, list.size());
		assertSame(t0, list.get(0));
		assertTailNulled(list);

		t0.removed = true;
		runTickPass(list);
		assertEquals(0, list.size());
		assertTrue(list.isEmpty());
		assertTailNulled(list);
	}

	@Test
	void removeAllElements() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		for (int i = 0; i < 20; i++) {
			StubTicker t = new StubTicker(i);
			t.removed = true;
			list.add(t);
		}

		runTickPass(list);
		assertEquals(0, list.size());
		assertTailNulled(list);
	}

	@Test
	void removeHeadTailAndConsecutiveRunsPreservesOrder() throws Exception {
		CompactingTickerList actual = new CompactingTickerList(() -> true);
		ArrayList<TickingBlockEntity> expected = new ArrayList<>();

		for (int i = 0; i < 12; i++) {
			StubTicker t = new StubTicker(i);
			// Remove head (0), consecutive run (3, 4, 5), consecutive run (8, 9), and tail (11)
			if (i == 0 || (i >= 3 && i <= 5) || i == 8 || i == 9 || i == 11) {
				t.removed = true;
			}
			actual.add(t);
			expected.add(t);
		}

		runTickPass(actual);
		runTickPass(expected);

		assertEquals(expected, actual);
		assertTailNulled(actual);
	}

	@Test
	void lastRemovalSurvivesExhaustionAndFailedNext() {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		list.add(new StubTicker(0));
		list.add(new StubTicker(1));
		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			it.next();
			it.remove();
			it.next();
			assertFalse(it.hasNext());
			assertThrows(NoSuchElementException.class, it::next);
			it.remove();
			assertTrue(list.isEmpty());
			assertThrows(IllegalStateException.class, it::remove);
			assertFalse(it.hasNext());
		} finally {
			list.endTickPass();
		}
	}

	@Test
	void iteratorContractExceptions() {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		list.add(new StubTicker(0));
		list.add(new StubTicker(1));

		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			// remove() before next()
			assertThrows(IllegalStateException.class, it::remove);

			it.next();
			it.remove();
			// duplicate remove()
			assertThrows(IllegalStateException.class, it::remove);

			it.next();
			assertFalse(it.hasNext());
			assertThrows(NoSuchElementException.class, it::next);
		} finally {
			list.endTickPass();
		}
		assertEquals(1, list.size());
	}

	@Test
	void exceptionMidIterationThenFinishCompactionMatchesArrayList() throws Exception {
		CompactingTickerList actual = new CompactingTickerList(() -> true);
		ArrayList<TickingBlockEntity> expected = new ArrayList<>();

		for (int i = 0; i < 10; i++) {
			StubTicker t = new StubTicker(i);
			if (i == 0 || i == 2 || i == 3) {
				t.removed = true;
			}
			if (i == 5) {
				t.throwOnTick = true;
			}
			actual.add(t);
			expected.add(t);
		}

		assertThrows(RuntimeException.class, () -> {
			try {
				runTickPass(actual);
			} finally {
				actual.finishCompaction();
			}
		});
		assertThrows(RuntimeException.class, () -> runTickPass(expected));

		assertFalse(actual.isCompacting());
		assertEquals(expected, actual);
		assertTailNulled(actual);
	}

	@Test
	void runtimeToggleBetweenCompactingAndVanillaIterator() throws Exception {
		AtomicBoolean enabled = new AtomicBoolean(false);
		CompactingTickerList actual = new CompactingTickerList(enabled::get);
		ArrayList<TickingBlockEntity> expected = new ArrayList<>();

		List<StubTicker> all = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			StubTicker t = new StubTicker(i);
			all.add(t);
			actual.add(t);
			expected.add(t);
		}

		// Pass 1: disabled (vanilla super.iterator())
		all.get(1).removed = true;
		all.get(4).removed = true;
		runTickPass(actual);
		runTickPass(expected);
		assertEquals(expected, actual);

		// Pass 2: enabled (compacting iterator)
		enabled.set(true);
		all.get(0).removed = true;
		all.get(5).removed = true;
		all.get(6).removed = true;
		all.get(15).removed = true;
		runTickPass(actual);
		runTickPass(expected);
		assertEquals(expected, actual);
		assertTailNulled(actual);

		// Pass 3: disabled again + add new elements
		enabled.set(false);
		StubTicker extra = new StubTicker(99);
		actual.add(extra);
		expected.add(extra);
		all.get(10).removed = true;
		runTickPass(actual);
		runTickPass(expected);
		assertEquals(expected, actual);
	}

	@Test
	void randomizedMultiTickParityWithArrayList() throws Exception {
		Random random = new Random(20261217L);
		AtomicBoolean enabled = new AtomicBoolean(true);
		CompactingTickerList actual = new CompactingTickerList(enabled::get);
		ArrayList<TickingBlockEntity> expected = new ArrayList<>();
		int nextId = 0;

		for (int tick = 0; tick < 300; tick++) {
			// Randomly toggle rule every ~30 ticks
			if (tick % 30 == 0) {
				enabled.set(random.nextBoolean());
			}
			// Add 0..20 new tickers
			int adds = random.nextInt(21);
			for (int i = 0; i < adds; i++) {
				StubTicker t = new StubTicker(nextId++);
				actual.add(t);
				expected.add(t);
			}
			// Mark random subset as removed
			double removeChance = random.nextDouble();
			for (TickingBlockEntity ticker : expected) {
				if (random.nextDouble() < removeChance) {
					((StubTicker) ticker).removed = true;
				}
			}

			runTickPass(actual);
			runTickPass(expected);

			assertEquals(expected, actual, "Mismatch at tick " + tick);
			if (enabled.get()) {
				assertTailNulled(actual);
			}
		}
	}

	@Test
	void nestedIteratorAndReadsDuringCompactionDoNotAbortOuterLoop() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		List<StubTicker> tickers = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			StubTicker t = new StubTicker(i);
			if (i == 1 || i == 4) {
				t.removed = true;
			}
			tickers.add(t);
			list.add(t);
		}

		List<Integer> visitedOuter = new ArrayList<>();
		List<Integer> snapshotDuringNested = new ArrayList<>();

		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			while (it.hasNext()) {
				StubTicker ticker = (StubTicker) it.next();
				if (ticker.isRemoved()) {
					it.remove();
				} else {
					visitedOuter.add(ticker.id);
					if (ticker.id == 2) {
						// After removing id=1, logical list is [0, 2, 3, 4, 5]
						assertEquals(5, list.size());
						assertSame(tickers.get(2), list.get(1));
						for (TickingBlockEntity nested : list) {
							snapshotDuringNested.add(((StubTicker) nested).id);
						}
					}
				}
			}
		} finally {
			list.endTickPass();
		}

		assertEquals(List.of(0, 2, 3, 5), visitedOuter);
		assertEquals(List.of(0, 2, 3, 4, 5), snapshotDuringNested);
		assertEquals(List.of(tickers.get(0), tickers.get(2), tickers.get(3), tickers.get(5)), list);
		assertFalse(list.isCompacting());
		assertTailNulled(list);
	}

	@Test
	void removeAfterMidIterationFlushAndLogicalNextIndex() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		list.add(t0);
		list.add(t1);
		list.add(t2);

		list.beginTickPass();
		try {
			var it = list.iterator();
			assertEquals(0, it.nextIndex());
			assertSame(t0, it.next());
			assertEquals(1, it.nextIndex());
			it.remove();
			assertEquals(0, it.nextIndex());

			assertSame(t1, it.next());
			assertEquals(1, it.nextIndex());
			// Trigger flush while t1 is current and not yet removed
			assertEquals(2, list.size());
			assertSame(t1, list.get(0));
			assertSame(t2, list.get(1));
			assertEquals(1, it.nextIndex());

			// Remove t1 AFTER flush
			it.remove();
			assertEquals(0, it.nextIndex());

			assertSame(t2, it.next());
			assertEquals(1, it.nextIndex());
			assertFalse(it.hasNext());
		} finally {
			list.endTickPass();
		}

		assertEquals(List.of(t2), list);
		assertTailNulled(list);
	}

	@Test
	void removeIfAfterEarlyBrokenIteration() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		list.add(t0);
		list.add(t1);
		list.add(t2);

		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			it.next();
			it.remove();
			// Break early without exhausting iterator

			assertTrue(list.removeIf(t -> ((StubTicker) t).id == 2));
			assertFalse(list.isCompacting());
		} finally {
			list.endTickPass();
		}
		assertEquals(List.of(t1), list);
		assertTailNulled(list);
	}

	@Test
	void readViewsDuringCompactionFlushLogicalState() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		t0.removed = true;
		list.add(t0);
		list.add(t1);
		list.add(t2);

		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			assertSame(t0, it.next());
			it.remove();

			// subList, stream/spliterator, equals, hashCode, toString, clone must see [t1, t2]
			assertEquals(List.of(t1, t2), list.subList(0, 2));
			assertEquals(List.of(t1, t2), list.stream().toList());
			assertEquals(List.of(t1, t2), list);
			assertEquals(List.of(t1, t2).hashCode(), list.hashCode());
			assertEquals(List.of(t1, t2).toString(), list.toString());
			assertEquals(List.of(t1, t2), list.clone());

			// Outer iteration continues normally for remaining elements
			assertTrue(it.hasNext());
			assertSame(t1, it.next());
			assertTrue(it.hasNext());
			assertSame(t2, it.next());
			assertFalse(it.hasNext());
		} finally {
			list.endTickPass();
		}
		assertTailNulled(list);
	}

	@Test
	void externalStructuralModificationFailsFastOnContinuingIterator() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		list.add(t0);
		list.add(t1);
		list.add(t2);

		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			assertSame(t0, it.next());
			it.remove();

			// External structural modification during iteration
			StubTicker t3 = new StubTicker(3);
			list.add(t3);

			// Continuing the old iterator fails fast instead of silently skipping t1, t2
			assertThrows(ConcurrentModificationException.class, it::hasNext);
			assertThrows(ConcurrentModificationException.class, it::next);
			assertThrows(ConcurrentModificationException.class, it::remove);

			assertFalse(list.isCompacting());
			assertEquals(List.of(t1, t2, t3), list);
		} finally {
			list.endTickPass();
		}
		assertTailNulled(list);
	}

	@Test
	void fastutilObjectListAddAllAbortsCompactionAndFailsFast() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		list.add(t0);
		list.add(t1);

		ObjectArrayList<TickingBlockEntity> extra = ObjectArrayList.of(t2);
		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			assertSame(t0, it.next());
			it.remove();

			assertTrue(list.addAll(1, extra));
			assertFalse(list.isCompacting());
			assertThrows(ConcurrentModificationException.class, it::hasNext);
			assertEquals(List.of(t1, t2), list);
		} finally {
			list.endTickPass();
		}
		assertTailNulled(list);
	}

	@Test
	void directRemoveAndClearOutsideTickPassBehaveLikeStandardList() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		list.add(t0);
		list.add(t1);
		list.add(t2);

		assertSame(t1, list.remove(1));
		assertTrue(list.remove(t0));
		assertEquals(List.of(t2), list);
		assertTailNulled(list);

		list.clear();
		assertTrue(list.isEmpty());
		assertTailNulled(list);
	}

	@Test
	void externalEarlyBrokenIterationOutsideTickPassDoesNotDegradeNextTickPass() throws Exception {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		StubTicker t0 = new StubTicker(0);
		StubTicker t1 = new StubTicker(1);
		StubTicker t2 = new StubTicker(2);
		t0.removed = true;
		t2.removed = true;
		list.add(t0);
		list.add(t1);
		list.add(t2);

		// External inspection breaks early outside beginTickPass()
		for (TickingBlockEntity ticker : list) {
			assertSame(t0, ticker);
			break;
		}
		assertFalse(list.isCompacting(), "External iteration outside tick pass must not activate compaction");

		// Next tick pass must still activate compacting iterator rather than falling back to super.iterator()
		list.beginTickPass();
		try {
			Iterator<TickingBlockEntity> it = list.iterator();
			assertTrue(list.isCompacting(), "Tick pass must activate compacting iterator");
			while (it.hasNext()) {
				TickingBlockEntity ticker = it.next();
				if (ticker.isRemoved()) {
					it.remove();
				}
			}
		} finally {
			list.endTickPass();
		}

		assertFalse(list.isCompacting());
		assertEquals(List.of(t1), list);
		assertTailNulled(list);
	}
}
