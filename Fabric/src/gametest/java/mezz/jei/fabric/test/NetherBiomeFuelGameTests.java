package mezz.jei.fabric.test;

import mezz.jei.common.platform.Services;
import mezz.jei.common.util.ClientCookingFuelRegistryProvider;
import mezz.jei.common.util.CookingFuelRegistryData;
import mezz.jei.common.util.RegistryUtil;
import net.fabricmc.fabric.api.biome.v1.NetherBiomes;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;

import java.util.stream.Collectors;
import java.util.stream.Stream;

public class NetherBiomeFuelGameTests {
	@GameTest
	public void fuelLookupRetainsDatapackNetherBiomes(GameTestHelper helper) {
		helper.assertTrue(NetherBiomes.canGenerateInNether(NetherBiomeTestMod.TEST_NETHER), "Expected the test biome in Fabric's Nether preset");
		RegistryAccess connectionRegistries = createClientRegistries(helper.getLevel().registryAccess());
		var biome = connectionRegistries.lookupOrThrow(Registries.BIOME).getOrThrow(NetherBiomeTestMod.TEST_NETHER);
		RegistryUtil.setRegistryAccess(connectionRegistries);
		try {
			var fuelRegistries = ClientCookingFuelRegistryProvider.get();
			helper.assertTrue(
				fuelRegistries.get(NetherBiomeTestMod.TEST_NETHER).orElseThrow().value() == biome.value(),
				"Expected the fuel lookup to retain the connection's Nether biome"
			);
			helper.assertFalse(
				fuelRegistries.lookup(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).isPresent(),
				"Expected fuel lookup to omit world generation registries"
			);
			ItemStack coal = new ItemStack(Items.COAL);
			assertFuel(helper, coal, RecipeType.SMELTING, 1600, 1);
			assertFuel(helper, coal, RecipeType.BLASTING, 800, 2);
			assertFuel(helper, coal, RecipeType.SMOKING, 800, 2);
		} finally {
			RegistryUtil.setRegistryAccess(null);
		}
		helper.succeed();
	}

	@GameTest
	public void fuelLookupResolvesSyncedCustomProviders(GameTestHelper helper) {
		var customBurnTimeKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("jei-test", "cooking/time/ten_items"));
		var customSpeedKey = ResourceKey.create(Registries.CONTEXT_FLOAT_PROVIDER, Identifier.fromNamespaceAndPath("jei-test", "cooking/speed/triple"));
		HolderLookup.Provider serverRegistries = new RegistrySetBuilder()
			.add(Registries.PREDICATE, LootPredicates::bootstrap)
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
					var fastFurnace = context.lookup(Registries.PREDICATE).getOrThrow(LootPredicates.FAST_FURNACE);
					context.register(
						customSpeedKey,
						new net.minecraft.world.level.storage.loot.providers.number.floats.ConditionalValue(
							fastFurnace,
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(6.0f)),
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(3.0f))
						)
					);
				}
			)
			.build(helper.getLevel().registryAccess());

		RegistryAccess connectionRegistries = createClientRegistries(helper.getLevel().registryAccess());
		ItemStack customFuel = new ItemStack(Items.COAL);
		customFuel.set(
			DataComponents.COOKING_FUEL,
			new CookingFuel(ResolvableInt.fromKey(customBurnTimeKey), ResolvableFloat.fromKey(customSpeedKey))
		);

		RegistryUtil.setRegistryAccess(connectionRegistries);
		try {
			assertFuel(helper, customFuel, RecipeType.SMELTING, 0, 1.0f);

			HolderLookup.Provider syncedRegistries = CookingFuelRegistryData.fromServer(serverRegistries)
				.applyTo(connectionRegistries);
			ClientCookingFuelRegistryProvider.setProviderForTests(syncedRegistries);
			assertFuel(helper, customFuel, RecipeType.SMELTING, 2000, 3.0f);
			assertFuel(helper, customFuel, RecipeType.BLASTING, 1000, 6.0f);
			assertFuel(helper, customFuel, RecipeType.SMOKING, 1000, 6.0f);
		} finally {
			ClientCookingFuelRegistryProvider.setProviderForTests(null);
			RegistryUtil.setRegistryAccess(null);
		}
		helper.succeed();
	}

	private static RegistryAccess createClientRegistries(RegistryAccess worldRegistries) {
		var syncedRegistryKeys = RegistryDataLoader.SYNCHRONIZED_REGISTRIES.stream()
			.map(RegistryDataLoader.RegistryData::key)
			.collect(Collectors.toSet());
		return new RegistryAccess.ImmutableRegistryAccess(Stream.concat(
			RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).registries(),
			worldRegistries.registries().filter(entry -> syncedRegistryKeys.contains(entry.key()))
		));
	}

	private static void assertFuel(GameTestHelper helper, ItemStack coal, RecipeType<?> recipeType, int burnTime, float speed) {
		var fuel = Services.PLATFORM.getItemStackHelper().getFuelProperties(coal, recipeType);
		helper.assertTrue(fuel.burnTime() == burnTime, "Expected coal burn time " + burnTime + " for " + recipeType);
		helper.assertTrue(fuel.speedMultiplier() == speed, "Expected coal cooking speed " + speed + " for " + recipeType);
	}
}
