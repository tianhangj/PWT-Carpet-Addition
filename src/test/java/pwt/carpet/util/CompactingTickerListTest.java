package pwt.carpet.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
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
		Iterator<TickingBlockEntity> it = list.iterator();
		assertFalse(it.hasNext());
		assertThrows(NoSuchElementException.class, it::next);
		assertFalse(list.isCompacting());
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
	void iteratorContractExceptions() {
		CompactingTickerList list = new CompactingTickerList(() -> true);
		list.add(new StubTicker(0));
		list.add(new StubTicker(1));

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
}
