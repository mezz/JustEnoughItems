package mezz.jei.common.util;

import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.minecraft.world.level.storage.loot.predicates.MatchTool;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import org.jetbrains.annotations.TestOnly;
import org.jspecify.annotations.Nullable;

/**
 * Registry lookup for evaluating cooking fuel on the client.
 * <p>
 * Minecraft does not sync fuel's context number providers or predicates to clients.
 * This lookup adds vanilla definitions to the connection's registries, so fuel values may
 * differ from server datapacks.
 */
public final class ClientCookingFuelRegistryProvider {
	private static HolderLookup.@Nullable Provider cachedProvider;

	private ClientCookingFuelRegistryProvider() {
	}

	/**
	 * Returns the cooking fuel lookup for the current client connection.
	 */
	public static HolderLookup.Provider get() {
		if (cachedProvider == null) {
			cachedProvider = create(RegistryUtil.getRegistryAccess());
		}
		return cachedProvider;
	}

	static HolderLookup.Provider create(HolderLookup.Provider connectionRegistries) {
		return new RegistrySetBuilder()
			.add(Registries.PREDICATE, context -> bootstrapPredicates(context, connectionRegistries))
			.add(Registries.CONTEXT_INT_PROVIDER, ContextIntProviders::bootstrap)
			.add(Registries.CONTEXT_FLOAT_PROVIDER, ContextFloatProviders::bootstrap)
			.build(connectionRegistries);
	}

	private static void bootstrapPredicates(BootstrapContext<LootItemCondition> context, HolderLookup.Provider connectionRegistries) {
		if (hasSilkTouch(connectionRegistries)) {
			LootPredicates.bootstrap(context);
			return;
		}
		// Some servers (such as limbo servers) omit or empty the enchantment registry,
		// so skip TOOL_CAN_SILK_TOUCH and still register the remaining predicates needed for cooking fuel.
		HolderGetter<Item> items = context.lookup(Registries.ITEM);
		context.register(
			LootPredicates.TOOL_CAN_SHEAR,
			MatchTool.toolMatches(ItemPredicate.Builder.item().of(items, Items.SHEARS)).build()
		);
		HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);
		context.register(
			LootPredicates.FAST_FURNACE,
			MatchBlock.blockMatches(BlockPredicate.Builder.block().of(blocks, Blocks.SMOKER, Blocks.BLAST_FURNACE)).build()
		);
	}

	private static boolean hasSilkTouch(HolderLookup.Provider connectionRegistries) {
		return connectionRegistries.lookup(Registries.ENCHANTMENT)
			.flatMap(enchantments -> enchantments.get(Enchantments.SILK_TOUCH))
			.isPresent();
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
}
