package pwt.carpet.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.FakePlayerTrackingChunkMap;
import pwt.carpet.util.FakePlayerTrackingHelper;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class ChunkMapTrackedEntityMixin implements FakePlayerTrackingChunkMap.TrackedEntityOps {
	@Shadow
	public abstract void removePlayer(ServerPlayer player);

	@Shadow
	public abstract void updatePlayer(ServerPlayer player);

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

	@Override
	public void pwt$removePlayer(ServerPlayer player) {
		this.removePlayer(player);
	}

	@Override
	public void pwt$updatePlayer(ServerPlayer player) {
		this.updatePlayer(player);
	}
}
