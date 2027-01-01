package mezz.jei.common.network.packets;

import mezz.jei.api.constants.ModIds;
import mezz.jei.common.network.ClientPacketContext;
import mezz.jei.common.util.ClientCookingFuelRegistryProvider;
import mezz.jei.common.util.CookingFuelRegistryData;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public class PacketSyncCookingFuelRegistries extends PlayToClientPacket<PacketSyncCookingFuelRegistries> {
	public static final Type<PacketSyncCookingFuelRegistries> TYPE = new Type<>(
		Identifier.fromNamespaceAndPath(ModIds.JEI_ID, "sync_cooking_fuel_registries")
	);
	public static final StreamCodec<RegistryFriendlyByteBuf, PacketSyncCookingFuelRegistries> STREAM_CODEC = StreamCodec.composite(
		CookingFuelRegistryData.STREAM_CODEC,
		PacketSyncCookingFuelRegistries::getRegistryData,
		PacketSyncCookingFuelRegistries::new
	);

	private final CookingFuelRegistryData registryData;

	public PacketSyncCookingFuelRegistries(CookingFuelRegistryData registryData) {
		this.registryData = registryData;
	}

	public CookingFuelRegistryData getRegistryData() {
		return registryData;
	}

	@Override
	public Type<PacketSyncCookingFuelRegistries> type() {
		return TYPE;
	}

	@Override
	public StreamCodec<RegistryFriendlyByteBuf, PacketSyncCookingFuelRegistries> streamCodec() {
		return STREAM_CODEC;
	}

	@Override
	public void process(ClientPacketContext context) {
		Connection connection = context.player().connection.getConnection();
		ClientCookingFuelRegistryProvider.setSyncedData(connection, registryData);
	}
}
