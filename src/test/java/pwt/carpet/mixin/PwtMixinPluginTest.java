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

	@Test
	void respectsLithiumConfigPrecedence(@TempDir Path tempDir) throws Exception {
		Path config = tempDir.resolve("lithium.properties");

		// Specific child=true overrides parent=false in lithium.properties
		Files.writeString(config, "mixin.entity=false\nmixin.entity.inactive_navigations=true\n", StandardCharsets.UTF_8);
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, new Properties()));

		// Specific child=false overrides parent=true in lithium.properties
		Files.writeString(config, "mixin.entity=true\nmixin.entity.inactive_navigations=false\n", StandardCharsets.UTF_8);
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, new Properties()));

		// JVM system property=true overrides lithium.properties=false
		Properties sysOverrideTrue = new Properties();
		sysOverrideTrue.setProperty("lithium.mixin.entity.inactive_navigations", "true");
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, sysOverrideTrue));

		// Specific JVM child=true overrides JVM parent=false
		Properties sysParentFalseChildTrue = new Properties();
		sysParentFalseChildTrue.setProperty("lithium.mixin.entity", "false");
		sysParentFalseChildTrue.setProperty("lithium.mixin.entity.inactive_navigations", "true");
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, sysParentFalseChildTrue));

		// Root mixin=false disables inactive_navigations unless overridden by child/parent
		Files.writeString(config, "mixin=false\n", StandardCharsets.UTF_8);
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, new Properties()));

		Properties sysRootFalse = new Properties();
		sysRootFalse.setProperty("lithium.mixin", "false");
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(null, sysRootFalse));

		// File child=true overrides JVM parent=false (specific option overrides parent in Lithium's option tree)
		Files.writeString(config, "mixin.entity.inactive_navigations=true\n", StandardCharsets.UTF_8);
		Properties sysParentFalse = new Properties();
		sysParentFalse.setProperty("lithium.mixin.entity", "false");
		assertFalse(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, sysParentFalse));

		// JVM child=false overrides file child=true
		Properties sysChildFalse = new Properties();
		sysChildFalse.setProperty("lithium.mixin.entity.inactive_navigations", "false");
		assertTrue(PwtMixinPlugin.isLithiumInactiveNavigationsDisabled(config, sysChildFalse));
	}
}
