package pwt.carpet.util;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarpetCommandPermissionsTest {
	private record TestSource(boolean canModify) {
	}

	private static CommandDispatcher<TestSource> buildCarpetTree(
		AtomicBoolean locked,
		AtomicBoolean allowCheckCarpetRules,
		AtomicReference<String> lastAction
	) {
		CommandDispatcher<TestSource> dispatcher = new CommandDispatcher<>();

		LiteralArgumentBuilder<TestSource> root = LiteralArgumentBuilder.<TestSource>literal("carpet")
			.requires(CarpetCommandPermissions.wrapRootRequirement(
				s -> s.canModify() && !locked.get(),
				locked::get,
				allowCheckCarpetRules::get
			))
			.executes(c -> {
				lastAction.set("listAllSettings");
				return 1;
			})
			.then(LiteralArgumentBuilder.<TestSource>literal("list")
				.executes(c -> {
					lastAction.set("listAll");
					return 1;
				})
				.then(LiteralArgumentBuilder.<TestSource>literal("defaults")
					.executes(c -> {
						lastAction.set("listDefaults");
						return 1;
					}))
				.then(RequiredArgumentBuilder.<TestSource, String>argument("tag", StringArgumentType.word())
					.executes(c -> {
						lastAction.set("listTag:" + StringArgumentType.getString(c, "tag"));
						return 1;
					})))
			.then(LiteralArgumentBuilder.<TestSource>literal("removeDefault")
				.requires(CarpetCommandPermissions.wrapModifyRequirement(
					s -> !locked.get(),
					TestSource::canModify
				))
				.then(RequiredArgumentBuilder.<TestSource, String>argument("rule", StringArgumentType.word())
					.executes(c -> {
						lastAction.set("removeDefault:" + StringArgumentType.getString(c, "rule"));
						return 1;
					})))
			.then(LiteralArgumentBuilder.<TestSource>literal("setDefault")
				.requires(CarpetCommandPermissions.wrapModifyRequirement(
					s -> !locked.get(),
					TestSource::canModify
				))
				.then(RequiredArgumentBuilder.<TestSource, String>argument("rule", StringArgumentType.word())
					.then(RequiredArgumentBuilder.<TestSource, String>argument("value", StringArgumentType.greedyString())
						.requires(CarpetCommandPermissions.wrapModifyRequirement(
							s -> true,
							TestSource::canModify
						))
						.executes(c -> {
							lastAction.set("setDefault:" + StringArgumentType.getString(c, "rule")
								+ "=" + StringArgumentType.getString(c, "value"));
							return 1;
						}))))
			.then(RequiredArgumentBuilder.<TestSource, String>argument("rule", StringArgumentType.word())
				.requires(s -> !locked.get())
				.executes(c -> {
					lastAction.set("displayRuleMenu:" + StringArgumentType.getString(c, "rule"));
					return 1;
				})
				.then(RequiredArgumentBuilder.<TestSource, String>argument("value", StringArgumentType.greedyString())
					.requires(CarpetCommandPermissions.wrapModifyRequirement(
						s -> true,
						TestSource::canModify
					))
					.executes(c -> {
						lastAction.set("setRule:" + StringArgumentType.getString(c, "rule")
							+ "=" + StringArgumentType.getString(c, "value"));
						return 1;
					})));

		dispatcher.register(root);
		return dispatcher;
	}

	@Test
	void ruleDisabledMatchesVanillaPermissions() throws Exception {
		AtomicBoolean locked = new AtomicBoolean(false);
		AtomicBoolean allowCheck = new AtomicBoolean(false);
		AtomicReference<String> lastAction = new AtomicReference<>();
		CommandDispatcher<TestSource> dispatcher = buildCarpetTree(locked, allowCheck, lastAction);

		TestSource nonOp = new TestSource(false);
		TestSource op = new TestSource(true);

		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet list", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule true", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet setDefault myRule true", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet removeDefault myRule", nonOp));
		assertNull(lastAction.get());

		assertEquals(1, dispatcher.execute("carpet", op));
		assertEquals("listAllSettings", lastAction.get());

		assertEquals(1, dispatcher.execute("carpet myRule true", op));
		assertEquals("setRule:myRule=true", lastAction.get());
	}

	@Test
	void ruleEnabledAllowsReadOnlyForNonOpAndBlocksAllMutations() throws Exception {
		AtomicBoolean locked = new AtomicBoolean(false);
		AtomicBoolean allowCheck = new AtomicBoolean(true);
		AtomicReference<String> lastAction = new AtomicReference<>();
		CommandDispatcher<TestSource> dispatcher = buildCarpetTree(locked, allowCheck, lastAction);

		TestSource nonOp = new TestSource(false);
		TestSource op = new TestSource(true);

		// Non-op can inspect settings and rules
		assertEquals(1, dispatcher.execute("carpet", nonOp));
		assertEquals("listAllSettings", lastAction.get());

		assertEquals(1, dispatcher.execute("carpet list", nonOp));
		assertEquals("listAll", lastAction.get());

		assertEquals(1, dispatcher.execute("carpet list defaults", nonOp));
		assertEquals("listDefaults", lastAction.get());

		assertEquals(1, dispatcher.execute("carpet list pwt", nonOp));
		assertEquals("listTag:pwt", lastAction.get());

		assertEquals(1, dispatcher.execute("carpet myRule", nonOp));
		assertEquals("displayRuleMenu:myRule", lastAction.get());

		// Non-op cannot modify rules or defaults
		lastAction.set(null);
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule true", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet setDefault myRule true", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet removeDefault myRule", nonOp));
		assertNull(lastAction.get());

		// Command tree visibility (used by Minecraft's Commands.sendCommands / fillUsableCommands)
		CommandNode<TestSource> carpetNode = dispatcher.getRoot().getChild("carpet");
		assertTrue(carpetNode.canUse(nonOp));
		assertTrue(carpetNode.getChild("list").canUse(nonOp));
		assertTrue(carpetNode.getChild("rule").canUse(nonOp));
		assertFalse(carpetNode.getChild("setDefault").canUse(nonOp));
		assertFalse(carpetNode.getChild("removeDefault").canUse(nonOp));
		assertFalse(carpetNode.getChild("rule").getChild("value").canUse(nonOp));

		Map<CommandNode<TestSource>, String> nonOpUsage = dispatcher.getSmartUsage(carpetNode, nonOp);
		assertTrue(nonOpUsage.containsKey(carpetNode.getChild("list")));
		assertTrue(nonOpUsage.containsKey(carpetNode.getChild("rule")));
		assertFalse(nonOpUsage.containsKey(carpetNode.getChild("setDefault")));
		assertFalse(nonOpUsage.containsKey(carpetNode.getChild("removeDefault")));

		// Op retains full read and write access and visibility
		assertTrue(carpetNode.getChild("setDefault").canUse(op));
		assertTrue(carpetNode.getChild("removeDefault").canUse(op));
		assertTrue(carpetNode.getChild("rule").getChild("value").canUse(op));
		assertEquals(1, dispatcher.execute("carpet myRule true", op));
		assertEquals("setRule:myRule=true", lastAction.get());
		assertEquals(1, dispatcher.execute("carpet setDefault myRule true", op));
		assertEquals("setDefault:myRule=true", lastAction.get());
		assertEquals(1, dispatcher.execute("carpet removeDefault myRule", op));
		assertEquals("removeDefault:myRule", lastAction.get());
	}

	@Test
	void lockedManagerBlocksEveryoneEvenWhenRuleEnabled() {
		AtomicBoolean locked = new AtomicBoolean(true);
		AtomicBoolean allowCheck = new AtomicBoolean(true);
		AtomicReference<String> lastAction = new AtomicReference<>();
		CommandDispatcher<TestSource> dispatcher = buildCarpetTree(locked, allowCheck, lastAction);

		TestSource nonOp = new TestSource(false);
		TestSource op = new TestSource(true);

		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet", op));
		assertNull(lastAction.get());
	}

	@Test
	void runtimeToggleImmediatelyUpdatesPermissions() throws Exception {
		AtomicBoolean locked = new AtomicBoolean(false);
		AtomicBoolean allowCheck = new AtomicBoolean(false);
		AtomicReference<String> lastAction = new AtomicReference<>();
		CommandDispatcher<TestSource> dispatcher = buildCarpetTree(locked, allowCheck, lastAction);

		TestSource nonOp = new TestSource(false);

		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet", nonOp));

		allowCheck.set(true);
		assertEquals(1, dispatcher.execute("carpet", nonOp));
		assertEquals("listAllSettings", lastAction.get());
		assertEquals(1, dispatcher.execute("carpet myRule", nonOp));
		assertEquals("displayRuleMenu:myRule", lastAction.get());
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule false", nonOp));

		allowCheck.set(false);
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet", nonOp));
		assertThrows(CommandSyntaxException.class, () -> dispatcher.execute("carpet myRule", nonOp));
	}
}
