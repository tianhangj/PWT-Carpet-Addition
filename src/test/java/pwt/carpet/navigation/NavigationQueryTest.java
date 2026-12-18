package pwt.carpet.navigation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class NavigationQueryTest {
	private record Rider(Object own, Object effective) {}

	@Test
	void riderSharesNavigationEvenWhenVehicleIsNotTracked() {
		Object nav = new Object();
		Rider rider = new Rider(new Object(), nav);
		List<Object> hits = new ArrayList<>();
		NavigationQuery.appendDelegated(hits, List.of(rider), Rider::own, Rider::effective, n -> true);
		assertEquals(List.of(nav), hits);
		NavigationQuery.appendDelegated(hits, List.of(rider), Rider::own, Rider::effective, n -> true);
		assertEquals(List.of(nav, nav), hits);
	}

	@Test
	void shuffledHitsMatchVanillaMultiplicity() {
		Random random = new Random(7129);
		for (int trial = 0; trial < 500; trial++) {
			List<Rider> riders = new ArrayList<>();
			List<Object> hits = new ArrayList<>();
			List<Object> expected = new ArrayList<>();
			Object miss = new Object();
			for (int i = random.nextInt(30); i > 0; i--) {
				Object mount = random.nextBoolean() ? new Object() : miss;
				if (mount != miss) {
					hits.add(mount);
					expected.add(mount);
				}
				for (int j = random.nextInt(4); j > 0; j--) {
					Object own = new Object();
					Object effective = random.nextBoolean() ? own : mount;
					riders.add(new Rider(own, effective));
					if (effective == own) hits.add(own);
					if (effective != miss) expected.add(effective);
				}
			}
			Collections.shuffle(hits, random);
			NavigationQuery.appendDelegated(hits, riders, Rider::own, Rider::effective, n -> n != miss);
			assertEquals(-1, NavigationQuery.firstDifference(hits, expected));
			for (Object nav : expected) assertTrue(hits.remove(nav));
			assertTrue(hits.isEmpty());
		}
	}

	@Test
	void nonControllingPassengerAlreadyHandledByIndex() {
		Object nav = new Object();
		List<Object> hits = new ArrayList<>(List.of(nav, new Object()));
		NavigationQuery.appendDelegated(hits, List.of(new Rider(nav, nav)), Rider::own, Rider::effective,
			n -> { throw new AssertionError("retested own path"); });
		assertEquals(2, hits.size());
	}

	@Test
	void comparesIdentityAndRepetitionsIgnoringOrder() {
		String a = new String("a");
		String b = new String("a");
		assertEquals(-1, NavigationQuery.firstDifference(List.of(a, b), List.of(b, a)));
		assertEquals(0, NavigationQuery.firstDifference(List.of(a, a), List.of(b, a)));
		assertEquals(1, NavigationQuery.firstDifference(List.of(a), List.of(a, a)));
		assertEquals(1, NavigationQuery.firstDifference(List.of(a, a), List.of(a)));
		assertEquals(-1, NavigationQuery.firstDifference(List.of(a, a), List.of(a, a)));
	}

	@Test
	void limiterRecoversAfterTwentyTicksAndClockReset() {
		VerificationLogLimiter limiter = new VerificationLogLimiter();
		for (int i = 0; i < 10; i++) assertTrue(limiter.allow(500));
		assertFalse(limiter.allow(519));
		assertTrue(limiter.allow(520));
		assertTrue(limiter.allow(1));
	}
}
