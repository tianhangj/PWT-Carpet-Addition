package pwt.carpet.util;

public final class StationaryMinecartCollisionHelper {
	public static final double MIN_STATIONARY_DY = -0.08;
	public static final double HORIZONTAL_OVERLAP_EPSILON = 1.0E-7;

	private StationaryMinecartCollisionHelper() {
	}

	/**
	 * Matches stationary ground-resting minecarts experiencing downward gravity only:
	 * onGround && dx == 0 && dz == 0 && dy in [-0.08, 0).
	 */
	public static boolean isCandidateMovement(boolean onGround, double dx, double dy, double dz) {
		return onGround && dx == 0.0 && dz == 0.0 && dy < 0.0 && dy >= MIN_STATIONARY_DY;
	}

	/**
	 * Checks whether the entity's bounding box bottom rests exactly on the top face of the given block row.
	 */
	public static boolean isAlignedToFullBlockTop(double boxMinY, int supportY) {
		return boxMinY == (supportY + 1.0);
	}

	/**
	 * Computes the integer block Y directly beneath a bounding box bottom face.
	 */
	public static int supportBlockY(double boxMinY) {
		return floor(boxMinY) - 1;
	}

	/**
	 * Returns true if any block position within the horizontal footprint (shrunk by vanilla's 1e-7
	 * collision overlap tolerance) satisfies the supplied support predicate.
	 */
	public static boolean hasSupportingBlock(
		double minX,
		double maxX,
		double minZ,
		double maxZ,
		int supportY,
		SupportPredicate predicate
	) {
		double shrunkMinX = minX + HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMaxX = maxX - HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMinZ = minZ + HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMaxZ = maxZ - HORIZONTAL_OVERLAP_EPSILON;
		if (shrunkMinX >= shrunkMaxX || shrunkMinZ >= shrunkMaxZ) {
			return false;
		}

		int minBlockX = floor(shrunkMinX);
		int maxBlockX = floor(shrunkMaxX);
		int minBlockZ = floor(shrunkMinZ);
		int maxBlockZ = floor(shrunkMaxZ);

		if (minBlockX > maxBlockX || minBlockZ > maxBlockZ) {
			return false;
		}

		for (int x = minBlockX; x <= maxBlockX; x++) {
			for (int z = minBlockZ; z <= maxBlockZ; z++) {
				if (predicate.isFullSupport(x, supportY, z)) {
					return true;
				}
			}
		}
		return false;
	}

	private static int floor(double value) {
		int i = (int) value;
		return value < (double) i ? i - 1 : i;
	}

	@FunctionalInterface
	public interface SupportPredicate {
		boolean isFullSupport(int x, int y, int z);
	}
}
