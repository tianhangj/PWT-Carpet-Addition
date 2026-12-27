package pwt.carpet.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.FakePlayerTrackingChunkMap;
import pwt.carpet.util.FakePlayerTrackingHelper;

@Mixin(ChunkMap.class)
public abstract class ChunkMapFakePlayerTrackingMixin implements FakePlayerTrackingChunkMap {
	@Shadow
	@Final
	private Int2ObjectMap<ChunkMap.TrackedEntity> entityMap;

	@WrapOperation(
		method = "move(Lnet/minecraft/server/level/ServerPlayer;)V",
		at = @At(
			value = "INVOKE",
			target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"
		)
	)
	private ObjectCollection<ChunkMap.TrackedEntity> pwt$skipFakePlayerEntityScan(
		Int2ObjectMap<ChunkMap.TrackedEntity> map,
		Operation<ObjectCollection<ChunkMap.TrackedEntity>> original,
		ServerPlayer player
	) {
		if (PwtCarpetSettings.skipFakePlayerEntityTracking && FakePlayerTrackingHelper.isSkippableFakePlayer(player)) {
			return FakePlayerTrackingHelper.selectSelfOnly(map, player.getId());
		}
		return original.call(map);
	}

	@Override
	public void pwt$syncFakePlayerTracking(ServerPlayer player, boolean skip) {
		for (ChunkMap.TrackedEntity trackedEntity : this.entityMap.values()) {
			if (skip) {
				trackedEntity.removePlayer(player);
			} else {
				trackedEntity.updatePlayer(player);
			}
		}
	}
}
