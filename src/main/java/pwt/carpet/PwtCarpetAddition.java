package pwt.carpet;

import carpet.CarpetExtension;
import carpet.CarpetServer;
import carpet.utils.Translations;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

public class PwtCarpetAddition implements ModInitializer, CarpetExtension {
	public static final String MOD_ID = "pwt-carpet-addition";
	public static final String MOD_NAME = "PWT Carpet Addition";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final String VERSION = FabricLoader.getInstance()
		.getModContainer(MOD_ID)
		.map(container -> container.getMetadata().getVersion().getFriendlyString())
		.orElse("unknown");

	@Override
	public void onInitialize() {
		CarpetServer.manageExtension(this);
	}

	@Override
	public void onGameStarted() {
		CarpetServer.settingsManager.parseSettingsClass(PwtCarpetSettings.class);
		LOGGER.info("{} v{} initialized.", MOD_NAME, VERSION);
	}

	@Override
	public String version() {
		return VERSION;
	}

	@Override
	public Map<String, String> canHasTranslations(String lang) {
		return Translations.getTranslationFromResourcePath("assets/%s/lang/%s.json".formatted(MOD_ID, lang));
	}
}
