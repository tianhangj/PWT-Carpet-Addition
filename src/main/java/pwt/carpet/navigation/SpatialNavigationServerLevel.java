package pwt.carpet.navigation;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface implemented by {@link net.minecraft.server.level.ServerLevel}
 * to expose its per-dimension {@link SpatialNavigationIndex} and rider lifecycle hooks.
 */
public interface SpatialNavigationServerLevel {
	SpatialNavigationIndex<SpatialNavigationEntry> pwt$getSpatialNavigationIndex();

	void pwt$rebuildSpatialNavigationIndex();

	void pwt$onMobTrackingStart(Mob mob, @Nullable PathNavigation ownNav);

	void pwt$onMobTrackingEnd(Mob mob, @Nullable PathNavigation ownNav);

	void pwt$refreshRider(Mob mob);

	void pwt$clearSpatialNavigationIndex();
}
