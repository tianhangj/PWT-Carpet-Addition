package pwt.carpet.util;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Pure Brigadier requirement combinators for {@code allowCheckCarpetRules}.
 *
 * <p>Kept independent of Minecraft runtime internals so command tree permissions can be
 * thoroughly unit-tested with a real Brigadier {@code CommandDispatcher}.
 */
public final class CarpetCommandPermissions {
	private CarpetCommandPermissions() {
	}

	/**
	 * Wraps the root {@code /<identifier>} requirement so non-op players can enter the read-only
	 * branches when {@code allowCheckCarpetRules} is enabled and the manager is not locked.
	 */
	public static <S> Predicate<S> wrapRootRequirement(
		Predicate<S> original,
		BooleanSupplier isLocked,
		BooleanSupplier allowCheckCarpetRules
	) {
		return source -> original.test(source) || (allowCheckCarpetRules.getAsBoolean() && !isLocked.getAsBoolean());
	}

	/**
	 * Wraps a mutation subcommand requirement ({@code setDefault}, {@code removeDefault},
	 * {@code <rule> <value>}) so it always requires full Carpet command permission.
	 */
	public static <S> Predicate<S> wrapModifyRequirement(
		Predicate<S> original,
		Predicate<S> canModify
	) {
		return source -> original.test(source) && canModify.test(source);
	}
}
