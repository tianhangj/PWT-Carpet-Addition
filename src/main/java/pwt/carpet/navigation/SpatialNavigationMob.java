package pwt.carpet.navigation;

import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.jetbrains.annotations.Nullable;

/**
 * Duck interface implemented by {@link net.minecraft.world.entity.Mob} to access its own
 * {@code navigation} field directly, bypassing {@link net.minecraft.world.entity.Mob#getNavigation()}
 * which delegates to a controlled vehicle's navigation while riding.
 */
public interface SpatialNavigationMob {
	@Nullable
	PathNavigation pwt$getOwnNavigation();
}
