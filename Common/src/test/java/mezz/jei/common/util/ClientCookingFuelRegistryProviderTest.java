package mezz.jei.common.util;

import com.mojang.serialization.Lifecycle;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import mezz.jei.common.network.packets.PacketSyncCookingFuelRegistries;
import net.minecraft.DetectedVersion;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.predicates.BlockPredicate;
import net.minecraft.advancements.predicates.LocationPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.AllOfCondition;
import net.minecraft.world.level.storage.loot.predicates.InvertedLootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LocationCheck;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.Sum;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientCookingFuelRegistryProviderTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.setVersion(DetectedVersion.BUILT_IN);
		Bootstrap.bootStrap();
	}

	@Test
	void retainsModdedConnectionBiomes() {
		HolderLookup.Provider vanillaConnection = createConnectionRegistries();
		var biome = vanillaConnection.get(Biomes.NETHER_WASTES).orElseThrow().value();
		var biomeKey = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("test", "nether_biome"));
		var moddedBiomes = new RegistrySetBuilder()
			.add(Registries.BIOME, context -> context.register(biomeKey, biome))
			.build(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY))
			.lookupOrThrow(Registries.BIOME);
		HolderLookup.Provider connectionRegistries = HolderLookup.Provider.create(Stream.concat(
			vanillaConnection.listRegistries().filter(lookup -> !lookup.key().equals(Registries.BIOME)),
			Stream.of(moddedBiomes)
		));

		HolderLookup.Provider registryProvider = ClientCookingFuelRegistryProvider.create(connectionRegistries);

		assertSame(biome, registryProvider.get(biomeKey).orElseThrow().value());
	}

	@Test
	void suppliesFuelProvidersWithoutGeneratingWorldOrReloadableData() {
		HolderLookup.Provider connectionRegistries = createConnectionRegistries();

		HolderLookup.Provider registryProvider = ClientCookingFuelRegistryProvider.create(connectionRegistries);

		assertTrue(registryProvider.get(ContextIntProviders.COOKING_TIME_COAL).isPresent());
		assertTrue(registryProvider.get(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER).isPresent());
		assertTrue(registryProvider.get(LootPredicates.FAST_FURNACE).isPresent());
		assertFalse(registryProvider.lookup(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).isPresent());
		assertFalse(registryProvider.lookup(Registries.NOISE_SETTINGS).isPresent());
		assertFalse(registryProvider.lookup(Registries.LOOT_TABLE).isPresent());
		assertFalse(registryProvider.lookup(Registries.ADVANCEMENT).isPresent());
		assertFalse(registryProvider.lookup(Registries.RECIPE).isPresent());
	}

	@Test
	void resolvesCookingSpeedWhenLobbyOmitsSilkTouch() {
		var connection = new RegistrySetBuilder()
			.add(Registries.ENCHANTMENT, context -> {})
			.build(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));

		var fuel = ClientCookingFuelRegistryProvider.create(connection);
		var cookingSpeed = fuel.getOrThrow(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER).value();
		for (var furnace : Map.of(Blocks.FURNACE, 1f, Blocks.SMOKER, 2f).entrySet()) {
			var context = createFuelContext(furnace.getKey(), fuel);
			assertEquals(furnace.getValue().floatValue(), cookingSpeed.getFloat(context));
		}
	}

	@Test
	void retainsConnectionRegistriesOutsideFuelFallback() {
		var lootTableKey = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath("test", "connection_loot"));
		HolderLookup.Provider connectionRegistries = new RegistrySetBuilder()
			.add(Registries.LOOT_TABLE, context -> context.register(lootTableKey, LootTable.EMPTY))
			.build(createConnectionRegistries());

		HolderLookup.Provider registryProvider = ClientCookingFuelRegistryProvider.create(connectionRegistries);

		assertSame(LootTable.EMPTY, registryProvider.get(lootTableKey).orElseThrow().value());
	}

	@Test
	void resolvesSyncedCustomIntAndFloatProvidersAndPredicates() {
		var customBurnTimeKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "cooking/time/ten_items"));
		var customSpeedKey = ResourceKey.create(Registries.CONTEXT_FLOAT_PROVIDER, Identifier.fromNamespaceAndPath("test", "cooking/speed/triple"));
		var innerPredicateKey = ResourceKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "is_furnace"));
		var outerPredicateKey = ResourceKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "is_not_normal_furnace"));
		var unreferencedPredicateKey = ResourceKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "unreferenced_loot_predicate"));

		HolderLookup.Provider worldRegistries = VanillaRegistries.createWorldLookup();
		HolderLookup.Provider serverRegistries = new RegistrySetBuilder()
			.add(
				Registries.PREDICATE,
				context -> {
					LootPredicates.bootstrap(context);
					var blocks = context.lookup(Registries.BLOCK);
					var innerPredicate = context.register(
						innerPredicateKey,
						MatchBlock.blockMatches(BlockPredicate.Builder.block().of(blocks, Blocks.FURNACE)).build()
					);
					context.register(outerPredicateKey, new InvertedLootItemCondition(innerPredicate));
					var structure = context.lookup(Registries.STRUCTURE).getOrThrow(BuiltinStructures.STRONGHOLD);
					context.register(unreferencedPredicateKey, LocationCheck.checkLocation(LocationPredicate.Builder.inStructure(structure)).build());
				}
			)
			.add(
				Registries.CONTEXT_INT_PROVIDER,
				context -> {
					ContextIntProviders.bootstrap(context);
					var fastFurnace = context.lookup(Registries.PREDICATE).getOrThrow(LootPredicates.FAST_FURNACE);
					context.register(
						customBurnTimeKey,
						new net.minecraft.world.level.storage.loot.providers.number.ints.ConditionalValue(
							fastFurnace,
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(1000)),
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(2000))
						)
					);
				}
			)
			.add(
				Registries.CONTEXT_FLOAT_PROVIDER,
				context -> {
					ContextFloatProviders.bootstrap(context);
					var notNormalFurnace = context.lookup(Registries.PREDICATE).getOrThrow(outerPredicateKey);
					context.register(
						customSpeedKey,
						new net.minecraft.world.level.storage.loot.providers.number.floats.ConditionalValue(
							notNormalFurnace,
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(6.0f)),
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(3.0f))
						)
					);
				}
			)
			.build(worldRegistries);

		HolderLookup.Provider connectionRegistries = createConnectionRegistries();

		ResolvableInt customBurnTime = ResolvableInt.fromKey(customBurnTimeKey);
		ResolvableFloat customSpeed = ResolvableFloat.fromKey(customSpeedKey);

		// Vanilla fallback cannot resolve custom providers.
		HolderLookup.Provider fallbackProvider = ClientCookingFuelRegistryProvider.create(connectionRegistries);
		assertEquals(0, customBurnTime.get(createFuelContext(Blocks.FURNACE, fallbackProvider), 0));
		assertEquals(1.0f, customSpeed.get(createFuelContext(Blocks.FURNACE, fallbackProvider), 1.0f));

		// Syncing server registries via the packet codec resolves custom int, float, and transitive predicates,
		// while omitting unreferenced loot predicates.
		CookingFuelRegistryData packed = CookingFuelRegistryData.fromServer(serverRegistries);
		assertFalse(packed.predicates().entries().containsKey(unreferencedPredicateKey.identifier()));
		assertFalse(packed.predicates().entries().containsKey(LootPredicates.TOOL_CAN_SILK_TOUCH.identifier()));
		assertTrue(packed.predicates().entries().containsKey(innerPredicateKey.identifier()));
		assertTrue(packed.predicates().entries().containsKey(outerPredicateKey.identifier()));

		CookingFuelRegistryData roundTripped = roundTripPacket(packed);
		HolderLookup.Provider syncedProvider = ClientCookingFuelRegistryProvider.create(connectionRegistries, roundTripped);

		assertEquals(2000, customBurnTime.get(createFuelContext(Blocks.FURNACE, syncedProvider), 0));
		assertEquals(1000, customBurnTime.get(createFuelContext(Blocks.BLAST_FURNACE, syncedProvider), 0));
		assertEquals(1000, customBurnTime.get(createFuelContext(Blocks.SMOKER, syncedProvider), 0));
		assertEquals(3.0f, customSpeed.get(createFuelContext(Blocks.FURNACE, syncedProvider), 1.0f));
		assertEquals(6.0f, customSpeed.get(createFuelContext(Blocks.BLAST_FURNACE, syncedProvider), 1.0f));
		assertEquals(1600, ResolvableInt.fromKey(ContextIntProviders.COOKING_TIME_COAL).get(createFuelContext(Blocks.FURNACE, syncedProvider), 0));
	}

	@Test
	void skipsSyncedProvidersReferencingServerOnlyRegistriesWithoutBreakingValidFuels() {
		var structurePredicateKey = ResourceKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "in_stronghold"));
		var serverOnlyIntKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "stronghold_only"));
		var dependentIntKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "depends_on_stronghold"));
		var validFuelKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "valid_fuel"));

		HolderLookup.Provider worldRegistries = VanillaRegistries.createWorldLookup();
		HolderLookup.Provider serverRegistries = new RegistrySetBuilder()
			.add(
				Registries.PREDICATE,
				context -> {
					LootPredicates.bootstrap(context);
					var structure = context.lookup(Registries.STRUCTURE).getOrThrow(BuiltinStructures.STRONGHOLD);
					context.register(structurePredicateKey, LocationCheck.checkLocation(LocationPredicate.Builder.inStructure(structure)).build());
				}
			)
			.add(
				Registries.CONTEXT_INT_PROVIDER,
				context -> {
					ContextIntProviders.bootstrap(context);
					var structurePredicate = context.lookup(Registries.PREDICATE).getOrThrow(structurePredicateKey);
					var serverOnly = context.register(
						serverOnlyIntKey,
						new net.minecraft.world.level.storage.loot.providers.number.ints.ConditionalValue(
							structurePredicate,
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(400)),
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(200))
						)
					);
					context.register(dependentIntKey, new Sum(net.minecraft.core.HolderSet.direct(serverOnly)));
					context.register(validFuelKey, new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(2400));
				}
			)
			.add(Registries.CONTEXT_FLOAT_PROVIDER, ContextFloatProviders::bootstrap)
			.build(worldRegistries);

		CookingFuelRegistryData syncedData = roundTripPacket(CookingFuelRegistryData.fromServer(serverRegistries));
		HolderLookup.Provider clientRegistries = ClientCookingFuelRegistryProvider.create(createConnectionRegistries(), syncedData);

		assertFalse(clientRegistries.get(structurePredicateKey).isPresent());
		assertFalse(clientRegistries.get(serverOnlyIntKey).isPresent());
		assertFalse(clientRegistries.get(dependentIntKey).isPresent());
		assertEquals(
			2400,
			clientRegistries.getOrThrow(validFuelKey).value().getInt(createFuelContext(Blocks.FURNACE, clientRegistries))
		);
		assertEquals(
			1600,
			clientRegistries.getOrThrow(ContextIntProviders.COOKING_TIME_COAL).value().getInt(createFuelContext(Blocks.FURNACE, clientRegistries))
		);
	}

	@Test
	void preservesProviderTagsAndOverridesInSyncedRegistries() {
		var partAKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "part_a"));
		var partBKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "part_b"));
		var sumKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "tagged_sum"));
		var conditionalKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "tagged_predicate_fuel"));
		var intTagKey = TagKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("test", "sum_parts"));
		var predicateKey = ResourceKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "is_smoker"));
		var predicateTagKey = TagKey.create(Registries.PREDICATE, Identifier.fromNamespaceAndPath("test", "smoker_checks"));

		HolderLookup.Provider connectionRegistries = createConnectionRegistries();
		var blocks = connectionRegistries.lookupOrThrow(Registries.BLOCK);

		MappedRegistry<LootItemCondition> predicateRegistry = new MappedRegistry<>(Registries.PREDICATE, Lifecycle.stable());
		var predicateLookup = predicateRegistry.createRegistrationLookup();
		var isSmoker = predicateRegistry.register(
			predicateKey,
			MatchBlock.blockMatches(BlockPredicate.Builder.block().of(blocks, Blocks.SMOKER)).build(),
			RegistrationInfo.BUILT_IN
		);
		predicateRegistry.bindTags(Map.of(predicateTagKey, List.of(isSmoker)));
		predicateRegistry.freeze();

		MappedRegistry<ContextIntProvider> intRegistry = new MappedRegistry<>(Registries.CONTEXT_INT_PROVIDER, Lifecycle.stable());
		var intLookup = intRegistry.createRegistrationLookup();
		var partA = intRegistry.register(partAKey, new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(1200), RegistrationInfo.BUILT_IN);
		var partB = intRegistry.register(partBKey, new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(800), RegistrationInfo.BUILT_IN);
		intRegistry.register(sumKey, new Sum(intLookup.getOrThrow(intTagKey)), RegistrationInfo.BUILT_IN);
		intRegistry.register(
			conditionalKey,
			new net.minecraft.world.level.storage.loot.providers.number.ints.ConditionalValue(
				Holder.direct(AllOfCondition.allOf(predicateLookup.getOrThrow(predicateTagKey))),
				Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(500)),
				Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(1500))
			),
			RegistrationInfo.BUILT_IN
		);
		intRegistry.register(ContextIntProviders.COOKING_TIME_COAL, new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(3200), RegistrationInfo.BUILT_IN);
		intRegistry.bindTags(Map.of(intTagKey, List.of(partA, partB)));
		intRegistry.freeze();

		HolderLookup.Provider serverRegistries = HolderLookup.Provider.create(Stream.concat(
			connectionRegistries.listRegistries(),
			Stream.of(predicateRegistry, intRegistry)
		));

		CookingFuelRegistryData syncedData = roundTripPacket(CookingFuelRegistryData.fromServer(serverRegistries));
		HolderLookup.Provider clientRegistries = ClientCookingFuelRegistryProvider.create(connectionRegistries, syncedData);
		LootContext furnaceContext = createFuelContext(Blocks.FURNACE, clientRegistries);
		LootContext smokerContext = createFuelContext(Blocks.SMOKER, clientRegistries);

		assertEquals(2000, clientRegistries.getOrThrow(sumKey).value().getInt(furnaceContext));
		assertEquals(3200, clientRegistries.getOrThrow(ContextIntProviders.COOKING_TIME_COAL).value().getInt(furnaceContext));
		assertEquals(1500, clientRegistries.getOrThrow(conditionalKey).value().getInt(furnaceContext));
		assertEquals(500, clientRegistries.getOrThrow(conditionalKey).value().getInt(smokerContext));
	}

	private static CookingFuelRegistryData roundTripPacket(CookingFuelRegistryData data) {
		PacketSyncCookingFuelRegistries packet = new PacketSyncCookingFuelRegistries(data);
		ByteBuf byteBuf = Unpooled.buffer();
		try {
			RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(byteBuf, RegistryAccess.EMPTY);
			PacketSyncCookingFuelRegistries.STREAM_CODEC.encode(buffer, packet);
			PacketSyncCookingFuelRegistries decoded = PacketSyncCookingFuelRegistries.STREAM_CODEC.decode(buffer);
			assertFalse(buffer.isReadable());
			return decoded.getRegistryData();
		} finally {
			byteBuf.release();
		}
	}

	private static LootContext createFuelContext(Block furnaceBlock, HolderLookup.Provider registries) {
		var params = ContextMap.builder()
			.set(LootContextParams.BLOCK_STATE, furnaceBlock.defaultBlockState())
			.build();
		return new LootContext(new LootParams(null, params, Map.of(), 0), RandomSource.create(0), registries);
	}

	private static HolderLookup.Provider createConnectionRegistries() {
		HolderLookup.Provider staticRegistries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		HolderLookup.Provider worldRegistries = VanillaRegistries.createWorldLookup();
		var syncedRegistryKeys = RegistryDataLoader.SYNCHRONIZED_REGISTRIES.stream()
			.map(RegistryDataLoader.RegistryData::key)
			.collect(Collectors.toSet());
		return HolderLookup.Provider.create(Stream.concat(
			staticRegistries.listRegistries(),
			worldRegistries.listRegistries().filter(lookup -> syncedRegistryKeys.contains(lookup.key()))
		));
	}
}
