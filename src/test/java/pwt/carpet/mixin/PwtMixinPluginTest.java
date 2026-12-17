package pwt.carpet.mixin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PwtMixinPluginTest {

	@Test
	void detectsDisabledLithiumInactiveNavigationsFromConfig(@TempDir Path tempDir) throws Exception {
		Path missing = tempDir.resolve("lithium.properties");
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(missing, new Properties()));

		Files.writeString(missing, "mixin.entity.inactive_navigations=false\n", StandardCharsets.UTF_8);
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(missing, new Properties()));

		Files.writeString(missing, "mixin.entity.inactive_navigations=true\n", StandardCharsets.UTF_8);
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(missing, new Properties()));

		Files.writeString(missing, "mixin.entity=false\n", StandardCharsets.UTF_8);
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(missing, new Properties()));
	}

	@Test
	void detectsDisabledLithiumInactiveNavigationsFromSystemProperties() {
		Properties sysProps = new Properties();
		sysProps.setProperty("lithium.mixin.entity.inactive_navigations", "false");
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(null, sysProps));

		Properties parentDisabled = new Properties();
		parentDisabled.setProperty("lithium.mixin.entity", "FALSE");
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(null, parentDisabled));
	}
}
