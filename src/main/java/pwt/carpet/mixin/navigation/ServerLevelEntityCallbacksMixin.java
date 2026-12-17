package pwt.carpet.mixin.navigation;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
public abstract class ServerLevelEntityCallbacksMixin {
	@Shadow
	@Final
	ServerLevel this$0;

	@Inject(
		method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V",
		at = @At("TAIL")
	)
	private void pwt$onTrackingStart(Entity entity, CallbackInfo ci) {
		if (entity instanceof Mob mob) {
			PathNavigation nav = mob.getNavigation();
			if (nav != null) {
				((SpatialNavigationEntry) nav).pwt$setRegisteredInWorld(true);
				if (PwtCarpetSettings.optimizeNavigationBlockUpdates) {
					SpatialNavigationIndex<PathNavigation> index =
						((SpatialNavigationServerLevel) this.this$0).pwt$getSpatialNavigationIndex();
					if (index.isSynced()) {
						index.update(nav);
					}
				}
			}
		}
	}

	@Inject(
		method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V",
		at = @At("TAIL")
	)
	private void pwt$onTrackingEnd(Entity entity, CallbackInfo ci) {
		if (entity instanceof Mob mob) {
			PathNavigation nav = mob.getNavigation();
			if (nav != null) {
				((SpatialNavigationEntry) nav).pwt$setRegisteredInWorld(false);
				((SpatialNavigationServerLevel) this.this$0).pwt$getSpatialNavigationIndex().remove(nav);
			}
		}
	}
}
