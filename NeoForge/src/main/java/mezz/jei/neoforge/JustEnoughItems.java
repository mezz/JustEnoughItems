package mezz.jei.neoforge;

import mezz.jei.api.constants.ModIds;
import mezz.jei.common.config.IServerConfig;
import mezz.jei.common.network.IConnectionToClient;
import mezz.jei.common.network.packets.PacketSyncCookingFuelRegistries;
import mezz.jei.common.util.CookingFuelRegistryData;
import mezz.jei.common.util.MinecraftLocaleSupplier;
import mezz.jei.common.util.Translator;
import mezz.jei.neoforge.config.ServerConfig;
import mezz.jei.neoforge.events.PermanentEventSubscriptions;
import mezz.jei.neoforge.network.NetworkHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.List;

@Mod(ModIds.JEI_ID)
public class JustEnoughItems {

	public JustEnoughItems(IEventBus modEventBus, Dist dist) {
		Translator.setLocaleSupplier(new MinecraftLocaleSupplier());
		IEventBus eventBus = NeoForge.EVENT_BUS;
		PermanentEventSubscriptions subscriptions = new PermanentEventSubscriptions(eventBus, modEventBus);

		IServerConfig serverConfig = ServerConfig.register(subscriptions);

		NetworkHandler networkHandler = new NetworkHandler("3", serverConfig);
		networkHandler.registerPacketHandlers(subscriptions);

		eventBus.addListener(false, OnDatapackSyncEvent.class, e -> {
			e.sendRecipes(
				RecipeType.CRAFTING,
				RecipeType.STONECUTTING,
				RecipeType.SMELTING,
				RecipeType.SMOKING,
				RecipeType.BLASTING,
				RecipeType.CAMPFIRE_COOKING,
				RecipeType.SMITHING,
				RecipeType.BREWING
			);
			IConnectionToClient connectionToClient = networkHandler.getConnectionToClient();
			List<ServerPlayer> players = e.getRelevantPlayers()
				.filter(player -> connectionToClient.canSendPacket(PacketSyncCookingFuelRegistries.TYPE, player))
				.toList();
			if (!players.isEmpty()) {
				HolderLookup.Provider reloadableRegistries = e.getPlayerList().getServer().reloadableRegistries().lookup();
				PacketSyncCookingFuelRegistries packet = new PacketSyncCookingFuelRegistries(
					CookingFuelRegistryData.fromServer(reloadableRegistries)
				);
				for (ServerPlayer player : players) {
					connectionToClient.sendPacketToClient(packet, player);
				}
			}
		});

		JustEnoughItemsClientSafeRunner clientSafeRunner = new JustEnoughItemsClientSafeRunner(networkHandler, subscriptions);
		if (dist.isClient()) {
			clientSafeRunner.registerClient();
		}
	}
}
