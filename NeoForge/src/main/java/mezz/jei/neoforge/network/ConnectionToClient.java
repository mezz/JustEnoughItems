package mezz.jei.neoforge.network;

import mezz.jei.common.network.IConnectionToClient;
import mezz.jei.common.network.packets.PlayToClientPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public class ConnectionToClient implements IConnectionToClient {
	@Override
	public boolean canSendPacket(CustomPacketPayload.Type<?> packetType, ServerPlayer player) {
		return player.connection.hasChannel(packetType);
	}

	@Override
	public <T extends PlayToClientPacket<T>> void sendPacketToClient(T packet, ServerPlayer player) {
		if (canSendPacket(packet.type(), player)) {
			PacketDistributor.sendToPlayer(player, packet);
		}
	}
}
