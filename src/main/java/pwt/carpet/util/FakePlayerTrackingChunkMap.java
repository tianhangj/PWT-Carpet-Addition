package pwt.carpet.util;

import net.minecraft.server.level.ServerPlayer;

public interface FakePlayerTrackingChunkMap {
	void pwt$syncFakePlayerTracking(ServerPlayer player, boolean skip);

	interface TrackedEntityOps {
		void pwt$removePlayer(ServerPlayer player);

		void pwt$updatePlayer(ServerPlayer player);
	}
}
