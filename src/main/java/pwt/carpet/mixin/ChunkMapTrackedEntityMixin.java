package pwt.carpet.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.FakePlayerTrackingHelper;

@Mixin(ChunkMap.TrackedEntity.class)
public abstract class ChunkMapTrackedEntityMixin {
	@Inject(
		method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void pwt$skipFakePlayerObserver(ServerPlayer player, CallbackInfo ci) {
		if (PwtCarpetSettings.skipFakePlayerEntityTracking && FakePlayerTrackingHelper.isSkippableFakePlayer(player)) {
			ci.cancel();
		}
	}
}
