package pwt.carpet.navigation;

import java.util.List;

public final class NavigationQuery {
	private NavigationQuery() {}

	/**
	 * Debug only. Compares two navigation lists position-by-position using object identity ({@code ==}),
	 * preserving exact traversal order and duplicate occurrences. Returns the first mismatching index
	 * (or the shorter list's size if one is a prefix of the other), or {@code -1} when identical.
	 */
	public static int firstDifference(List<?> actual, List<?> expected) {
		int shared = Math.min(actual.size(), expected.size());
		for (int i = 0; i < shared; i++) {
			if (actual.get(i) != expected.get(i)) {
				return i;
			}
		}
		return actual.size() == expected.size() ? -1 : shared;
	}
}
