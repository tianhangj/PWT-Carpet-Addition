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
import pwt.carpet.navigation.SpatialNavigationMob;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
public abstract class ServerLevelEntityCallbacksMixin {
	@Shadow
	@Final
	ServerLevel this$0;

	@Inject(
		method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z", shift = At.Shift.AFTER)
	)
	private void pwt$onTrackingStart(Entity entity, CallbackInfo ci) {
		if (entity instanceof SpatialNavigationMob navMob) {
			PathNavigation nav = navMob.pwt$getOwnNavigation();
			if (PwtCarpetSettings.optimizeNavigationBlockUpdates) {
				((SpatialNavigationServerLevel) this.this$0).pwt$onMobTrackingStart((Mob) entity, nav);
			} else if (nav != null) {
				((SpatialNavigationEntry) nav).pwt$setRegisteredInWorld(true);
			}
		}
	}

	@Inject(
		method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V",
		at = @At(value = "INVOKE", target = "Ljava/util/Set;remove(Ljava/lang/Object;)Z", shift = At.Shift.AFTER)
	)
	private void pwt$onTrackingEnd(Entity entity, CallbackInfo ci) {
		if (entity instanceof SpatialNavigationMob navMob) {
			PathNavigation nav = navMob.pwt$getOwnNavigation();
			((SpatialNavigationServerLevel) this.this$0).pwt$onMobTrackingEnd((Mob) entity, nav);
		}
	}
}
