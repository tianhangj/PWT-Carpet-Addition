package pwt.carpet.util;

import carpet.patches.EntityPlayerMPFake;
import carpet.patches.FakeClientConnection;
import carpet.patches.NetHandlerPlayServerFake;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import pwt.carpet.mixin.ServerCommonPacketListenerImplAccessor;

public final class FakePlayerTrackingHelper {
	private FakePlayerTrackingHelper() {
	}

	/**
	 * Checks whether the player is a Carpet fake player backed by a no-op FakeClientConnection.
	 * Real players possessing a fake player (e.g., via Carpet TIS Addition /possession) have their
	 * connection replaced with a real ServerGamePacketListenerImpl and return false here.
	 */
	public static boolean isSkippableFakePlayer(ServerPlayer player) {
		if (!(player instanceof EntityPlayerMPFake)) {
			return false;
		}
		if (!(player.connection instanceof NetHandlerPlayServerFake)) {
			return false;
		}
		Connection connection = ((ServerCommonPacketListenerImplAccessor) player.connection).pwt$getConnection();
		return connection instanceof FakeClientConnection;
	}

	/**
	 * Returns a singleton collection containing only the fake player's own tracker (or an empty
	 * collection if absent) so ChunkMap.move() skips scanning every other TrackedEntity in the level
	 * while still updating players tracking the fake player itself.
	 */
	public static <T> ObjectCollection<T> selectSelfOnly(Int2ObjectMap<T> entityMap, int playerId) {
		T self = entityMap.get(playerId);
		if (self == null) {
			return ObjectLists.emptyList();
		}
		return ObjectLists.singleton(self);
	}
}
