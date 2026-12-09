package mezz.jei.fabric.test;

import mezz.jei.common.Internal;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@SuppressWarnings("UnstableApiUsage")
public final class RecipeBookExclusionClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		JUnitXmlTestReporter.runAndReport("fabric-client-gametest", getClass().getSimpleName(), () -> {
			try (TestSingleplayerContext ignored = context.worldBuilder().create()) {
				JeiFabricClientGameTestAssertions.assertJeiStartedWithSyncedRecipes(context);
				context.runOnClient(client -> {
					var previousScreen = client.gui.screen();
					InventoryScreen inventory = new InventoryScreen(Objects.requireNonNull(client.player));
					client.gui.setScreen(inventory);
					try {
						assertRecipeBookExclusions(inventory);
					} finally {
						client.gui.setScreen(previousScreen);
					}
				});
			}
		});
	}

	private static void assertRecipeBookExclusions(InventoryScreen inventory) {
		RecipeBookComponent<?> book = inventory.children().stream()
			.filter(RecipeBookComponent.class::isInstance)
			.map(RecipeBookComponent.class::cast)
			.findFirst()
			.orElseThrow();
		boolean wasOpen = book.isVisible();
		try {
			book.setVisible(true);
			inventory.updateScreenPositions();
			Set<ImmutableRect2i> expected = book.children().stream()
				.filter(TabNavigationBar.class::isInstance)
				.map(TabNavigationBar.class::cast)
				.flatMap(tabBar -> tabBar.children().stream())
				.filter(TabButton.class::isInstance)
				.map(TabButton.class::cast)
				.filter(AbstractWidget::isVisible)
				.map(RecipeBookExclusionClientGameTest::getWidgetBounds)
				.collect(Collectors.toCollection(HashSet::new));
			if (expected.isEmpty()) {
				throw new AssertionError("The open recipe book must have a visible tab.");
			}
			expected.add(getWidgetBounds(book));

			Set<ImmutableRect2i> openExclusions = getExclusions(inventory);
			if (!openExclusions.containsAll(expected)) {
				throw new AssertionError("JEI must exclude the open recipe book panel and every visible tab. Expected " + expected + ", got " + openExclusions);
			}

			book.setVisible(false);
			inventory.updateScreenPositions();
			if (getExclusions(inventory).stream().anyMatch(expected::contains)) {
				throw new AssertionError("Closing the recipe book must remove its panel and tabs from JEI's exclusions.");
			}
		} finally {
			book.setVisible(wasOpen);
			inventory.updateScreenPositions();
		}
	}

	private static Set<ImmutableRect2i> getExclusions(InventoryScreen inventory) {
		return Internal.getJeiRuntime().getScreenHelper().getGuiExclusionAreas(inventory)
			.map(ImmutableRect2i::new)
			.collect(Collectors.toSet());
	}

	private static ImmutableRect2i getWidgetBounds(AbstractWidget widget) {
		return new ImmutableRect2i(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
	}
}
