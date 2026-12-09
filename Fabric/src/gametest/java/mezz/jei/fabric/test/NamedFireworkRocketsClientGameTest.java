package mezz.jei.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.common.Internal;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Checks named rocket variants from creative-tab collection through the recipe shortcut. */
@SuppressWarnings("UnstableApiUsage")
public class NamedFireworkRocketsClientGameTest implements FabricClientGameTest {
	private static final String SEARCH = "jeirocketprobe";

	@Override
	public void runTest(ClientGameTestContext context) {
		JUnitXmlTestReporter.runAndReport("fabric-client-gametest", getClass().getSimpleName(), () -> {
			AtomicBoolean addSamples = new AtomicBoolean(true);
			context.runOnClient(client -> CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
				if (addSamples.get()) {
					output.accept(rocket("Red"));
					output.accept(rocket("Blue"));
				}
			}));
			try (TestSingleplayerContext ignored = context.worldBuilder().create()) {
				JeiFabricClientGameTestAssertions.assertJeiStartedWithSyncedRecipes(context);
				assertNamedRockets(context);
			} finally {
				addSamples.set(false);
			}
			JeiFabricClientGameTestAssertions.assertClientRecipesCleared(context, "named firework rockets");
		});
	}

	private static void assertNamedRockets(ClientGameTestContext context) {
		List<Runnable> cleanup = new ArrayList<>();
		try {
			context.runOnClient(client -> {
				var toggleState = Internal.getClientToggleState();
				boolean overlayEnabled = toggleState.isOverlayEnabled();
				cleanup.add(() -> toggleState.setOverlayEnabled(overlayEnabled));
				toggleState.setOverlayEnabled(true);
				var filter = Internal.getJeiRuntime().getGuiRuntime().getIngredientFilter();
				String originalFilter = filter.getFilterText();
				cleanup.add(() -> filter.setFilterText(originalFilter));
				filter.setFilterText(SEARCH);
				var recipeKey = Objects.requireNonNull(KeyMapping.get("key.jei.showRecipe"));
				cleanup.add(KeyMappingTestHelper.rebindUnmodified(recipeKey, InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_R)));
				int guiScale = client.options.guiScale().get();
				cleanup.add(() -> {
					client.options.guiScale().set(guiScale);
					client.resizeGui();
				});
				client.options.guiScale().set(2);
				client.resizeGui();
				client.gui.setScreen(new InventoryScreen(Objects.requireNonNull(client.player)));
			});
			context.waitFor(client -> overlay().isListDisplayed());
			ScreenRenderTracker.awaitNextFrame(context);
			context.runOnClient(client -> check(overlay().getVisibleIngredients(VanillaTypes.ITEM_STACK).size() == 2,
				"Expected exactly two named rockets in the ingredient grid"));

			var redRecipes = openRecipes(context, "Red");
			var blueRecipes = openRecipes(context, "Blue");
			check(redRecipes.equals(blueRecipes), "Both named rockets must open the same recipes. Red: " + redRecipes + ", blue: " + blueRecipes);
		} finally {
			context.runOnClient(client -> {
				client.gui.setScreen(null);
				cleanup.reversed().forEach(Runnable::run);
			});
		}
	}

	private static Map<IRecipeType<?>, List<?>> openRecipes(ClientGameTestContext context, String color) {
		ItemStack expected = context.computeOnClient(client -> rocket(color));
		Point position = context.computeOnClient(client -> findRocket(expected));
		int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
		context.getInput().setCursorPos(position.x() * scale, position.y() * scale);
		context.waitTick();
		context.runOnClient(client -> check(matches(overlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK), expected),
			"Expected to hover the " + color + " rocket in the ingredient grid"));
		context.takeScreenshot("named-firework-rocket-" + color);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitFor(client -> Internal.getJeiRuntime().getGuiRuntime().getRecipesGui().isOpen());
		ScreenRenderTracker.awaitNextFrame(context);

		var results = context.computeOnClient(client -> {
			var runtime = Internal.getJeiRuntime();
			var gui = runtime.getGuiRuntime().getRecipesGui();
			List<IFocus<?>> focuses = gui.getFocuses();
			check(focuses.size() == 1, "Expected one focus for the " + color + " rocket");
			IFocus<?> focus = focuses.getFirst();
			check(focus.getRole() == RecipeIngredientRole.OUTPUT &&
				focus.getTypedValue().getItemStack().filter(stack -> matches(stack, expected)).isPresent(),
				"The recipe shortcut must focus the hovered " + color + " rocket");
			Map<IRecipeType<?>, List<?>> recipes = new LinkedHashMap<>();
			for (var category : gui.getRecipeCategories()) {
				var type = category.getRecipeType();
				recipes.put(type, runtime.getRecipeManager().createRecipeLookup(type).limitFocus(List.of(focus)).get().toList());
			}
			check(recipes.getOrDefault(RecipeTypes.CRAFTING, List.of()).stream()
				.anyMatch(recipe -> recipe instanceof RecipeHolder<?> holder && holder.value() instanceof FireworkRocketRecipe),
				"Expected the firework rocket crafting recipe for the " + color + " rocket");
			check(!gui.getVisibleRecipeLayouts().isEmpty(), "Expected a rendered recipe for the " + color + " rocket");
			return recipes;
		});
		context.takeScreenshot("named-firework-rocket-recipes-" + color);
		context.runOnClient(client -> Objects.requireNonNull(client.gui.screen(), "Expected the JEI recipes screen").onClose());
		context.waitForScreen(InventoryScreen.class);
		ScreenRenderTracker.awaitNextFrame(context);
		return results;
	}

	private static Point findRocket(ItemStack expected) {
		var overlay = overlay();
		var bounds = overlay.getGridBounds();
		for (int y = bounds.top(); y < bounds.top() + bounds.height(); y += 4) {
			for (int x = bounds.left(); x < bounds.left() + bounds.width(); x += 4) {
				boolean matches = overlay.getIngredientUnderMouse(x, y)
					.flatMap(ingredient -> ingredient.getTypedIngredient().getItemStack().stream())
					.anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, expected));
				if (matches) {
					return new Point(x, y);
				}
			}
		}
		throw new AssertionError("Expected visible ingredient " + expected.getHoverName().getString());
	}

	private static boolean matches(@Nullable ItemStack stack, ItemStack expected) {
		return stack != null && ItemStack.isSameItemSameComponents(stack, expected);
	}

	private static IngredientListOverlay overlay() {
		return (IngredientListOverlay) Internal.getJeiRuntime().getGuiRuntime().getIngredientListOverlay();
	}

	private static ItemStack rocket(String color) {
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.CUSTOM_NAME, Component.literal(SEARCH + " " + color + " Rocket"));
		rocket.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
		return rocket;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private record Point(int x, int y) {}
}
