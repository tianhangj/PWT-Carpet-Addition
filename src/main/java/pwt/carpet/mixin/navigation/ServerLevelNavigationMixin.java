package pwt.carpet.mixin.navigation;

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
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pwt.carpet.PwtCarpetAddition;
import pwt.carpet.PwtCarpetSettings;
import pwt.carpet.navigation.SpatialNavigationEntry;
import pwt.carpet.navigation.SpatialNavigationIndex;
import pwt.carpet.navigation.SpatialNavigationServerLevel;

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
	private final SpatialNavigationIndex<PathNavigation> pwt$spatialNavigationIndex = new SpatialNavigationIndex<>();

	@Override
	public SpatialNavigationIndex<PathNavigation> pwt$getSpatialNavigationIndex() {
		return this.pwt$spatialNavigationIndex;
	}

	@Override
	public void pwt$rebuildSpatialNavigationIndex() {
		this.pwt$spatialNavigationIndex.clear();
		this.pwt$spatialNavigationIndex.setSynced(true);
		for (Mob mob : this.navigatingMobs) {
			PathNavigation nav = mob.getNavigation();
			if (nav != null) {
				((SpatialNavigationEntry) nav).pwt$setRegisteredInWorld(true);
				this.pwt$spatialNavigationIndex.update(nav);
			}
		}
	}

	@Override
	public void pwt$clearSpatialNavigationIndex() {
		this.pwt$spatialNavigationIndex.clear();
	}

	@Redirect(
		method = "sendBlockUpdated(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;I)V",
		at = @At(
			value = "INVOKE",
			target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"
		)
	)
	private Iterator<Mob> pwt$redirectNavigatingMobsIterator(Set<Mob> set) {
		if (PwtCarpetSettings.optimizeNavigationBlockUpdates) {
			return Collections.emptyIterator();
		}
		if (this.pwt$spatialNavigationIndex.isSynced()) {
			this.pwt$clearSpatialNavigationIndex();
		}
		return set.iterator();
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
		this.pwt$spatialNavigationIndex.collectAffected(pos, list);

		if (PwtCarpetSettings.verifySpatialNavigationIndex) {
			pwt$verifyAgainstVanilla(pos, list);
		}
	}

	@Unique
	private void pwt$verifyAgainstVanilla(BlockPos pos, List<PathNavigation> indexedList) {
		ReferenceOpenHashSet<PathNavigation> indexedSet = new ReferenceOpenHashSet<>(indexedList);
		for (Mob mob : this.navigatingMobs) {
			PathNavigation nav = mob.getNavigation();
			if (nav != null && nav.shouldRecomputePath(pos) && !indexedSet.contains(nav)) {
				SpatialNavigationEntry entry = (SpatialNavigationEntry) nav;
				Path path = nav.getPath();
				Node end = path != null ? path.getEndNode() : null;
				int remaining = path != null ? path.getNodeCount() - path.getNextNodeIndex() : -1;
				PwtCarpetAddition.LOGGER.error(
					"[PWT-Carpet-Addition] SpatialNavigationIndex missed navigation! "
						+ "blockPos={}, mobType={}, mobPos=({}, {}, {}), endNode={}, remainingNodes={}, "
						+ "registered={}, indexed={}, global={}, regionBounds=[{}..{}, {}..{}], driftBounds=[{}..{}, {}..{}]",
					pos,
					mob.getType().toShortString(),
					mob.getX(), mob.getY(), mob.getZ(),
					end != null ? "(" + end.x + "," + end.y + "," + end.z + ")" : "null",
					remaining,
					entry.pwt$isRegisteredInWorld(),
					entry.pwt$isIndexed(),
					entry.pwt$isGlobalOverflow(),
					entry.pwt$getMinRx(), entry.pwt$getMaxRx(),
					entry.pwt$getMinRz(), entry.pwt$getMaxRz(),
					entry.pwt$getDriftMinX(), entry.pwt$getDriftMaxX(),
					entry.pwt$getDriftMinZ(), entry.pwt$getDriftMaxZ()
				);
			}
		}
	}
}
