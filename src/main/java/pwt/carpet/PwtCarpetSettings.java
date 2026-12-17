package pwt.carpet;

import carpet.api.settings.CarpetRule;
import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;
import carpet.api.settings.Validator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import pwt.carpet.mixin.PwtMixinPlugin;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

public class PwtCarpetSettings {
	public static final String PWT = "pwt";

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean disableFakePlayerInventoryChangeTrigger = false;

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean optimizeBlockEntityTickerRemoval = false;

	@Rule(
		categories = {RuleCategory.OPTIMIZATION, PWT},
		validators = SpatialNavigationValidator.class
	)
	public static boolean optimizeNavigationBlockUpdates = false;

	@Rule(categories = {RuleCategory.OPTIMIZATION, PWT})
	public static boolean verifySpatialNavigationIndex = false;

	public static class SpatialNavigationValidator extends Validator<Boolean> {
		@Override
		public Boolean validate(
			@Nullable CommandSourceStack source,
			CarpetRule<Boolean> changingRule,
			Boolean newValue,
			String userInput
		) {
			if (Boolean.TRUE.equals(newValue) && PwtMixinPlugin.isLithiumNavigationConflictDetected()) {
				String warning = "[PWT-Carpet-Addition] optimizeNavigationBlockUpdates is inactive because Lithium's "
					+ "'mixin.entity.inactive_navigations' is enabled. Add 'mixin.entity.inactive_navigations=false' "
					+ "to config/lithium.properties and restart the server.";
				PwtCarpetAddition.LOGGER.warn(warning);
				if (source != null) {
					source.sendFailure(Component.literal(warning));
				}
				return newValue;
			}

			if (source != null) {
				MinecraftServer server = source.getServer();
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
			}
			return newValue;
		}
	}
}
