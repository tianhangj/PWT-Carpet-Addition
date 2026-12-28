package pwt.carpet.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationaryMinecartCollisionHelperTest {
	@Test
	void candidateMovementMatchesStationaryGravityRange() {
		assertTrue(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, -0.04, 0.0));
		assertTrue(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, -0.08, 0.0));
		assertTrue(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, -1.0E-6, 0.0));

		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(false, 0.0, -0.04, 0.0));
		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.01, -0.04, 0.0));
		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, -0.04, -0.01));
		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, 0.0, 0.0));
		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, 0.04, 0.0));
		assertFalse(StationaryMinecartCollisionHelper.isCandidateMovement(true, 0.0, -0.0801, 0.0));
	}

	@Test
	void alignmentRequiresExactFullBlockTop() {
		assertEquals(63, StationaryMinecartCollisionHelper.supportBlockY(64.0));
		assertEquals(-65, StationaryMinecartCollisionHelper.supportBlockY(-64.0));

		assertTrue(StationaryMinecartCollisionHelper.isAlignedToFullBlockTop(64.0, 63));
		assertFalse(StationaryMinecartCollisionHelper.isAlignedToFullBlockTop(64.5, 63));
		assertFalse(StationaryMinecartCollisionHelper.isAlignedToFullBlockTop(64.0001, 63));
		assertFalse(StationaryMinecartCollisionHelper.isAlignedToFullBlockTop(63.9999999, 63));
	}

	@Test
	void horizontalFootprintChecksOnlyPositivelyOverlappingBlocks() {
		// Box sits strictly inside block (0, 63, 0) even though boundaries touch 1.0.
		assertFalse(StationaryMinecartCollisionHelper.hasSupportingBlock(
			0.0, 1.0, 0.0, 1.0, 63,
			(x, y, z) -> x == 1 || z == 1
		));

		// Box straddles (0, 63, 0) and (1, 63, 0); full block at (1, 63, 0) supports it.
		assertTrue(StationaryMinecartCollisionHelper.hasSupportingBlock(
			0.5, 1.48, -0.49, 0.49, 63,
			(x, y, z) -> x == 1 && z == 0
		));

		// Degenerate zero-width box returns false.
		assertFalse(StationaryMinecartCollisionHelper.hasSupportingBlock(
			0.5, 0.5, 0.0, 1.0, 63,
			(x, y, z) -> true
		));
	}

	@Test
	void negativeCoordinatesFloorCorrectly() {
		assertEquals(-1, StationaryMinecartCollisionHelper.supportBlockY(0.0));
		assertEquals(-6, StationaryMinecartCollisionHelper.supportBlockY(-5.0));

		assertTrue(StationaryMinecartCollisionHelper.hasSupportingBlock(
			-1.49, -0.51, -2.49, -1.51, -6,
			(x, y, z) -> x == -2 && y == -6 && z == -2
		));
	}
}
