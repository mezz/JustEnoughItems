package mezz.jei.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.gui.overlay.ingredients.IIngredientListOverlayContents;
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation;
import mezz.jei.test.client.ReflectionUtil;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.mezzdev.config.api.value.IConfigValue;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Opens a scaled inventory with enough bookmarks to fill an eight-by-eight grid. */
@SuppressWarnings("UnstableApiUsage")
abstract class InventoryOverlayClientGameTest implements FabricClientGameTest {
	@Override
	public final void runTest(ClientGameTestContext context) {
		JUnitXmlTestReporter.runAndReport("fabric-client-gametest", getClass().getSimpleName(), () -> {
			try (TestSingleplayerContext ignored = context.worldBuilder().create()) {
				JeiFabricClientGameTestAssertions.assertJeiStartedWithSyncedRecipes(context);
				List<Runnable> cleanup = new ArrayList<>();
				int[] windowSize = context.computeOnClient(client -> new int[]{client.getWindow().getScreenWidth(), client.getWindow().getScreenHeight()});
				try {
					context.runOnClient(client -> {
						int scale = client.options.guiScale().get();
						cleanup.add(() -> {
							client.options.guiScale().set(scale);
							client.resizeGui();
						});
						client.options.guiScale().set(2);
						client.resizeGui();
						var configs = Internal.getClientConfigs();
						set(cleanup, configs.getClientConfig().recipeGuiWidth(), 240);
						set(cleanup, configs.getClientConfig().maxRecipeGuiHeight(), 260);
						set(cleanup, configs.getClientConfig().lookupHistoryEnabled(), false);
						var runtime = Internal.getJeiRuntime();
						for (var bookmark : runtime.getIngredientManager().getAllTypedIngredients(VanillaTypes.ITEM_STACK).stream().limit(64).toList()) {
							if (runtime.getBookmarkManager().add(bookmark)) {
								cleanup.add(() -> runtime.getBookmarkManager().remove(bookmark));
							}
						}
					});
					context.getInput().resizeWindow(1400, 1000);
					context.runOnClient(client -> client.gui.setScreen(new InventoryScreen(Objects.requireNonNull(client.player))));
					checkInventory(context, cleanup);
				} finally {
					context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
					context.runOnClient(client -> {
						client.gui.setScreen(null);
						cleanup.reversed().forEach(Runnable::run);
					});
					context.getInput().resizeWindow(windowSize[0], windowSize[1]);
				}
			}
		});
	}

	abstract void checkInventory(ClientGameTestContext context, List<Runnable> cleanup);

	static <T> void set(List<Runnable> cleanup, IConfigValue<T> config, T value) {
		T original = config.get();
		cleanup.add(() -> config.set(original));
		config.set(value);
	}

	static IngredientGridWithNavigation grid(boolean bookmarks) {
		var runtime = Internal.getJeiRuntime();
		Object overlay = runtime.getIngredientListOverlay();
		if (bookmarks) {
			overlay = runtime.getBookmarkOverlay();
		}
		return (IngredientGridWithNavigation) new ReflectionUtil().getFieldWithClass(overlay, IIngredientListOverlayContents.class).findFirst().orElseThrow();
	}

	static IIngredientGridConfig gridConfig(boolean bookmarks) {
		var configs = Internal.getClientConfigs();
		if (bookmarks) {
			return configs.getBookmarkListConfig();
		}
		return configs.getIngredientListConfig();
	}

	static void move(ClientGameTestContext context, double x, double y) {
		double[] position = context.computeOnClient(client -> new double[]{
			x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
			y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()
		});
		context.getInput().setCursorPos(position[0], position[1]);
		// Minecraft batches pointer motion. Dispatch the drag before the test releases the button.
		context.runOnClient(client -> client.mouseHandler.handleAccumulatedMovement());
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
