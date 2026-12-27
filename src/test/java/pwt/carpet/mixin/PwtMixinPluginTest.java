package pwt.carpet.mixin;

import org.junit.jupiter.api.Test;
import pwt.carpet.mixin.PwtMixinPlugin.LithiumNavigationState;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PwtMixinPluginTest {

	public static final class FakeOption {
		private final boolean enabled;

		public FakeOption(boolean enabled) {
			this.enabled = enabled;
		}

		public boolean isEnabled() {
			return this.enabled;
		}
	}

	/**
	 * Minimal mirror of Lithium's {@code LithiumConfig#getEffectiveOptionForMixin(String)}:
	 * walks package prefixes from parent to child, short-circuiting on the first disabled parent,
	 * ignores unknown keys (like {@code mixin}) and un-trimmed invalid values, and ignores JVM props.
	 */
	public static final class FakeLithiumConfig {
		private final Map<String, FakeOption> options = new HashMap<>();

		FakeLithiumConfig() {
			this.options.put("mixin.entity", new FakeOption(true));
			this.options.put("mixin.entity.inactive_navigations", new FakeOption(true));
		}

		FakeLithiumConfig withRawProperties(Map<String, String> rawProps) {
			for (Map.Entry<String, String> entry : rawProps.entrySet()) {
				String key = entry.getKey();
				String value = entry.getValue();
				if (!this.options.containsKey(key)) {
					continue;
				}
				if (value.equalsIgnoreCase("true")) {
					this.options.put(key, new FakeOption(true));
				} else if (value.equalsIgnoreCase("false")) {
					this.options.put(key, new FakeOption(false));
				}
			}
			return this;
		}

		public FakeOption getEffectiveOptionForMixin(String mixinClassName) {
			int lastSplit = 0;
			int nextSplit;
			FakeOption rule = null;
			while ((nextSplit = mixinClassName.indexOf('.', lastSplit)) != -1) {
				String key = "mixin." + mixinClassName.substring(0, nextSplit);
				FakeOption candidate = this.options.get(key);
				if (candidate != null) {
					rule = candidate;
					if (!rule.isEnabled()) {
						return rule;
					}
				}
				lastSplit = nextSplit + 1;
			}
			return rule;
		}
	}

	public static final class FakeLithiumPlugin {
		public static boolean DISABLE_ALL_MIXINS = false;
		private static Object CONFIG = null;
	}

	public static final class FakeLithiumPluginNoDisableFlag {
		private static Object CONFIG = new FakeLithiumConfig()
			.withRawProperties(Map.of("mixin.entity.inactive_navigations", "false"));
	}

	public static final class FakeLithiumPluginNullOption {
		public static boolean DISABLE_ALL_MIXINS = false;
		private static final Object CONFIG = new Object() {
			@SuppressWarnings("unused")
			public Object getEffectiveOptionForMixin(String mixinClassName) {
				return null;
			}
		};
	}

	public static final class FakeLithiumPluginThrowingConfig {
		public static boolean DISABLE_ALL_MIXINS = false;
		private static final Object CONFIG = new Object() {
			@SuppressWarnings("unused")
			public Object getEffectiveOptionForMixin(String mixinClassName) {
				throw new IllegalStateException("Simulated Lithium API change");
			}
		};
	}

	@Test
	void probesLithiumRuntimeConfigAcrossAllReviewedCases() {
		ClassLoader cl = PwtMixinPluginTest.class.getClassLoader();
		String pluginName = FakeLithiumPlugin.class.getName();

		try {
			// Default empty config -> enabled (conflict)
			FakeLithiumPlugin.DISABLE_ALL_MIXINS = false;
			FakeLithiumPlugin.CONFIG = new FakeLithiumConfig();
			assertEquals(LithiumNavigationState.ENABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// Exact mixin.entity.inactive_navigations=false -> disabled (safe)
			FakeLithiumPlugin.CONFIG = new FakeLithiumConfig()
				.withRawProperties(Map.of("mixin.entity.inactive_navigations", "false"));
			assertEquals(LithiumNavigationState.DISABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// Trailing space in value is ignored by Lithium -> remains enabled (conflict, prevents double injection)
			FakeLithiumPlugin.CONFIG = new FakeLithiumConfig()
				.withRawProperties(Map.of("mixin.entity.inactive_navigations", "false "));
			assertEquals(LithiumNavigationState.ENABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// Unknown root key mixin=false is ignored by Lithium -> remains enabled (conflict)
			FakeLithiumPlugin.CONFIG = new FakeLithiumConfig()
				.withRawProperties(Map.of("mixin", "false"));
			assertEquals(LithiumNavigationState.ENABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// Disabled parent short-circuits child=true -> Lithium disables inactive_navigations (safe)
			FakeLithiumPlugin.CONFIG = new FakeLithiumConfig()
				.withRawProperties(Map.of(
					"mixin.entity", "false",
					"mixin.entity.inactive_navigations", "true"
				));
			assertEquals(LithiumNavigationState.DISABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// DISABLE_ALL_MIXINS=true disables all Lithium mixins even if CONFIG is null
			FakeLithiumPlugin.DISABLE_ALL_MIXINS = true;
			FakeLithiumPlugin.CONFIG = null;
			assertEquals(LithiumNavigationState.DISABLED, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));

			// CONFIG=null with DISABLE_ALL_MIXINS=false -> fail-closed UNKNOWN
			FakeLithiumPlugin.DISABLE_ALL_MIXINS = false;
			FakeLithiumPlugin.CONFIG = null;
			assertEquals(LithiumNavigationState.UNKNOWN, PwtMixinPlugin.probeLithiumInactiveNavigations(cl, pluginName));
		} finally {
			FakeLithiumPlugin.DISABLE_ALL_MIXINS = false;
			FakeLithiumPlugin.CONFIG = null;
		}
	}

	@Test
	void probeFailsClosedWhenLithiumStructureChangesOrMissing() {
		ClassLoader cl = PwtMixinPluginTest.class.getClassLoader();

		// Missing optional DISABLE_ALL_MIXINS flag still works if CONFIG is valid
		assertEquals(
			LithiumNavigationState.DISABLED,
			PwtMixinPlugin.probeLithiumInactiveNavigations(cl, FakeLithiumPluginNoDisableFlag.class.getName())
		);

		// getEffectiveOptionForMixin returning null -> fail-closed UNKNOWN
		assertEquals(
			LithiumNavigationState.UNKNOWN,
			PwtMixinPlugin.probeLithiumInactiveNavigations(cl, FakeLithiumPluginNullOption.class.getName())
		);

		// Throwing config method -> fail-closed UNKNOWN
		assertEquals(
			LithiumNavigationState.UNKNOWN,
			PwtMixinPlugin.probeLithiumInactiveNavigations(cl, FakeLithiumPluginThrowingConfig.class.getName())
		);

		// Missing class -> fail-closed UNKNOWN
		assertEquals(
			LithiumNavigationState.UNKNOWN,
			PwtMixinPlugin.probeLithiumInactiveNavigations(cl, "net.caffeinemc.mods.lithium.DoesNotExist")
		);
	}

	@Test
	void guardsTisAndNavigationMixinsProperly() {
		String tisBoundMixin = "pwt.carpet.mixin.tis.BoundTickingBlockEntityMixin";
		String tisLoggerMixin = "pwt.carpet.mixin.tis.MicroTimingLoggerMixin";
		String tisSubStageMixin = "pwt.carpet.mixin.tis.TileEntitySubStageMixin";
		String navMixin = "pwt.carpet.mixin.navigation.ServerLevelNavigationMixin";
		String coreMixin = "pwt.carpet.mixin.InventoryChangeTriggerMixin";

		assertFalse(PwtMixinPlugin.shouldApplyMixin(false, false, tisBoundMixin));
		assertFalse(PwtMixinPlugin.shouldApplyMixin(false, false, tisLoggerMixin));
		assertFalse(PwtMixinPlugin.shouldApplyMixin(false, false, tisSubStageMixin));
		assertTrue(PwtMixinPlugin.shouldApplyMixin(false, false, navMixin));
		assertTrue(PwtMixinPlugin.shouldApplyMixin(false, false, coreMixin));

		assertTrue(PwtMixinPlugin.shouldApplyMixin(false, true, tisBoundMixin));
		assertTrue(PwtMixinPlugin.shouldApplyMixin(false, true, tisLoggerMixin));
		assertTrue(PwtMixinPlugin.shouldApplyMixin(false, true, tisSubStageMixin));
		assertFalse(PwtMixinPlugin.shouldApplyMixin(true, true, navMixin));
		assertTrue(PwtMixinPlugin.shouldApplyMixin(true, true, tisBoundMixin));
	}

	@Test
	void cancelsOnlyTisDirectBlockEntityTickInvokerMixinWhenTisLoaded() {
		String target = PwtMixinCanceller.TIS_DIRECT_BE_TICK_INVOKER_MIXIN;
		String other = "carpettisaddition.mixins.logger.microtiming.tickstages.tileentity.WorldMixin";

		assertFalse(PwtMixinCanceller.shouldCancel(false, target));
		assertFalse(PwtMixinCanceller.shouldCancel(false, other));
		assertTrue(PwtMixinCanceller.shouldCancel(true, target));
		assertFalse(PwtMixinCanceller.shouldCancel(true, other));
	}
}
