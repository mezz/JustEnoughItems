package mezz.jei.common.util;

import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import org.jetbrains.annotations.TestOnly;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * Registry lookup for evaluating cooking fuel on the client.
 * <p>
 * Minecraft does not sync fuel's context number providers or predicates to clients.
 * When JEI is installed on the server, this lookup uses the cooking fuel providers and
 * referenced predicates synced from the server. Otherwise it falls back to vanilla
 * definitions added on top of the connection's registries.
 */
public final class ClientCookingFuelRegistryProvider {
	private static HolderLookup.@Nullable Provider cachedProvider;
	private static @Nullable SyncedCookingFuelData syncedData;

	private ClientCookingFuelRegistryProvider() {
	}

	/**
	 * Returns the cooking fuel lookup for the current client connection.
	 */
	public static HolderLookup.Provider get() {
		if (cachedProvider == null) {
			CookingFuelRegistryData activeSyncedData = getActiveSyncedData();
			cachedProvider = create(RegistryUtil.getRegistryAccess(), activeSyncedData);
		}
		return cachedProvider;
	}

	public static void setSyncedData(Connection connection, CookingFuelRegistryData registryData) {
		syncedData = new SyncedCookingFuelData(new WeakReference<>(connection), registryData);
		cachedProvider = null;
	}

	public static void onRuntimeStopped() {
		if (syncedData != null && getActiveSyncedData() == null) {
			cachedProvider = null;
		}
	}

	static HolderLookup.Provider create(HolderLookup.Provider connectionRegistries) {
		return create(connectionRegistries, null);
	}

	static HolderLookup.Provider create(
		HolderLookup.Provider connectionRegistries,
		@Nullable CookingFuelRegistryData syncedRegistryData
	) {
		if (syncedRegistryData != null) {
			return syncedRegistryData.applyTo(connectionRegistries);
		}
		return createVanillaFallback(connectionRegistries);
	}

	private static HolderLookup.Provider createVanillaFallback(HolderLookup.Provider connectionRegistries) {
		return new RegistrySetBuilder()
			.add(
				Registries.PREDICATE,
				context -> {
					// Register the cooking predicate directly because lobby servers may omit the
					// enchantments that tool predicates require.
					var blocks = context.lookup(Registries.BLOCK);
					var fastFurnace = BlockPredicate.Builder.block().of(blocks, Blocks.SMOKER, Blocks.BLAST_FURNACE);
					context.register(LootPredicates.FAST_FURNACE, MatchBlock.blockMatches(fastFurnace).build());
				}
			)
			.add(Registries.CONTEXT_INT_PROVIDER, ContextIntProviders::bootstrap)
			.add(Registries.CONTEXT_FLOAT_PROVIDER, ContextFloatProviders::bootstrap)
			.build(connectionRegistries);
	}

	private static @Nullable CookingFuelRegistryData getActiveSyncedData() {
		SyncedCookingFuelData current = syncedData;
		if (current == null) {
			return null;
		}
		Connection expectedConnection = current.connection().get();
		Connection activeConnection = getCurrentConnection();
		if (expectedConnection != null && expectedConnection == activeConnection) {
			return current.registryData();
		}
		syncedData = null;
		return null;
	}

	private static @Nullable Connection getCurrentConnection() {
		ClientPacketListener packetListener = Minecraft.getInstance().getConnection();
		if (packetListener != null) {
			Connection connection = packetListener.getConnection();
			if (connection.isConnected()) {
				return connection;
			}
		}
		return null;
	}

	static void clearCache() {
		cachedProvider = null;
	}

	/**
	 * Overrides the cooking fuel lookup for tests.
	 *
	 * @param registryProvider replacement lookup, or {@code null} to restore the default lookup
	 */
	@TestOnly
	public static void setProviderForTests(HolderLookup.@Nullable Provider registryProvider) {
		cachedProvider = registryProvider;
	}

	private record SyncedCookingFuelData(
		WeakReference<Connection> connection,
		CookingFuelRegistryData registryData
	) {
	}
}
