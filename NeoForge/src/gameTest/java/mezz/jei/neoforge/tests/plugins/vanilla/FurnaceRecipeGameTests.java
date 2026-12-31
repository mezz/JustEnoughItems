package mezz.jei.neoforge.tests.plugins.vanilla;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.ingredients.IIngredientSupplier;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.vanilla.IJeiFuelingRecipe;
import mezz.jei.common.platform.IPlatformItemStackHelper;
import mezz.jei.common.platform.Services;
import mezz.jei.common.util.ClientCookingFuelRegistryProvider;
import mezz.jei.common.util.CookingFuelRegistryData;
import mezz.jei.library.ingredients.IIngredientManagerInternal;
import mezz.jei.library.plugins.vanilla.VanillaRecipeFactory;
import mezz.jei.library.plugins.vanilla.cooking.FurnaceRecipeMaker;
import mezz.jei.library.plugins.vanilla.cooking.CookingRecipeTransferInfo;
import mezz.jei.library.plugins.vanilla.cooking.FurnaceSmeltingCategory;
import mezz.jei.library.plugins.vanilla.cooking.fuel.FuelRecipeMaker;
import mezz.jei.library.util.IngredientSupplierHelper;
import mezz.jei.neoforge.tests.lib.JeiGameTestHelper;
import mezz.jei.neoforge.tests.lib.TestGuiHelper;
import mezz.jei.neoforge.tests.lib.TestIngredientManagers;
import mezz.jei.neoforge.tests.lib.TestRecipeSlotView;
import mezz.jei.neoforge.tests.lib.TransferRecipe;
import mezz.jei.neoforge.tests.recipe.transfer.RecipeTransferTestHelper;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.testframework.annotation.ForEachTest;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;
import net.neoforged.testframework.gametest.GameTest;

import java.util.List;
import java.util.Set;
import java.util.Objects;

@ForEachTest(groups = "furnace_recipes")
public final class FurnaceRecipeGameTests {
	private FurnaceRecipeGameTests() {
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "Fuel burn times are resolved from vanilla's context-provider registry for each furnace type.")
	public static void fuelBurnTimesUseVanillaContextProviders(JeiGameTestHelper helper) {
		IPlatformItemStackHelper itemStackHelper = Services.PLATFORM.getItemStackHelper();
		ItemStack coal = new ItemStack(Items.COAL);

		ClientCookingFuelRegistryProvider.setProviderForTests(null);
		try {
			helper.assertEquals(1600, itemStackHelper.getFuelProperties(coal, RecipeType.SMELTING).burnTime(), "Normal furnace coal burn time");
			helper.assertEquals(800, itemStackHelper.getFuelProperties(coal, RecipeType.BLASTING).burnTime(), "Blast furnace coal burn time");

			CookingFuel coalFuel = Objects.requireNonNull(coal.get(DataComponents.COOKING_FUEL));
			ItemStack registryBackedFuel = coal.copy();
			registryBackedFuel.set(
				DataComponents.COOKING_FUEL,
				new CookingFuel(
					new ResolvableInt.Reference(ContextIntProviders.COOKING_NORMAL_BURN_TIME_REDUCTION_FACTOR),
					coalFuel.speedMultiplier()
				)
			);
			helper.assertEquals(
				1,
				itemStackHelper.getFuelProperties(registryBackedFuel, RecipeType.SMELTING).burnTime(),
				"Registry-backed custom burn time"
			);
		} finally {
			ClientCookingFuelRegistryProvider.setProviderForTests(helper.getRegistries());
		}
		helper.succeed();
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "Fuel recipes show the same smelt count in every vanilla furnace type.")
	public static void fuelRecipesAccountForFurnaceSpeed(JeiGameTestHelper helper) {
		ClientCookingFuelRegistryProvider.setProviderForTests(helper.getRegistries());
		var ingredientManager = TestIngredientManagers.createVanillaItemStackIngredientManager(List.of(new ItemStack(Items.COAL)));
		for (RecipeType<?> recipeType : List.of(RecipeType.SMELTING, RecipeType.BLASTING, RecipeType.SMOKING)) {
			IJeiFuelingRecipe recipe = FuelRecipeMaker.getFuelRecipes(ingredientManager, recipeType).getFirst();
			helper.assertEquals(8f, recipe.getSmeltCount(), "Coal smelt count in " + recipeType);
		}
		helper.succeed();
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "Fuel recipes include items using synced custom context int and float providers.")
	public static void fuelRecipesRecognizeSyncedCustomProviders(JeiGameTestHelper helper) {
		var customBurnTimeKey = ResourceKey.create(Registries.CONTEXT_INT_PROVIDER, Identifier.fromNamespaceAndPath("jeitests", "cooking/time/ten_items"));
		var customSpeedKey = ResourceKey.create(Registries.CONTEXT_FLOAT_PROVIDER, Identifier.fromNamespaceAndPath("jeitests", "cooking/speed/double"));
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
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(4.0f)),
							Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(2.0f))
						)
					);
				}
			)
			.build(helper.getLevel().registryAccess());

		ItemStack customFuel = new ItemStack(Items.COAL);
		customFuel.set(
			DataComponents.COOKING_FUEL,
			new CookingFuel(ResolvableInt.fromKey(customBurnTimeKey), ResolvableFloat.fromKey(customSpeedKey))
		);
		var ingredientManager = TestIngredientManagers.createVanillaItemStackIngredientManager(List.of(customFuel));

		try {
			// Without synced server registries, custom providers are not recognized.
			ClientCookingFuelRegistryProvider.setProviderForTests(null);
			helper.assertTrue(
				FuelRecipeMaker.getFuelRecipes(ingredientManager, RecipeType.SMELTING).isEmpty(),
				"Custom fuel should not be recognized by vanilla fallback"
			);

			CookingFuelRegistryData syncedData = CookingFuelRegistryData.fromServer(serverRegistries);
			HolderLookup.Provider syncedClientRegistries = syncedData.applyTo(helper.getLevel().registryAccess());
			ClientCookingFuelRegistryProvider.setProviderForTests(syncedClientRegistries);

			IJeiFuelingRecipe smelting = FuelRecipeMaker.getFuelRecipes(ingredientManager, RecipeType.SMELTING).getFirst();
			helper.assertEquals(2000, smelting.getBurnTime(), "Custom smelting burn time");
			helper.assertEquals(20f, smelting.getSmeltCount(), "Custom smelting smelt count");

			IJeiFuelingRecipe blasting = FuelRecipeMaker.getFuelRecipes(ingredientManager, RecipeType.BLASTING).getFirst();
			helper.assertEquals(1000, blasting.getBurnTime(), "Custom blasting burn time");
			helper.assertEquals(20f, blasting.getSmeltCount(), "Custom blasting smelt count");

			IJeiFuelingRecipe smoking = FuelRecipeMaker.getFuelRecipes(ingredientManager, RecipeType.SMOKING).getFirst();
			helper.assertEquals(1000, smoking.getBurnTime(), "Custom smoking burn time");
			helper.assertEquals(20f, smoking.getSmeltCount(), "Custom smoking smelt count");
		} finally {
			ClientCookingFuelRegistryProvider.setProviderForTests(helper.getRegistries());
		}
		helper.succeed();
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "The wet-sponge recipe extends smelting with a bucket fuel-slot transformation.")
	public static void wetSpongeRecipeExtendsSmelting(RecipeTransferTestHelper helper) {
		VanillaRecipeFactory recipeFactory = TestIngredientManagers.createVanillaRecipeFactory(ContextMap.EMPTY);
		RecipeMap recipeMap = helper.getLevel().getServer().getRecipeManager().recipeMap();
		Identifier spongeRecipeId = Identifier.withDefaultNamespace("sponge");
		Identifier spongeWithBucketRecipeId = Identifier.withDefaultNamespace("/sponge_with_bucket");
		List<RecipeHolder<SmeltingRecipe>> vanillaRecipes = recipeMap.byType(RecipeType.SMELTING)
			.stream()
			.toList();

		List<RecipeHolder<SmeltingRecipe>> recipes = FurnaceRecipeMaker.getRecipes(recipeFactory, recipeMap);

		helper.assertEquals(
			1,
			vanillaRecipes.stream().filter(recipe -> recipe.id().identifier().equals(spongeRecipeId)).toList().size(),
			"Vanilla sponge recipe count"
		);
		List<RecipeHolder<SmeltingRecipe>> spongeRecipes = recipes.stream()
			.filter(recipe -> recipe.id().identifier().equals(spongeWithBucketRecipeId))
			.toList();
		helper.assertEquals(1, spongeRecipes.size(), "Enhanced sponge recipe count");
		RecipeHolder<SmeltingRecipe> recipeHolder = spongeRecipes.getFirst();
		SmeltingRecipe recipe = recipeHolder.value();
		helper.assertEquals(RecipeType.SMELTING, recipe.getType(), "Recipe type");
		helper.assertTrue(recipe.input().test(new ItemStack(Items.WET_SPONGE)), "Expected a wet-sponge input");
		helper.assertSameStack(new ItemStack(Items.SPONGE), recipe.assemble(new SingleRecipeInput(new ItemStack(Items.WET_SPONGE))), "Smelting output");
		helper.assertEquals(200, recipe.cookingTime(), "Cooking time");
		helper.assertEquals(0.15f, recipe.experience(), "Experience");
		helper.assertEquals(spongeWithBucketRecipeId, recipeHolder.id().identifier(), "Recipe ID");

		FurnaceRecipeDisplay display = getFurnaceDisplay(helper, recipe);
		if (!(display.fuel() instanceof SlotDisplay.WithRemainder fuel)) {
			throw helper.createFailException("Expected a fuel display with a remainder");
		}
		assertStacks(helper, List.of(new ItemStack(Items.BUCKET)), fuel.input().resolveForStacks(ContextMap.EMPTY), "Fuel-slot inputs");
		assertStacks(helper, List.of(new ItemStack(Items.WATER_BUCKET)), fuel.remainder().resolveForStacks(ContextMap.EMPTY), "Fuel-slot outputs");

		IIngredientManagerInternal ingredientManager = TestIngredientManagers.createVanillaItemStackIngredientManager(helper.getLevel());
		FurnaceSmeltingCategory recipeCategory = new FurnaceSmeltingCategory(TestGuiHelper.INSTANCE);
		helper.assertEquals(List.of(spongeRecipeId), recipeCategory.getSourceRecipeIds(recipeHolder), "Underlying sponge recipe ID");
		IIngredientSupplier ingredients = IngredientSupplierHelper.getIngredientSupplier(
			recipeHolder,
			recipeCategory,
			ingredientManager,
			ContextMap.EMPTY
		);
		assertStacks(
			helper,
			List.of(new ItemStack(Items.WET_SPONGE), new ItemStack(Items.BUCKET)),
			getItemStacks(ingredients, RecipeIngredientRole.INPUT),
			"Indexed inputs"
		);
		assertStacks(
			helper,
			List.of(new ItemStack(Items.SPONGE), new ItemStack(Items.WATER_BUCKET)),
			getItemStacks(ingredients, RecipeIngredientRole.OUTPUT),
			"Indexed outputs"
		);

		TransferRecipe<RecipeHolder<SmeltingRecipe>> transferRecipe = new TransferRecipe<>(
			recipeHolder,
			List.of(TestRecipeSlotView.item(Items.WET_SPONGE), TestRecipeSlotView.item(Items.BUCKET))
		);
		FurnaceMenu menu = helper.openMenu(FurnaceMenu::new, new ItemStack(Items.WET_SPONGE), new ItemStack(Items.BUCKET));
		var transferResult = helper.transfer(RecipeTypes.SMELTING, transferRecipe, menu);
		helper.assertSuccessfulTransfer(
			transferResult,
			(furnaceMenu, player) -> List.of(furnaceMenu.getSlot(0), furnaceMenu.getSlot(1))
		);

		helper.succeed();
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "API-created smelting recipes display all furnace fuels without indexing them.")
	public static void smeltingRecipeDefaultsToAllFuels(JeiGameTestHelper helper) {
		VanillaRecipeFactory recipeFactory = TestIngredientManagers.createVanillaRecipeFactory(ContextMap.EMPTY);
		RecipeHolder<SmeltingRecipe> recipeHolder = recipeFactory.createSmeltingRecipe(
			Ingredient.of(Items.COBBLESTONE),
			new ItemStack(Items.STONE),
			200,
			0,
			Identifier.fromNamespaceAndPath("test", "stone")
		);

		FurnaceRecipeDisplay display = getFurnaceDisplay(helper, recipeHolder.value());
		helper.assertTrue(display.fuel() instanceof SlotDisplay.AnyFuel, "Expected the default all-fuels display");
		IIngredientManagerInternal ingredientManager = TestIngredientManagers.createVanillaItemStackIngredientManager(helper.getLevel());
		var recipeCategory = new FurnaceSmeltingCategory(TestGuiHelper.INSTANCE);
		IIngredientSupplier ingredients = IngredientSupplierHelper.getIngredientSupplier(
			recipeHolder,
			recipeCategory,
			ingredientManager,
			ContextMap.EMPTY,
			Set.of(RecipeIngredientRole.INPUT, RecipeIngredientRole.OUTPUT)
		);
		assertStacks(helper, List.of(new ItemStack(Items.COBBLESTONE)), getItemStacks(ingredients, RecipeIngredientRole.INPUT), "Indexed inputs");
		assertStacks(helper, List.of(new ItemStack(Items.STONE)), getItemStacks(ingredients, RecipeIngredientRole.OUTPUT), "Indexed outputs");
		helper.assertTrue(ingredients.getIngredients(RecipeIngredientRole.RENDER_ONLY).isEmpty(), "Fuel display must not be indexed");

		FurnaceMenu menu = helper.openMenu(FurnaceMenu::new);
		var transferInfo = new CookingRecipeTransferInfo<>(FurnaceMenu.class, MenuType.FURNACE, RecipeTypes.SMELTING, recipe -> recipeCategory.getFuel(recipe.value()));
		helper.assertEquals(1, transferInfo.getRecipeSlots(menu, recipeHolder).size(), "Normal smelting transfer slot count");

		helper.succeed();
	}

	@GameTest
	@EmptyTemplate
	@TestHolder(description = "The wet-sponge furnace recipe is omitted when its vanilla smelting recipe is unavailable.")
	public static void wetSpongeRecipeRequiresVanillaSmeltingRecipe(JeiGameTestHelper helper) {
		VanillaRecipeFactory recipeFactory = TestIngredientManagers.createVanillaRecipeFactory(ContextMap.EMPTY);

		List<RecipeHolder<SmeltingRecipe>> recipes = FurnaceRecipeMaker.getRecipes(recipeFactory, RecipeMap.EMPTY);

		helper.assertTrue(recipes.isEmpty(), "Expected no special furnace recipes without the vanilla sponge recipe");
		helper.succeed();
	}

	private static FurnaceRecipeDisplay getFurnaceDisplay(JeiGameTestHelper helper, SmeltingRecipe recipe) {
		RecipeDisplay display = recipe.display().getFirst();
		if (display instanceof FurnaceRecipeDisplay furnaceRecipeDisplay) {
			return furnaceRecipeDisplay;
		}
		throw helper.createFailException("Expected a furnace recipe display");
	}

	private static List<ItemStack> getItemStacks(IIngredientSupplier ingredients, RecipeIngredientRole role) {
		return ingredients.getIngredients(role)
			.stream()
			.flatMap(ingredient -> ingredient.getItemStack().stream())
			.toList();
	}

	private static void assertStacks(JeiGameTestHelper helper, List<ItemStack> expected, List<ItemStack> actual, String message) {
		helper.assertEquals(expected.size(), actual.size(), message + " count");
		for (int i = 0; i < expected.size(); i++) {
			helper.assertSameStack(expected.get(i), actual.get(i), message + " at index " + i);
		}
	}
}
