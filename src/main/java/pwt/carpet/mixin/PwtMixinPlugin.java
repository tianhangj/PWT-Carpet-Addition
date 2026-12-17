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
 */
public class PwtMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("pwt-carpet-addition");
	private static final String NAVIGATION_MIXIN_PREFIX = "pwt.carpet.mixin.navigation.";
	private static volatile boolean lithiumNavigationConflictDetected = false;

	public static boolean isLithiumNavigationConflictDetected() {
		return lithiumNavigationConflictDetected;
	}

	@Override
	public void onLoad(String mixinPackage) {
		FabricLoader loader = FabricLoader.getInstance();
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
	 * via JVM system properties or {@code config/lithium.properties}.
	 */
	public static boolean isLithiumInactiveNavigationsDisabled(Path lithiumConfigPath, Properties systemProperties) {
		if (isFalse(systemProperties.getProperty("lithium.mixin.entity.inactive_navigations"))
			|| isFalse(systemProperties.getProperty("lithium.mixin.entity"))) {
			return true;
		}
		if (lithiumConfigPath != null && Files.isRegularFile(lithiumConfigPath)) {
			Properties props = new Properties();
			try (Reader reader = Files.newBufferedReader(lithiumConfigPath, StandardCharsets.UTF_8)) {
				props.load(reader);
				if (isFalse(props.getProperty("mixin.entity.inactive_navigations"))
					|| isFalse(props.getProperty("mixin.entity"))) {
					return true;
				}
			} catch (IOException e) {
				LOGGER.warn("[PWT-Carpet-Addition] Failed to read {}: {}", lithiumConfigPath, e.getMessage());
			}
		}
		return false;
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
		if (lithiumNavigationConflictDetected && mixinClassName.startsWith(NAVIGATION_MIXIN_PREFIX)) {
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
