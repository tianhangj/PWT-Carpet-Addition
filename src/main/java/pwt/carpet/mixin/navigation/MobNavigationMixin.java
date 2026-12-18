package pwt.carpet.mixin.navigation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationMob;

/**
 * Exposes {@link Mob#navigation} directly and hooks {@link Mob#serverAiStep()} around
 * {@link PathNavigation#tick()} so subclasses that override {@code tick()} without calling
 * {@code super.tick()} (such as {@link net.minecraft.world.entity.ai.navigation.FlyingPathNavigation})
 * still perform post-tick completion cleanup and drift checks.
 */
@Mixin(Mob.class)
public abstract class MobNavigationMixin implements SpatialNavigationMob {
	@Shadow
	protected PathNavigation navigation;

	@Override
	@Nullable
	public PathNavigation pwt$getOwnNavigation() {
		return this.navigation;
	}

	@WrapOperation(
		method = "serverAiStep()V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/navigation/PathNavigation;tick()V"
		)
	)
	private void pwt$wrapNavigationTick(PathNavigation nav, Operation<Void> original) {
		original.call(nav);
		if (nav != null) {
			((SpatialNavigationEntry) nav).pwt$onNavigationTicked();
		}
	}
}
