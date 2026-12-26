package pwt.carpet.navigation;

import java.util.IdentityHashMap;
import java.util.List;

public final class NavigationQuery {
	private NavigationQuery() {}

	/** Debug only. Returns the first missing vanilla occurrence, expected.size() for extras, or -1. */
	public static int firstDifference(List<?> actual, List<?> expected) {
		if (actual.isEmpty() && expected.isEmpty()) {
			return -1;
		}
		IdentityHashMap<Object, Integer> counts = new IdentityHashMap<>(actual.size());
		for (Object nav : actual) {
			counts.merge(nav, 1, Integer::sum);
		}
		for (int i = 0; i < expected.size(); i++) {
			Object nav = expected.get(i);
			int count = counts.getOrDefault(nav, 0);
			if (count == 0) {
				return i;
			}
			counts.put(nav, count - 1);
		}
		return actual.size() == expected.size() ? -1 : expected.size();
	}
}
