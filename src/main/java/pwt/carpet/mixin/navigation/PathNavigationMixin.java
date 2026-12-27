package pwt.carpet.mixin.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

@Mixin(PathNavigation.class)
public abstract class PathNavigationMixin implements SpatialNavigationEntry {
	@Shadow
	@Final
	protected Mob mob;

	@Shadow
	@Final
	protected Level level;

	@Shadow
	@Nullable
	protected Path path;

	@Shadow
	protected boolean hasDelayedRecomputation;

	@Shadow
	public abstract boolean shouldRecomputePath(BlockPos pos);

	@Shadow
	public abstract boolean isDone();

	@Unique
	private boolean pwt$indexed;

	@Unique
	private boolean pwt$globalOverflow;

	@Unique
	private boolean pwt$registeredInWorld;

	@Unique
	private int pwt$minRx;

	@Unique
	private int pwt$maxRx;

	@Unique
	private int pwt$minRz;

	@Unique
	private int pwt$maxRz;

	@Unique
	private int pwt$driftMinX;

	@Unique
	private int pwt$driftMaxX;

	@Unique
	private int pwt$driftMinZ;

	@Unique
	private int pwt$driftMaxZ;

	@Override
	public Object pwt$getOwnerMob() {
		return this.mob;
	}

	@Override
	public boolean pwt$isIndexed() {
		return this.pwt$indexed;
	}

	@Override
	public void pwt$setIndexed(boolean indexed) {
		this.pwt$indexed = indexed;
	}

	@Override
	public boolean pwt$isGlobalOverflow() {
		return this.pwt$globalOverflow;
	}

	@Override
	public void pwt$setGlobalOverflow(boolean global) {
		this.pwt$globalOverflow = global;
	}

	@Override
	public int pwt$getMinRx() {
		return this.pwt$minRx;
	}

	@Override
	public int pwt$getMaxRx() {
		return this.pwt$maxRx;
	}

	@Override
	public int pwt$getMinRz() {
		return this.pwt$minRz;
	}

	@Override
	public int pwt$getMaxRz() {
		return this.pwt$maxRz;
	}

	@Override
	public void pwt$setRegionBounds(int minRx, int maxRx, int minRz, int maxRz) {
		this.pwt$minRx = minRx;
		this.pwt$maxRx = maxRx;
		this.pwt$minRz = minRz;
		this.pwt$maxRz = maxRz;
	}

	@Override
	public int pwt$getDriftMinX() {
		return this.pwt$driftMinX;
	}

	@Override
	public int pwt$getDriftMaxX() {
		return this.pwt$driftMaxX;
	}

	@Override
	public int pwt$getDriftMinZ() {
		return this.pwt$driftMinZ;
	}

	@Override
	public int pwt$getDriftMaxZ() {
		return this.pwt$driftMaxZ;
	}

	@Override
	public void pwt$setDriftBounds(int minX, int maxX, int minZ, int maxZ) {
		this.pwt$driftMinX = minX;
		this.pwt$driftMaxX = maxX;
		this.pwt$driftMinZ = minZ;
		this.pwt$driftMaxZ = maxZ;
	}

	@Override
	public boolean pwt$isRegisteredInWorld() {
		return this.pwt$registeredInWorld;
	}

	@Override
	public void pwt$setRegisteredInWorld(boolean registered) {
		this.pwt$registeredInWorld = registered;
	}

	@Override
	public boolean pwt$isRidingMob() {
		return this.mob.getVehicle() instanceof Mob;
	}

	@Override
	public boolean pwt$hasActivePath() {
		return !this.hasDelayedRecomputation
			&& this.path != null
			&& !this.path.isDone()
			&& this.path.getNodeCount() > 0
			&& this.path.getEndNode() != null;
	}

	@Override
	public double pwt$getMobX() {
		return this.mob.getX();
	}

	@Override
	public double pwt$getMobZ() {
		return this.mob.getZ();
	}

	@Override
	public int pwt$getPathEndX() {
		Node end = this.path != null ? this.path.getEndNode() : null;
		return end != null ? end.x : Mth.floor(this.mob.getX());
	}

	@Override
	public int pwt$getPathEndZ() {
		Node end = this.path != null ? this.path.getEndNode() : null;
		return end != null ? end.z : Mth.floor(this.mob.getZ());
	}

	@Override
	public int pwt$getPathMaxRadius() {
		return this.path != null ? this.path.getNodeCount() : 0;
	}

	@Override
	public boolean pwt$shouldRecomputePath(BlockPos pos) {
		return this.shouldRecomputePath(pos);
	}

	@Unique
	private void pwt$syncSpatialIndex() {
		if (this.level instanceof SpatialNavigationServerLevel spatialLevel) {
			SpatialNavigationIndex<SpatialNavigationEntry> index = spatialLevel.pwt$getSpatialNavigationIndex();
			if (PwtCarpetSettings.optimizeNavigationBlockUpdates && index.isSynced()) {
				index.update(this);
			} else if (this.pwt$indexed) {
				index.remove(this);
			}
		}
	}

	@Unique
	private void pwt$removeFromSpatialIndex() {
		if (this.pwt$indexed && this.level instanceof SpatialNavigationServerLevel spatialLevel) {
			spatialLevel.pwt$getSpatialNavigationIndex().remove(this);
		}
	}

	@Inject(
		method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z",
		at = @At("RETURN")
	)
	private void pwt$onMoveTo(Path path, double speedModifier, CallbackInfoReturnable<Boolean> cir) {
		pwt$syncSpatialIndex();
	}

	@Inject(
		method = "recomputePath()V",
		at = @At("RETURN")
	)
	private void pwt$onRecomputePath(CallbackInfo ci) {
		if (this.hasDelayedRecomputation) {
			pwt$removeFromSpatialIndex();
		} else {
			pwt$syncSpatialIndex();
		}
	}

	@Inject(
		method = "stop()V",
		at = @At("RETURN")
	)
	private void pwt$onStop(CallbackInfo ci) {
		pwt$removeFromSpatialIndex();
	}

	@Override
	public void pwt$onNavigationTicked() {
		if (!this.pwt$indexed) {
			return;
		}
		if (!PwtCarpetSettings.optimizeNavigationBlockUpdates || this.isDone() || !pwt$hasActivePath()) {
			pwt$removeFromSpatialIndex();
			return;
		}
		if (this.level instanceof SpatialNavigationServerLevel spatialLevel) {
			spatialLevel.pwt$getSpatialNavigationIndex().checkDriftAndReinsert(this);
		}
	}
}
