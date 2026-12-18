package pwt.carpet.mixin.navigation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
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
import pwt.carpet.navigation.VerificationLogLimiter;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationMob;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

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

	@Unique
	private final SpatialNavigationIndex<SpatialNavigationEntry> pwt$spatialNavigationIndex = new SpatialNavigationIndex<>();

	@Unique
	private final VerificationLogLimiter pwt$verifyLogs = new VerificationLogLimiter();

	@Unique
	private final Set<Mob> pwt$riders = new ReferenceOpenHashSet<>();

	@Override
	public void pwt$refreshRider(Mob mob) {
		if (!this.pwt$spatialNavigationIndex.isSynced()) {
			return;
		}
		if (mob.isPassenger() && this.navigatingMobs.contains(mob)) {
			this.pwt$riders.add(mob);
		} else {
			this.pwt$riders.remove(mob);
		}
	}

	@Override
	public SpatialNavigationIndex<SpatialNavigationEntry> pwt$getSpatialNavigationIndex() {
		return this.pwt$spatialNavigationIndex;
	}

	@Override
	public void pwt$rebuildSpatialNavigationIndex() {
		this.pwt$spatialNavigationIndex.clear();
		this.pwt$riders.clear();
		this.pwt$spatialNavigationIndex.setSynced(true);
		for (Mob mob : this.navigatingMobs) {
			pwt$refreshRider(mob);
			PathNavigation nav = ((SpatialNavigationMob) mob).pwt$getOwnNavigation();
			if (nav != null) {
				SpatialNavigationEntry entry = (SpatialNavigationEntry) nav;
				entry.pwt$setRegisteredInWorld(true);
				this.pwt$spatialNavigationIndex.update(entry);
			}
		}
	}

	@Override
	public void pwt$clearSpatialNavigationIndex() {
		this.pwt$spatialNavigationIndex.clear();
		this.pwt$riders.clear();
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
		if (this.pwt$spatialNavigationIndex.isSynced()) {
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
		)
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
		if (!this.pwt$spatialNavigationIndex.isSynced()) {
			this.pwt$rebuildSpatialNavigationIndex();
		}
		@SuppressWarnings("unchecked")
		List<SpatialNavigationEntry> entryList = (List<SpatialNavigationEntry>) (List<?>) list;
		this.pwt$spatialNavigationIndex.collectAffected(pos, entryList);
		if (!this.pwt$riders.isEmpty()) {
			NavigationQuery.appendDelegated(list, this.pwt$riders,
				mob -> ((SpatialNavigationMob) mob).pwt$getOwnNavigation(),
				Mob::getNavigation, nav -> nav.shouldRecomputePath(pos));
		}

		if (PwtCarpetSettings.verifySpatialNavigationIndex) {
			pwt$verifyAgainstVanilla(pos, list);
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
			Path path = mob != null ? expected.get(mismatch).getPath() : null;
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
