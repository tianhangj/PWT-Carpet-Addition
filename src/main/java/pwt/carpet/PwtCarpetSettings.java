package pwt.carpet;

import carpet.CarpetServer;
import carpet.api.settings.CarpetRule;
import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;
import carpet.api.settings.Validator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import pwt.carpet.mixin.PwtMixinPlugin;
import pwt.carpet.navigation.SpatialNavigationServerLevel;
import pwt.carpet.util.FakePlayerTrackingChunkMap;
import pwt.carpet.util.FakePlayerTrackingHelper;

public class PwtCarpetSettings {
	public static final String PWT = "pwt";

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean disableFakePlayerInventoryChangeTrigger = false;

	@Rule(
		categories = {RuleCategory.OPTIMIZATION, PWT},
		validators = SkipFakePlayerEntityTrackingValidator.class
	)
	public static boolean skipFakePlayerEntityTracking = false;

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean optimizeStationaryMinecartCollision = false;

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean optimizeBlockEntityTickerRemoval = false;

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean cacheBlockEntityRemovedState = false;

	@Rule(
		categories = {RuleCategory.OPTIMIZATION, PWT},
		validators = SpatialNavigationValidator.class
	)
	public static boolean optimizeNavigationBlockUpdates = false;

	@Rule(
		categories = {PWT},
		validators = VerifySpatialNavigationValidator.class
	)
	public static boolean verifySpatialNavigationIndex = false;

	@Rule(categories = {RuleCategory.COMMAND, PWT})
	public static boolean allowCheckCarpetRules = false;

	@Rule(
		categories = {RuleCategory.OPTIMIZATION, PWT},
		validators = LazyTisTileEntitySubStageValidator.class
	)
	public static boolean lazyTisTileEntitySubStage = false;

	public static class SpatialNavigationValidator extends Validator<Boolean> {
		@Override
		public Boolean validate(
			@Nullable CommandSourceStack source,
			CarpetRule<Boolean> changingRule,
			Boolean newValue,
			String userInput
		) {
			if (Boolean.TRUE.equals(newValue) && PwtMixinPlugin.isLithiumNavigationConflictDetected()) {
				String warning = PwtMixinPlugin.isLithiumNavigationStateUnknown()
					? "[PWT-Carpet-Addition] optimizeNavigationBlockUpdates is inactive because Lithium is installed "
						+ "and the effective state of 'mixin.entity.inactive_navigations' could not be confirmed "
						+ "(PWT spatial navigation mixins were skipped to prevent double injection)."
					: "[PWT-Carpet-Addition] optimizeNavigationBlockUpdates is inactive because Lithium's "
						+ "'mixin.entity.inactive_navigations' is enabled. Add 'mixin.entity.inactive_navigations=false' "
						+ "(without trailing spaces) to config/lithium.properties and restart the server.";
				PwtCarpetAddition.LOGGER.warn(warning);
				if (source != null) {
					source.sendFailure(Component.literal(warning));
				}
				return null;
			}

			MinecraftServer server = source != null ? source.getServer() : CarpetServer.minecraft_server;
			if (server != null) {
				for (ServerLevel level : server.getAllLevels()) {
					if (level instanceof SpatialNavigationServerLevel spatialLevel) {
						if (Boolean.TRUE.equals(newValue)) {
							spatialLevel.pwt$rebuildSpatialNavigationIndex();
						} else {
							spatialLevel.pwt$clearSpatialNavigationIndex();
						}
					}
				}
			}
			return newValue;
		}
	}

	public static class VerifySpatialNavigationValidator extends Validator<Boolean> {
		@Override
		public Boolean validate(
			@Nullable CommandSourceStack source,
			CarpetRule<Boolean> changingRule,
			Boolean newValue,
			String userInput
		) {
			if (Boolean.TRUE.equals(newValue) && PwtMixinPlugin.isLithiumNavigationConflictDetected()) {
				String warning = PwtMixinPlugin.isLithiumNavigationStateUnknown()
					? "[PWT-Carpet-Addition] verifySpatialNavigationIndex is inactive because Lithium is installed "
						+ "and the effective state of 'mixin.entity.inactive_navigations' could not be confirmed "
						+ "(PWT spatial navigation mixins were skipped)."
					: "[PWT-Carpet-Addition] verifySpatialNavigationIndex is inactive because Lithium's "
						+ "'mixin.entity.inactive_navigations' is enabled and PWT spatial navigation mixins were skipped. "
						+ "Add 'mixin.entity.inactive_navigations=false' (without trailing spaces) to "
						+ "config/lithium.properties and restart the server.";
				PwtCarpetAddition.LOGGER.warn(warning);
				if (source != null) {
					source.sendFailure(Component.literal(warning));
				}
				return null;
			}
			if (Boolean.TRUE.equals(newValue) && !PwtCarpetSettings.optimizeNavigationBlockUpdates && source != null) {
				source.sendSuccess(
					() -> Component.literal(
						"[PWT-Carpet-Addition] Note: optimizeNavigationBlockUpdates is currently false; "
							+ "verifySpatialNavigationIndex will only run once optimizeNavigationBlockUpdates is enabled."
					),
					false
				);
			}
			return newValue;
		}
	}

	public static class SkipFakePlayerEntityTrackingValidator extends Validator<Boolean> {
		@Override
		public Boolean validate(
			@Nullable CommandSourceStack source,
			CarpetRule<Boolean> changingRule,
			Boolean newValue,
			String userInput
		) {
			boolean skip = Boolean.TRUE.equals(newValue);
			boolean previous = PwtCarpetSettings.skipFakePlayerEntityTracking;
			MinecraftServer server = source != null ? source.getServer() : CarpetServer.minecraft_server;
			if (server != null && skip != previous) {
				// Update flag before syncing so re-enabling tracking isn't cancelled by our own updatePlayer guard.
				PwtCarpetSettings.skipFakePlayerEntityTracking = skip;
				try {
					for (ServerLevel level : server.getAllLevels()) {
						if (level.getChunkSource().chunkMap instanceof FakePlayerTrackingChunkMap trackingChunkMap) {
							for (ServerPlayer player : level.players()) {
								if (FakePlayerTrackingHelper.isSkippableFakePlayer(player)) {
									trackingChunkMap.pwt$syncFakePlayerTracking(player, skip);
								}
							}
						}
					}
				} catch (RuntimeException e) {
					PwtCarpetSettings.skipFakePlayerEntityTracking = previous;
					throw e;
				}
			}
			return newValue;
		}
	}

	public static class LazyTisTileEntitySubStageValidator extends Validator<Boolean> {
		@Override
		public Boolean validate(
			@Nullable CommandSourceStack source,
			CarpetRule<Boolean> changingRule,
			Boolean newValue,
			String userInput
		) {
			if (Boolean.TRUE.equals(newValue) && !PwtMixinPlugin.isTisAdditionLoaded()) {
				String warning = "[PWT-Carpet-Addition] lazyTisTileEntitySubStage is inactive because "
					+ "Carpet TIS Addition ('carpet-tis-addition') is not installed.";
				PwtCarpetAddition.LOGGER.warn(warning);
				if (source != null) {
					source.sendFailure(Component.literal(warning));
				}
				return null;
			}
			return newValue;
		}
	}
}
