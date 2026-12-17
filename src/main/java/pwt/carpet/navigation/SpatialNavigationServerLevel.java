package pwt.carpet.navigation;

import net.minecraft.world.entity.ai.navigation.PathNavigation;

/**
 * Duck interface implemented by {@link net.minecraft.server.level.ServerLevel}
 * to expose its per-dimension {@link SpatialNavigationIndex}.
 */
public interface SpatialNavigationServerLevel {
	SpatialNavigationIndex<PathNavigation> pwt$getSpatialNavigationIndex();

	void pwt$rebuildSpatialNavigationIndex();

	void pwt$clearSpatialNavigationIndex();
}
