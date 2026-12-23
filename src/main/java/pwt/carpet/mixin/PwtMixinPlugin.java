package pwt.carpet.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Mixin config plugin for PWT Carpet Addition.
 *
 * <p>Detects whether Lithium's {@code mixin.entity.inactive_navigations} is active and safely
 * skips PWT's spatial navigation mixins to avoid Mixin conflicts on {@code ServerLevel.sendBlockUpdated}.
 * Also guards optional Carpet TIS Addition compatibility mixins behind {@code carpet-tis-addition} detection.
 */
public class PwtMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("pwt-carpet-addition");
	private static final String NAVIGATION_MIXIN_PREFIX = "pwt.carpet.mixin.navigation.";
	private static final String TIS_MOD_ID = "carpet-tis-addition";
	private static final String TIS_MIXIN_PREFIX = "pwt.carpet.mixin.tis.";
	private static volatile boolean lithiumNavigationConflictDetected = false;
	private static volatile boolean tisAdditionLoaded = false;

	public static boolean isLithiumNavigationConflictDetected() {
		return lithiumNavigationConflictDetected;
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
		if (loader.isModLoaded("lithium")) {
			Path lithiumConfig = loader.getConfigDir().resolve("lithium.properties");
			boolean disabled = isLithiumInactiveNavigationsDisabled(lithiumConfig, System.getProperties());
			if (!disabled) {
				lithiumNavigationConflictDetected = true;
				LOGGER.warn(
					"[PWT-Carpet-Addition] Detected Lithium with 'mixin.entity.inactive_navigations' enabled. "
						+ "Skipping PWT spatial navigation mixins to prevent a Mixin conflict on ServerLevel.sendBlockUpdated. "
						+ "To enable 'optimizeNavigationBlockUpdates', add 'mixin.entity.inactive_navigations=false' "
						+ "to config/lithium.properties and restart the server."
				);
			} else {
				lithiumNavigationConflictDetected = false;
				LOGGER.info(
					"[PWT-Carpet-Addition] Lithium detected with 'mixin.entity.inactive_navigations=false'; "
						+ "spatial navigation optimization mixins will be applied."
				);
			}
		}
	}

	/**
	 * Checks whether Lithium's {@code mixin.entity.inactive_navigations} option is explicitly disabled
	 * via JVM system properties or {@code config/lithium.properties}, following Lithium's option-tree
	 * precedence: more specific options override their parents
	 * ({@code mixin.entity.inactive_navigations} &gt; {@code mixin.entity} &gt; {@code mixin}),
	 * and within the same option key JVM system properties override {@code lithium.properties}.
	 */
	public static boolean isLithiumInactiveNavigationsDisabled(Path lithiumConfigPath, Properties systemProperties) {
		Properties fileProps = null;
		if (lithiumConfigPath != null && Files.isRegularFile(lithiumConfigPath)) {
			Properties loaded = new Properties();
			try (Reader reader = Files.newBufferedReader(lithiumConfigPath, StandardCharsets.UTF_8)) {
				loaded.load(reader);
				fileProps = loaded;
			} catch (IOException e) {
				LOGGER.warn("[PWT-Carpet-Addition] Failed to read {}: {}", lithiumConfigPath, e.getMessage());
			}
		}

		for (String key : new String[]{"mixin.entity.inactive_navigations", "mixin.entity", "mixin"}) {
			String value = resolveOptionValue(key, systemProperties, fileProps);
			if (value != null) {
				return isFalse(value);
			}
		}
		return false;
	}

	private static String resolveOptionValue(String optionKey, Properties systemProperties, Properties fileProps) {
		if (systemProperties != null) {
			String sysVal = systemProperties.getProperty("lithium." + optionKey);
			if (sysVal != null) {
				return sysVal;
			}
		}
		if (fileProps != null) {
			return fileProps.getProperty(optionKey);
		}
		return null;
	}

	private static boolean isFalse(String value) {
		return value != null && "false".equalsIgnoreCase(value.trim());
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return shouldApplyMixin(lithiumNavigationConflictDetected, tisAdditionLoaded, mixinClassName);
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
