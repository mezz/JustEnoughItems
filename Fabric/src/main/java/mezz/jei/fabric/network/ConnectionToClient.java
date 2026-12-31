package mezz.jei.fabric.network;

import mezz.jei.common.network.IConnectionToClient;
import mezz.jei.common.network.packets.PlayToClientPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public class ConnectionToClient implements IConnectionToClient {
	@Override
	public boolean canSendPacket(CustomPacketPayload.Type<?> packetType, ServerPlayer player) {
		return ServerPlayNetworking.canSend(player, packetType);
	}

	@Override
	public <T extends PlayToClientPacket<T>> void sendPacketToClient(T packet, ServerPlayer player) {
		if (canSendPacket(packet.type(), player)) {
			ServerPlayNetworking.send(player, packet);
		}
	}
}
