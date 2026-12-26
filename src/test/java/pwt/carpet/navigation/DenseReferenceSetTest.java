package pwt.carpet.navigation;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DenseReferenceSetTest {

	@Test
	void usesIdentityEqualityNotEquals() {
		DenseReferenceSet<String> set = new DenseReferenceSet<>();
		String a1 = new String("mob");
		String a2 = new String("mob");

		assertTrue(set.add(a1));
		assertFalse(set.add(a1));
		assertTrue(set.add(a2));
		assertEquals(2, set.size());
		assertTrue(set.contains(a1));
		assertTrue(set.contains(a2));

		assertTrue(set.remove(a1));
		assertFalse(set.contains(a1));
		assertTrue(set.contains(a2));
		assertEquals(1, set.size());
	}

	@Test
	void promotesToMapAboveThresholdAndDemotesAndTrimsOnShrink() {
		DenseReferenceSet<Object> set = new DenseReferenceSet<>();
		Object[] items = new Object[128];
		for (int i = 0; i < items.length; i++) {
			items[i] = new Object();
			assertTrue(set.add(items[i]));
			assertFalse(set.add(items[i]));
		}
		assertEquals(128, set.size());
		assertTrue(set.hasIndexMap(), "Should promote to index map above MAP_THRESHOLD");

		// Remove from front, middle, and back to stress swap-with-last index updates
		for (int i = 0; i < 120; i++) {
			assertTrue(set.remove(items[i]));
			assertFalse(set.remove(items[i]));
			assertFalse(set.contains(items[i]));
		}
		assertEquals(8, set.size());
		assertFalse(set.hasIndexMap(), "Should drop index map once size <= MAP_SHRINK_THRESHOLD");
		assertTrue(set.backingLength() <= 16, "Should trim backing array after large spike");

		Set<Object> remaining = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		Object[] raw = set.rawElements();
		for (int i = 0; i < set.size(); i++) {
			assertNotNull(raw[i]);
			remaining.add(raw[i]);
		}
		assertEquals(8, remaining.size());
		for (int i = 120; i < 128; i++) {
			assertTrue(remaining.contains(items[i]));
			assertTrue(set.contains(items[i]));
		}

		set.clear();
		assertTrue(set.isEmpty());
		assertEquals(0, set.size());
		assertFalse(set.hasIndexMap());
		assertEquals(0, set.backingLength());
	}

	@Test
	void removeLastElementAndSingleElementLeaveDenseArrayClean() {
		DenseReferenceSet<Object> set = new DenseReferenceSet<>();
		Object a = new Object();
		Object b = new Object();
		set.add(a);
		set.add(b);
		assertTrue(set.remove(b));
		assertEquals(1, set.size());
		assertSame(a, set.rawElements()[0]);
		assertNull(set.rawElements()[1]);

		assertTrue(set.remove(a));
		assertTrue(set.isEmpty());
		assertNull(set.rawElements()[0]);
	}

	@Test
	void rawElementsMatchesAllPresentItemsWithNoDuplicates() {
		DenseReferenceSet<Integer> set = new DenseReferenceSet<>();
		for (int i = 0; i < 50; i++) {
			set.add(Integer.valueOf(i + 1000));
		}
		Set<Object> seen = new HashSet<>();
		Object[] raw = set.rawElements();
		for (int i = 0; i < set.size(); i++) {
			assertTrue(seen.add(raw[i]));
		}
		assertEquals(50, seen.size());
	}
}
