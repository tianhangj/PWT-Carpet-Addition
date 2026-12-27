package pwt.carpet.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

/**
 * Mixin config plugin for PWT Carpet Addition.
 *
 * <p>Queries Lithium's actual runtime {@code LithiumConfig} state (after all mixin plugins have
 * run {@code onLoad}) to determine whether Lithium's {@code mixin.entity.inactive_navigations}
 * module is enabled, failing closed (skipping PWT's spatial navigation mixins) if Lithium's
 * effective state cannot be confirmed. Also guards optional Carpet TIS Addition compatibility
 * mixins behind {@code carpet-tis-addition} detection.
 */
public class PwtMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("pwt-carpet-addition");
	private static final String NAVIGATION_MIXIN_PREFIX = "pwt.carpet.mixin.navigation.";
	private static final String LITHIUM_MOD_ID = "lithium";
	private static final String LITHIUM_MIXIN_PLUGIN_CLASS = "net.caffeinemc.mods.lithium.mixin.LithiumMixinPlugin";
	private static final String LITHIUM_INACTIVE_NAVIGATIONS_MIXIN = "entity.inactive_navigations.ServerWorldMixin";
	private static final String TIS_MOD_ID = "carpet-tis-addition";
	private static final String TIS_MIXIN_PREFIX = "pwt.carpet.mixin.tis.";

	public enum LithiumNavigationState {
		/** Lithium is not installed. */
		NOT_APPLICABLE,
		/** Lithium is installed and confirmed to have {@code mixin.entity.inactive_navigations} disabled. */
		DISABLED,
		/** Lithium is installed and confirmed to have {@code mixin.entity.inactive_navigations} enabled. */
		ENABLED,
		/** Lithium is installed, but its effective module state could not be confirmed (fail-closed). */
		UNKNOWN
	}

	private static final Object LITHIUM_LOCK = new Object();
	private static volatile boolean lithiumLoaded = false;
	private static volatile boolean lithiumConflictResolved = true;
	private static volatile LithiumNavigationState lithiumNavigationState = LithiumNavigationState.NOT_APPLICABLE;
	private static volatile boolean tisAdditionLoaded = false;

	public static LithiumNavigationState getLithiumNavigationState() {
		ensureLithiumConflictResolved();
		return lithiumNavigationState;
	}

	public static boolean isLithiumNavigationConflictDetected() {
		LithiumNavigationState state = getLithiumNavigationState();
		return state == LithiumNavigationState.ENABLED || state == LithiumNavigationState.UNKNOWN;
	}

	public static boolean isLithiumNavigationStateUnknown() {
		return getLithiumNavigationState() == LithiumNavigationState.UNKNOWN;
	}

	public static boolean isTisAdditionLoaded() {
		return tisAdditionLoaded;
	}

	@Override
	public void onLoad(String mixinPackage) {
		FabricLoader loader = FabricLoader.getInstance();
		tisAdditionLoaded = loader.isModLoaded(TIS_MOD_ID);
		if (tisAdditionLoaded) {
			LOGGER.info(
				"[PWT-Carpet-Addition] Carpet TIS Addition detected; lazy TileEntitySubStage optimization mixins will be applied."
			);
		}
		lithiumLoaded = loader.isModLoaded(LITHIUM_MOD_ID);
		if (lithiumLoaded) {
			// Defer probing LithiumMixinPlugin.CONFIG until prepareConfigs() (shouldApplyMixin),
			// after every mod's IMixinConfigPlugin.onLoad() has completed.
			lithiumNavigationState = LithiumNavigationState.UNKNOWN;
			lithiumConflictResolved = false;
		} else {
			lithiumNavigationState = LithiumNavigationState.NOT_APPLICABLE;
			lithiumConflictResolved = true;
		}
	}

	private static void ensureLithiumConflictResolved() {
		if (lithiumConflictResolved) {
			return;
		}
		synchronized (LITHIUM_LOCK) {
			if (lithiumConflictResolved) {
				return;
			}
			if (!lithiumLoaded) {
				lithiumNavigationState = LithiumNavigationState.NOT_APPLICABLE;
				lithiumConflictResolved = true;
				return;
			}
			LithiumNavigationState state = probeLithiumInactiveNavigations(
				PwtMixinPlugin.class.getClassLoader(),
				LITHIUM_MIXIN_PLUGIN_CLASS
			);
			lithiumNavigationState = state;
			lithiumConflictResolved = true;

			switch (state) {
				case DISABLED -> LOGGER.info(
					"[PWT-Carpet-Addition] Lithium detected with 'mixin.entity.inactive_navigations' effectively disabled; "
						+ "spatial navigation optimization mixins will be applied."
				);
				case ENABLED -> LOGGER.warn(
					"[PWT-Carpet-Addition] Detected Lithium with 'mixin.entity.inactive_navigations' enabled. "
						+ "Skipping PWT spatial navigation mixins to prevent a Mixin conflict on ServerLevel.sendBlockUpdated. "
						+ "To enable 'optimizeNavigationBlockUpdates', add 'mixin.entity.inactive_navigations=false' "
						+ "(without trailing spaces) to config/lithium.properties and restart the server."
				);
				case UNKNOWN -> LOGGER.warn(
					"[PWT-Carpet-Addition] Detected Lithium, but could not confirm the effective state of "
						+ "'mixin.entity.inactive_navigations'. Skipping PWT spatial navigation mixins (fail-closed) "
						+ "to prevent double injection on ServerLevel.sendBlockUpdated."
				);
				case NOT_APPLICABLE -> {
				}
			}
		}
	}

	/**
	 * Queries Lithium's live runtime {@code LithiumMixinPlugin} / {@code LithiumConfig} to read the
	 * exact effective option for {@code entity.inactive_navigations.ServerWorldMixin}, including
	 * Lithium's own property parsing, parent short-circuiting, mod overrides, compat rules,
	 * dependencies, and {@code DISABLE_ALL_MIXINS}. Returns {@link LithiumNavigationState#UNKNOWN}
	 * (fail-closed) if Lithium's state cannot be confirmed.
	 */
	static LithiumNavigationState probeLithiumInactiveNavigations(ClassLoader classLoader, String pluginClassName) {
		try {
			Class<?> pluginClass = Class.forName(pluginClassName, true, classLoader);
			try {
				Field disableAllField = pluginClass.getDeclaredField("DISABLE_ALL_MIXINS");
				disableAllField.setAccessible(true);
				if (Boolean.TRUE.equals(disableAllField.get(null))) {
					return LithiumNavigationState.DISABLED;
				}
			} catch (NoSuchFieldException ignored) {
				// Optional test flag; proceed to CONFIG inspection.
			}

			Field configField = pluginClass.getDeclaredField("CONFIG");
			configField.setAccessible(true);
			Object config = configField.get(null);
			if (config == null) {
				LOGGER.warn(
					"[PWT-Carpet-Addition] LithiumMixinPlugin.CONFIG is null while probing '{}'; failing closed.",
					LITHIUM_INACTIVE_NAVIGATIONS_MIXIN
				);
				return LithiumNavigationState.UNKNOWN;
			}

			Method getEffectiveOption = config.getClass().getMethod("getEffectiveOptionForMixin", String.class);
			getEffectiveOption.setAccessible(true);
			Object option = getEffectiveOption.invoke(config, LITHIUM_INACTIVE_NAVIGATIONS_MIXIN);
			if (option == null) {
				LOGGER.warn(
					"[PWT-Carpet-Addition] LithiumConfig.getEffectiveOptionForMixin('{}') returned null; failing closed.",
					LITHIUM_INACTIVE_NAVIGATIONS_MIXIN
				);
				return LithiumNavigationState.UNKNOWN;
			}

			Method isEnabled = option.getClass().getMethod("isEnabled");
			isEnabled.setAccessible(true);
			Object enabled = isEnabled.invoke(option);
			if (!(enabled instanceof Boolean active)) {
				LOGGER.warn(
					"[PWT-Carpet-Addition] Unexpected return value '{}' from Lithium Option.isEnabled(); failing closed.",
					enabled
				);
				return LithiumNavigationState.UNKNOWN;
			}
			return active ? LithiumNavigationState.ENABLED : LithiumNavigationState.DISABLED;
		} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
			LOGGER.warn(
				"[PWT-Carpet-Addition] Failed to inspect Lithium runtime configuration ({}): {}",
				pluginClassName,
				e.toString()
			);
			return LithiumNavigationState.UNKNOWN;
		}
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		ensureLithiumConflictResolved();
		return shouldApplyMixin(isLithiumNavigationConflictDetected(), tisAdditionLoaded, mixinClassName);
	}

	static boolean shouldApplyMixin(boolean lithiumConflict, boolean tisLoaded, String mixinClassName) {
		if (lithiumConflict && mixinClassName.startsWith(NAVIGATION_MIXIN_PREFIX)) {
			return false;
		}
		if (!tisLoaded && mixinClassName.startsWith(TIS_MIXIN_PREFIX)) {
			return false;
		}
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
