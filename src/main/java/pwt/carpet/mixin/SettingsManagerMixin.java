package pwt.carpet.mixin;

import carpet.CarpetSettings;
import carpet.api.settings.SettingsManager;
import carpet.utils.CommandHelper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.CarpetCommandPermissions;

import java.util.function.Predicate;

/**
 * Allows non-op players to inspect Carpet rules ({@code /carpet}, {@code /carpet list ...},
 * {@code /carpet <rule>}) when {@link PwtCarpetSettings#allowCheckCarpetRules} is enabled,
 * while keeping all rule-modifying and default-modifying subcommands restricted to Carpet's
 * configured {@link CarpetSettings#carpetCommandPermissionLevel}.
 */
@Mixin(SettingsManager.class)
public abstract class SettingsManagerMixin {
	@Shadow
	@Final
	private String identifier;

	@Shadow
	public abstract boolean locked();

	@WrapOperation(
		method = "registerCommand(Lcom/mojang/brigadier/CommandDispatcher;Lnet/minecraft/commands/CommandBuildContext;)V",
		at = @At(
			value = "INVOKE",
			target = "Lcom/mojang/brigadier/builder/LiteralArgumentBuilder;requires(Ljava/util/function/Predicate;)Lcom/mojang/brigadier/builder/ArgumentBuilder;"
		)
	)
	private ArgumentBuilder<CommandSourceStack, LiteralArgumentBuilder<CommandSourceStack>> pwt$wrapLiteralRequires(
		LiteralArgumentBuilder<CommandSourceStack> instance,
		Predicate<CommandSourceStack> requirement,
		Operation<ArgumentBuilder<CommandSourceStack, LiteralArgumentBuilder<CommandSourceStack>>> original
	) {
		String literal = instance.getLiteral();
		if (this.identifier.equals(literal)) {
			Predicate<CommandSourceStack> allowView = CarpetCommandPermissions.wrapRootRequirement(
				requirement,
				this::locked,
				() -> PwtCarpetSettings.allowCheckCarpetRules
			);
			return original.call(instance, allowView);
		}
		if ("removeDefault".equals(literal) || "setDefault".equals(literal)) {
			Predicate<CommandSourceStack> requireModify = CarpetCommandPermissions.wrapModifyRequirement(
				requirement,
				this::pwt$canModifyCarpetRules
			);
			return original.call(instance, requireModify);
		}
		return original.call(instance, requirement);
	}

	@WrapOperation(
		method = "registerCommand(Lcom/mojang/brigadier/CommandDispatcher;Lnet/minecraft/commands/CommandBuildContext;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/commands/Commands;argument(Ljava/lang/String;Lcom/mojang/brigadier/arguments/ArgumentType;)Lcom/mojang/brigadier/builder/RequiredArgumentBuilder;"
		)
	)
	private <T> RequiredArgumentBuilder<CommandSourceStack, T> pwt$wrapValueArgument(
		String name,
		ArgumentType<T> type,
		Operation<RequiredArgumentBuilder<CommandSourceStack, T>> original
	) {
		RequiredArgumentBuilder<CommandSourceStack, T> builder = original.call(name, type);
		if ("value".equals(name)) {
			Predicate<CommandSourceStack> existing = builder.getRequirement();
			builder.requires(CarpetCommandPermissions.wrapModifyRequirement(
				existing,
				this::pwt$canModifyCarpetRules
			));
		}
		return builder;
	}

	@Unique
	private boolean pwt$canModifyCarpetRules(CommandSourceStack source) {
		return CommandHelper.canUseCommand(source, CarpetSettings.carpetCommandPermissionLevel);
	}
}
