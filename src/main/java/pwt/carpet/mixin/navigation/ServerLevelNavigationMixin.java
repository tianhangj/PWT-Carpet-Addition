package pwt.carpet.mixin.navigation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetAddition;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.NavigationQuery;
import pwt.carpet.navigation.NavigationTracker;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationServerLevel;
import pwt.carpet.navigation.VerificationLogLimiter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

@Mixin(ServerLevel.class)
public abstract class ServerLevelNavigationMixin implements SpatialNavigationServerLevel {
	@Shadow
	@Final
	private Set<Mob> navigatingMobs;

	@Shadow
	private boolean isUpdatingNavigations;

	@Unique
	private final NavigationTracker<Mob, SpatialNavigationEntry> pwt$navigationTracker =
		NavigationTracker.forServerLevel();

	@Unique
	private final VerificationLogLimiter pwt$verifyLogs = new VerificationLogLimiter();

	@Override
	public SpatialNavigationIndex<SpatialNavigationEntry> pwt$getSpatialNavigationIndex() {
		return this.pwt$navigationTracker.getIndex();
	}

	@Override
	public void pwt$onMobTrackingStart(Mob mob, @Nullable PathNavigation ownNav) {
		this.pwt$navigationTracker.onMobTrackingStart(mob, (SpatialNavigationEntry) ownNav);
	}

	@Override
	public void pwt$onMobTrackingEnd(Mob mob, @Nullable PathNavigation ownNav) {
		this.pwt$navigationTracker.onMobTrackingEnd(mob, (SpatialNavigationEntry) ownNav);
	}

	@Override
	public void pwt$refreshRider(Mob mob) {
		if (!this.pwt$navigationTracker.isSynced()) {
			return;
		}
		boolean tracked = mob.getVehicle() instanceof Mob && this.navigatingMobs.contains(mob);
		this.pwt$navigationTracker.refreshRider(mob, tracked);
	}

	@Override
	public void pwt$rebuildSpatialNavigationIndex() {
		this.pwt$navigationTracker.rebuild(this.navigatingMobs);
	}

	@Override
	public void pwt$clearSpatialNavigationIndex() {
		this.pwt$navigationTracker.clear();
	}

	@Inject(
		method = "sendBlockUpdated(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;I)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/pathfinder/PathTypeCache;invalidate(Lnet/minecraft/core/BlockPos;)V",
			shift = At.Shift.AFTER
		),
		cancellable = true
	)
	private void pwt$shortCircuitEmptyNavigations(
		BlockPos pos,
		BlockState oldState,
		BlockState newState,
		int flags,
		CallbackInfo ci
	) {
		if (!PwtCarpetSettings.optimizeNavigationBlockUpdates || PwtCarpetSettings.verifySpatialNavigationIndex) {
			return;
		}
		if (!this.pwt$navigationTracker.isSynced()) {
			this.pwt$rebuildSpatialNavigationIndex();
		}
		if (this.pwt$navigationTracker.isEmpty() && !this.isUpdatingNavigations) {
			ci.cancel();
		}
	}

	@WrapOperation(
		method = "sendBlockUpdated(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;I)V",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"
		)
	)
	private Iterator<Mob> pwt$wrapNavigatingMobsIterator(Set<Mob> set, Operation<Iterator<Mob>> original) {
		if (set != this.navigatingMobs) {
			return original.call(set);
		}
		if (PwtCarpetSettings.optimizeNavigationBlockUpdates) {
			return Collections.emptyIterator();
		}
		if (this.pwt$navigationTracker.isSynced()) {
			this.pwt$clearSpatialNavigationIndex();
		}
		return original.call(set);
	}

	@Inject(
		method = "sendBlockUpdated(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;I)V",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/server/level/ServerLevel;isUpdatingNavigations:Z",
			opcode = Opcodes.PUTFIELD,
			ordinal = 0
		),
		cancellable = true
	)
	private void pwt$collectAffectedNavigations(
		BlockPos pos,
		BlockState oldState,
		BlockState newState,
		int flags,
		CallbackInfo ci,
		@Local List<PathNavigation> list
	) {
		if (!PwtCarpetSettings.optimizeNavigationBlockUpdates) {
			return;
		}
		if (!this.pwt$navigationTracker.isSynced()) {
			this.pwt$rebuildSpatialNavigationIndex();
		}
		@SuppressWarnings("unchecked")
		List<SpatialNavigationEntry> entryList = (List<SpatialNavigationEntry>) (List<?>) list;
		this.pwt$navigationTracker.collectAffected(pos, this.navigatingMobs, entryList);

		if (PwtCarpetSettings.verifySpatialNavigationIndex) {
			pwt$verifyAgainstVanilla(pos, list);
		}

		if (list.isEmpty() && !this.isUpdatingNavigations) {
			ci.cancel();
		}
	}

	@Unique
	private void pwt$verifyAgainstVanilla(BlockPos pos, List<PathNavigation> indexedList) {
		List<PathNavigation> expected = new ArrayList<>();
		List<Mob> owners = new ArrayList<>();
		for (Mob mob : this.navigatingMobs) {
			PathNavigation nav = mob.getNavigation();
			if (nav.shouldRecomputePath(pos)) {
				expected.add(nav);
				owners.add(mob);
			}
		}
		int mismatch = NavigationQuery.firstDifference(indexedList, expected);
		if (mismatch < 0) {
			return;
		}
		if (this.pwt$verifyLogs.allow(((ServerLevel) (Object) this).getGameTime())) {
			Mob mob = mismatch < owners.size() ? owners.get(mismatch) : null;
			PathNavigation expectedNav = mismatch < expected.size() ? expected.get(mismatch) : null;
			PathNavigation indexedNav = mismatch < indexedList.size() ? indexedList.get(mismatch) : null;
			Path path = expectedNav != null ? expectedNav.getPath() : (indexedNav != null ? indexedNav.getPath() : null);
			Node end = path != null ? path.getEndNode() : null;
			PwtCarpetAddition.LOGGER.error(
				"[PWT-Carpet-Addition] Navigation mismatch at blockPos={}, index={}, indexedCount={}, "
					+ "vanillaCount={}, mob={}, mobPos={}, endNode={}, remainingNodes={}",
				pos, mismatch, indexedList.size(), expected.size(), mob, mob != null ? mob.position() : null,
				end, path != null ? path.getNodeCount() - path.getNextNodeIndex() : -1
			);
		}
		indexedList.clear();
		indexedList.addAll(expected);
	}
}
