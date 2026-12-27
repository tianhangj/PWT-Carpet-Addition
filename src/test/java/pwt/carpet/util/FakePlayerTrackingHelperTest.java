package pwt.carpet.util;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FakePlayerTrackingHelperTest {
	@Test
	void selectSelfOnlyReturnsSingletonWhenPresent() {
		Int2ObjectMap<String> map = new Int2ObjectOpenHashMap<>();
		map.put(1, "warden");
		map.put(42, "fake_player");
		map.put(99, "minecart");

		ObjectCollection<String> selected = FakePlayerTrackingHelper.selectSelfOnly(map, 42);
		assertEquals(1, selected.size());
		assertSame("fake_player", selected.iterator().next());
	}

	@Test
	void selectSelfOnlyReturnsEmptyWhenAbsent() {
		Int2ObjectMap<String> map = new Int2ObjectOpenHashMap<>();
		map.put(1, "warden");
		map.put(2, "shulker");

		ObjectCollection<String> selected = FakePlayerTrackingHelper.selectSelfOnly(map, 42);
		assertTrue(selected.isEmpty());
	}
}
