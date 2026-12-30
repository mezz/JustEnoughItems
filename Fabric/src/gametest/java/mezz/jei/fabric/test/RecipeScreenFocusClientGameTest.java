package mezz.jei.fabric.test;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.common.Internal;
import mezz.jei.gui.recipes.RecipesGui;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/** Opening a new focus in the visible recipe screen must preserve its lifecycle and parent. */
@SuppressWarnings("UnstableApiUsage")
public class RecipeScreenFocusClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		JUnitXmlTestReporter.runAndReport("fabric-client-gametest", getClass().getSimpleName(), () -> {
			try (var ignored = context.worldBuilder().create()) {
				JeiFabricClientGameTestAssertions.assertJeiStartedWithSyncedRecipes(context);
				context.runOnClient(client -> {
					var parent = new InventoryScreen(Objects.requireNonNull(client.player));
					client.gui.setScreen(parent);
					var runtime = Internal.getJeiRuntime();
					var gui = (RecipesGui) runtime.getRecipesGui();
					var factory = runtime.getJeiHelpers().getFocusFactory();
					var first = factory.createFocus(RecipeIngredientRole.CRAFTING_STATION, VanillaTypes.ITEM_STACK, new ItemStack(Items.CRAFTING_TABLE));
					var second = factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.IRON_INGOT));
					var removed = new AtomicInteger();
					try {
						gui.show(List.of(first));
						check(client.gui.screen() == gui, "First focus must open the recipe screen");
						ScreenEvents.remove(gui).register(screen -> removed.incrementAndGet());
						gui.show(List.of(second));
						check(client.gui.screen() == gui, "Second focus must keep the same screen");
						check(removed.get() == 0, "Changing focus must not remove the visible screen");
						check(gui.getFocuses().size() == 1 && gui.getFocuses().getFirst().getTypedValue()
							.getItemStack().filter(stack -> stack.is(Items.IRON_INGOT)).isPresent(), "The second focus must update the lookup");
						gui.onClose();
						check(client.gui.screen() == parent, "Closing recipes must restore the original parent");
						check(removed.get() == 1, "Closing recipes must remove the screen once");
					} finally {
						client.gui.setScreen(null);
					}
				});
			}
		});
	}

	private static void check(boolean condition, String message) {
		if (!condition)
			throw new AssertionError(message);
	}
}
