package mezz.jei.common.network;

import mezz.jei.common.network.packets.PlayToClientPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public interface IConnectionToClient {
	default boolean canSendPacket(CustomPacketPayload.Type<?> packetType, ServerPlayer player) {
		return true;
	}

	<T extends PlayToClientPacket<T>> void sendPacketToClient(T packet, ServerPlayer player);
}
