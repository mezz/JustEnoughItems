package mezz.jei.fabric.test;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeLookup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.common.Internal;
import mezz.jei.common.transfer.RecipeTransferService;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import mezz.jei.gui.recipes.RecipesGui;
import mezz.jei.gui.recipes.layouts.IRecipeLayoutList;
import mezz.jei.gui.recipes.lookups.FocusedRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.FireworkStarFadeRecipe;
import net.minecraft.world.item.crafting.FireworkStarRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.Set;

final class CraftingTableFocusClientTest {
	private CraftingTableFocusClientTest() {
	}

	static void run(Minecraft client) {
		var runtime = Internal.getJeiRuntime();
		var factory = runtime.getJeiHelpers().getFocusFactory();
		var table = new ItemStack(Items.CRAFTING_TABLE);
		var station = factory.createFocus(RecipeIngredientRole.CRAFTING_STATION, VanillaTypes.ITEM_STACK, table);
		var unrelated = factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.BEDROCK));
		var input = factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, table);
		var focuses = factory.createFocusGroup(List.of(station, unrelated, input));

		var manager = runtime.getRecipeManager();
		var lookup = manager.createRecipeLookup(RecipeTypes.CRAFTING);
		assertPublicLookup(lookup, List.of(), true);
		assertPublicLookup(lookup.limitFocus(List.of(input)), List.of(RecipeIngredientRole.INPUT), false);

		var selected = FocusedRecipes.create(focuses, manager, manager.getRecipeCategory(RecipeTypes.CRAFTING));
		var gui = runtime.getGuiRuntime();
		var layouts = IRecipeLayoutList.create(Set.of(), null, selected,
			((BookmarkOverlay) gui.getBookmarkOverlay()).getBookmarkList(), manager,
			new RecipeTransferService(runtime.getRecipeTransferManager()), (RecipesGui) gui.getRecipesGui());

		var results = selected.getRecipes();
		boolean foundCrafter = false;
		boolean foundStar = false;
		boolean foundFade = false;
		for (int i = 0; i < results.size(); i++) {
			var result = results.get(i);
			var recipe = result.recipe();
			if (recipe.id().identifier().equals(Identifier.withDefaultNamespace("crafter"))) {
				assertCraftingTableFocuses(result.focuses(), List.of(RecipeIngredientRole.CRAFTING_STATION, RecipeIngredientRole.INPUT));
				foundCrafter = true;
			} else if (recipe.value() instanceof FireworkStarRecipe || recipe.value() instanceof FireworkStarFadeRecipe) {
				assertCraftingTableFocuses(result.focuses(), List.of(RecipeIngredientRole.CRAFTING_STATION));
				var layout = layouts.subList(i, i + 1).getFirst().getRecipeLayout();
				var slots = layout.getRecipeSlotsView();
				var grid = slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
					.map(slot -> slot.getDisplayedItemStack().orElse(ItemStack.EMPTY)).toList();
				if (grid.size() != 9) {
					throw new AssertionError("Expected a complete crafting grid for " + recipe.id() + ", got " + grid);
				}
				var craftingInput = CraftingInput.of(3, 3, grid);
				var displayedOutput = slots.getSlotViews(RecipeIngredientRole.OUTPUT).getFirst().getDisplayedItemStack().orElseThrow();
				if (!recipe.value().matches(craftingInput, client.level) || !displayedOutput.is(Items.FIREWORK_STAR) ||
					!ItemStack.isSameItemSameComponents(recipe.value().assemble(craftingInput), displayedOutput)
				) {
					throw new AssertionError("The displayed inputs must craft the displayed firework star for " + recipe.id());
				}
				foundStar |= recipe.value() instanceof FireworkStarRecipe;
				foundFade |= recipe.value() instanceof FireworkStarFadeRecipe;
			}
		}
		if (!foundCrafter || !foundStar || !foundFade) {
			throw new AssertionError("The crafting table lookup must include the crafter and both firework star recipe types");
		}
	}

	private static void assertPublicLookup(IRecipeLookup<RecipeHolder<CraftingRecipe>> lookup, List<RecipeIngredientRole> expectedRoles, boolean expectFireworkStars) {
		var matches = lookup.getWithMatchingFocuses();
		var recipes = lookup.get().toList();
		if (!List.copyOf(matches.keySet()).equals(recipes)) {
			throw new AssertionError("A lookup with " + expectedRoles + " must return the same recipes in the same order from both methods");
		}
		if (recipes.stream().noneMatch(recipe -> recipe.id().identifier().equals(Identifier.withDefaultNamespace("crafter")))) {
			throw new AssertionError("Expected the crafter in the lookup with " + expectedRoles);
		}
		if (recipes.stream().anyMatch(recipe -> recipe.value() instanceof FireworkStarRecipe) != expectFireworkStars) {
			throw new AssertionError("Firework star recipes should appear in the unfocused lookup and drop out when the crafting table is an input");
		}
		matches.values().forEach(group -> assertCraftingTableFocuses(group, expectedRoles));
	}

	private static void assertCraftingTableFocuses(IFocusGroup group, List<RecipeIngredientRole> expectedRoles) {
		var focuses = group.getAllFocuses();
		var roles = focuses.stream().map(focus -> focus.getRole()).toList();
		if (!roles.equals(expectedRoles) ||
			!focuses.stream().allMatch(focus -> focus.getTypedValue().getItemStack().filter(stack -> stack.is(Items.CRAFTING_TABLE)).isPresent())
		) {
			throw new AssertionError("Expected crafting table focuses " + expectedRoles + ", got " + focuses);
		}
	}
}
