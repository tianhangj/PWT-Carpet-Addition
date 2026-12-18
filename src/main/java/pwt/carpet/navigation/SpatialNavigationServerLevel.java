package pwt.carpet.navigation;

import net.minecraft.world.entity.Mob;

/**
 * Duck interface implemented by {@link net.minecraft.server.level.ServerLevel}
 * to expose its per-dimension {@link SpatialNavigationIndex}.
 */
public interface SpatialNavigationServerLevel {
	SpatialNavigationIndex<SpatialNavigationEntry> pwt$getSpatialNavigationIndex();

	void pwt$rebuildSpatialNavigationIndex();

	void pwt$refreshRider(Mob mob);

	void pwt$clearSpatialNavigationIndex();
}
