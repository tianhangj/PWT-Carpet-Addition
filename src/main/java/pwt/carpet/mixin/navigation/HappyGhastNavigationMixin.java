package pwt.carpet.mixin.navigation;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationMob;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

/**
 * {@link HappyGhast} is the only mob in Minecraft 26.1.2 that reassigns {@link Mob#navigation}
 * after construction (in {@code adultGhastSetup} and {@code babyGhastSetup}).
 * Unregisters the old navigation instance and transfers world-registration state to the new one.
 */
@Mixin(HappyGhast.class)
public abstract class HappyGhastNavigationMixin {
	@Unique
	private boolean pwt$wasNavigationRegistered;

	@Inject(method = {"adultGhastSetup", "babyGhastSetup"}, at = @At("HEAD"))
	private void pwt$beforeNavigationSwap(CallbackInfo ci) {
		Mob self = (Mob) (Object) this;
		PathNavigation oldNav = ((SpatialNavigationMob) self).pwt$getOwnNavigation();
		if (oldNav != null) {
			SpatialNavigationEntry entry = (SpatialNavigationEntry) oldNav;
			this.pwt$wasNavigationRegistered = entry.pwt$isRegisteredInWorld();
			entry.pwt$setRegisteredInWorld(false);
			if (self.level() instanceof SpatialNavigationServerLevel spatialLevel) {
				spatialLevel.pwt$getSpatialNavigationIndex().remove(entry);
			}
		} else {
			this.pwt$wasNavigationRegistered = false;
		}
	}

	@Inject(method = {"adultGhastSetup", "babyGhastSetup"}, at = @At("RETURN"))
	private void pwt$afterNavigationSwap(CallbackInfo ci) {
		if (!this.pwt$wasNavigationRegistered) {
			return;
		}
		this.pwt$wasNavigationRegistered = false;
		Mob self = (Mob) (Object) this;
		PathNavigation newNav = ((SpatialNavigationMob) self).pwt$getOwnNavigation();
		if (newNav != null && !self.isRemoved()) {
			SpatialNavigationEntry entry = (SpatialNavigationEntry) newNav;
			entry.pwt$setRegisteredInWorld(true);
			if (PwtCarpetSettings.optimizeNavigationBlockUpdates
				&& self.level() instanceof SpatialNavigationServerLevel spatialLevel) {
				SpatialNavigationIndex<SpatialNavigationEntry> index = spatialLevel.pwt$getSpatialNavigationIndex();
				if (index.isSynced()) {
					index.update(entry);
				}
			}
		}
	}
}
