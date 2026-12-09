package mezz.jei.fabric.test;

import mezz.jei.api.constants.ModIds;
import mezz.jei.common.platform.Services;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Verifies recipe syncing and config screen rendering before and after joining singleplayer.
 */
@SuppressWarnings("UnstableApiUsage")
public class JeiFabricSingleplayerClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		JUnitXmlTestReporter.runAndReport(
			"fabric-client-gametest",
			getClass().getSimpleName(),
			() -> {
				FabricLoader loader = FabricLoader.getInstance();
				boolean hasConfigGui = loader.isModLoaded("mezz_config_gui");
				if (hasConfigGui) {
					QuickConfigClientGameTest.run(context);
					ConfigGuiKeyModifiersClientGameTest.run(context);
					ConfigScreenClientTest.assertConfigScreenRenders(context, "jei-config-menu");
				}
				try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
					JeiFabricClientGameTestAssertions.assertJeiStartedWithSyncedRecipes(context);
					JeiFabricClientGameTestAssertions.assertServerHasJei(context);
					if (hasConfigGui) {
						ConfigScreenClientTest.run(context);
						ConfigScreenClientTest.assertConfigScreenRenders(context, "jei-config-world");
					} else if (!loader.isModLoaded("modmenu")) {
						context.runOnClient(client -> {
							if (Services.PLATFORM.getConfigHelper().getConfigScreen(ModIds.JEI_ID, client.gui.screen()).isPresent()) {
								throw new AssertionError("JEI must have no settings screen without MezzConfig GUI or Mod Menu");
							}
						});
					}
					RecipeCatalystClientTest.run(context);
					RecipeSlotTooltipClientTest.run(context);
					RecipeScrollGridClientTest.run(context);
					RecipeSourceIdsClientTest.run(context);
					CookingCategoryExtensionClientTest.run(context);
					ExtractorRenderingClientTest.run(context);
					RecipeGuiScrollingClientTest.run(context);
					RecipeTransferShortcutsClientTest.run(context, singleplayer.getServer());
				}
				JeiFabricClientGameTestAssertions.assertClientRecipesCleared(context, "Fabric singleplayer");
			}
		);
	}
}
