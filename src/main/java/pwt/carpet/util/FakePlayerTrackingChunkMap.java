package pwt.carpet.util;

import net.minecraft.server.level.ServerPlayer;

public interface FakePlayerTrackingChunkMap {
	void pwt$syncFakePlayerTracking(ServerPlayer player, boolean skip);
}
