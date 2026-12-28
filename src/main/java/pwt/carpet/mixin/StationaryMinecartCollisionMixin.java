package pwt.carpet.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.util.StationaryMinecartCollisionHelper;

@Mixin(Entity.class)
public abstract class StationaryMinecartCollisionMixin {
	@Unique
	private static final ThreadLocal<BlockPos.MutableBlockPos> PWT$SUPPORT_POS =
		ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

	@Inject(
		method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
		at = @At("HEAD"),
		cancellable = true
	)
	private void pwt$shortCircuitStationaryMinecartCollide(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
		if (!PwtCarpetSettings.optimizeStationaryMinecartCollision) {
			return;
		}
		if (!((Object) this instanceof AbstractMinecart minecart)) {
			return;
		}
		Level level = minecart.level();
		if (!(level instanceof ServerLevel serverLevel) || minecart.isPassenger()) {
			return;
		}
		if (!StationaryMinecartCollisionHelper.isCandidateMovement(
			minecart.onGround(),
			movement.x,
			movement.y,
			movement.z
		)) {
			return;
		}

		AABB box = minecart.getBoundingBox();
		int supportY = StationaryMinecartCollisionHelper.supportBlockY(box.minY);
		if (!StationaryMinecartCollisionHelper.isAlignedToFullBlockTop(box.minY, supportY)) {
			return;
		}

		double shrunkMinX = box.minX + StationaryMinecartCollisionHelper.HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMaxX = box.maxX - StationaryMinecartCollisionHelper.HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMinZ = box.minZ + StationaryMinecartCollisionHelper.HORIZONTAL_OVERLAP_EPSILON;
		double shrunkMaxZ = box.maxZ - StationaryMinecartCollisionHelper.HORIZONTAL_OVERLAP_EPSILON;
		if (shrunkMinX >= shrunkMaxX || shrunkMinZ >= shrunkMaxZ) {
			return;
		}

		int minBlockX = Mth.floor(shrunkMinX);
		int maxBlockX = Mth.floor(shrunkMaxX);
		int minBlockZ = Mth.floor(shrunkMinZ);
		int maxBlockZ = Mth.floor(shrunkMaxZ);
		if (minBlockX > maxBlockX || minBlockZ > maxBlockZ) {
			return;
		}

		BlockPos.MutableBlockPos pos = PWT$SUPPORT_POS.get();
		for (int x = minBlockX; x <= maxBlockX; x++) {
			int chunkX = x >> 4;
			for (int z = minBlockZ; z <= maxBlockZ; z++) {
				LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(chunkX, z >> 4);
				if (chunk == null) {
					continue;
				}
				pos.set(x, supportY, z);
				BlockState state = chunk.getBlockState(pos);
				if (state.isCollisionShapeFullBlock(serverLevel, pos)) {
					cir.setReturnValue(Vec3.ZERO);
					return;
				}
			}
		}
	}
}
