package pwt.carpet.mixin.navigation;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationMob;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

/**
 * Performs an O(1) drift check whenever an indexed {@link net.minecraft.world.entity.Mob}
 * changes position in {@link Entity#setPosRaw(double, double, double)}, eliminating any
 * same-tick teleport, high-speed launch, or non-ticking entity drift window.
 */
@Mixin(Entity.class)
public abstract class EntityNavigationMixin {
	@Inject(
		method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;vehicle:Lnet/minecraft/world/entity/Entity;",
			opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER)
	)
	private void pwt$onMount(CallbackInfoReturnable<Boolean> cir) {
		pwt$onVehicleChanged();
	}

	@Inject(
		method = "removeVehicle()V",
		at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;vehicle:Lnet/minecraft/world/entity/Entity;",
			opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER)
	)
	private void pwt$onDismount(CallbackInfo ci) {
		pwt$onVehicleChanged();
	}

	@Unique
	private void pwt$onVehicleChanged() {
		if (PwtCarpetSettings.optimizeNavigationBlockUpdates
			&& (Object) this instanceof Mob mob
			&& this.level instanceof SpatialNavigationServerLevel spatialLevel) {
			spatialLevel.pwt$refreshRider(mob);
		}
	}

	@Shadow
	private Level level;

	@Inject(
		method = "setPosRaw(DDD)V",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/world/entity/Entity;position:Lnet/minecraft/world/phys/Vec3;",
			opcode = Opcodes.PUTFIELD,
			shift = At.Shift.AFTER
		)
	)
	private void pwt$onPositionChanged(double x, double y, double z, CallbackInfo ci) {
		if (!PwtCarpetSettings.optimizeNavigationBlockUpdates) {
			return;
		}
		if ((Object) this instanceof SpatialNavigationMob navMob
			&& this.level instanceof SpatialNavigationServerLevel spatialLevel) {
			PathNavigation nav = navMob.pwt$getOwnNavigation();
			if (nav != null) {
				SpatialNavigationEntry entry = (SpatialNavigationEntry) nav;
				if (entry.pwt$isIndexed()) {
					spatialLevel.pwt$getSpatialNavigationIndex().checkDriftAndReinsert(entry);
				}
			}
		}
	}
}
