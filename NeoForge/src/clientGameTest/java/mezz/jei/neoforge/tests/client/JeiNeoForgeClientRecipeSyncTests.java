package mezz.jei.neoforge.tests.client;

import com.mojang.datafixers.util.Either;
import mezz.jei.common.Internal;
import mezz.jei.common.network.ClientConnectionHelper;
import mezz.jei.test.lib.JUnitXmlTestReporter;
import mezz.jei.test.client.ItemTooltipWrappingTest;
import mezz.jei.test.client.SpriteRenderingTest;
import mezz.jei.test.client.FakeMenuClientTest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Runs client-side recipe sync tests against disposable external servers.
 */
public final class JeiNeoForgeClientRecipeSyncTests {
	private static final String TEST_CASE_PROPERTY = "jei.clientRecipeSyncTest";
	private static final String ALL_TEST_CASES = "all";
	private static final String JUNIT_SUITE_NAME = "neoforge-client-recipe-sync";
	private static final Logger LOGGER = LogManager.getLogger();
	private static final Duration ASSERTION_TIMEOUT = Duration.ofSeconds(60);
	private static final Duration WORLD_LOAD_TIMEOUT = Duration.ofSeconds(120);
	private static final Duration CLIENT_SHUTDOWN_TIMEOUT = Duration.ofSeconds(30);
	private static final AtomicBoolean STARTED = new AtomicBoolean(false);
	private static final ResourceKey<Recipe<?>> CRAFTING_TABLE_RECIPE_KEY = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("crafting_table"));
	private static final ResourceKey<Recipe<?>> AWKWARD_POTION_RECIPE_KEY = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("brewing/potion_water_nether_wart"));

	private JeiNeoForgeClientRecipeSyncTests() {

	}

	public static void register() {
		NeoForge.EVENT_BUS.addListener(JeiNeoForgeClientRecipeSyncTests::onClientTick);
	}

	private static void onClientTick(ClientTickEvent.Post event) {
		if (STARTED.compareAndSet(false, true)) {
			Thread thread = new Thread(JeiNeoForgeClientRecipeSyncTests::runTests, "JEI NeoForge Client Recipe Sync Tests");
			thread.setDaemon(false);
			thread.start();
		}
	}

	private static void runTests() {
		int exitCode = 0;
		String testName = "NeoForge client resources";
		try {
			JeiNeoForgeClientResourceTests.run();
			LOGGER.info("JEI NeoForge client resource test passed");
			JUnitXmlTestReporter.runAndReport("neoforge-client-rendering", "arrowSprites", () -> ClientTestUtil.runOnClient(SpriteRenderingTest::run, Duration.ofSeconds(30)));
			LOGGER.info("JEI NeoForge arrow rendering test passed");
			testName = TestCase.fromSystemPropertyId();
			for (TestCase currentTestCase : TestCase.fromSystemProperty()) {
				testName = currentTestCase.displayName;
				JUnitXmlTestReporter.runAndReport(
					JUNIT_SUITE_NAME,
					currentTestCase.id,
					currentTestCase::run
				);
				LOGGER.info("JEI NeoForge client recipe sync test passed: {}", currentTestCase.displayName);
			}
		} catch (Throwable t) {
			exitCode = 1;
			LOGGER.error("JEI NeoForge client recipe sync test failed: {}", testName, t);
		} finally {
			stopClient(exitCode);
		}
	}

	private static void runSingleplayerTestCase(String name, Runnable assertions) {
		runSingleplayerTestCase(name, GameType.CREATIVE, assertions);
	}

	private static void runSingleplayerTestCase(String name, GameType gameType, Runnable assertions) {
		LOGGER.info("Starting JEI NeoForge client recipe sync test: {}", name);
		try (SingleplayerWorld ignored = SingleplayerWorld.create(gameType)) {
			assertions.run();
		}
		assertJeiClientStateCleared(name);
		LOGGER.info("Finished JEI NeoForge client recipe sync test: {}", name);
	}

	private static void runTestCase(String name, NeoForgeExternalTestServer server, Runnable assertions) {
		LOGGER.info("Starting JEI NeoForge client recipe sync test: {}", name);
		try (NeoForgeExternalTestServer.Connection connection = server.connect()
		) {
			assertions.run();
		}
		assertJeiClientStateCleared(name);
		LOGGER.info("Finished JEI NeoForge client recipe sync test: {}", name);
	}

	private static void assertSyncedRecipesFromSingleplayer() {
		ClientTestUtil.waitForAsync(
			client -> Internal.getOptionalJeiRuntime().isPresent() &&
				client.hasSingleplayerServer() &&
				Internal.hasClientSyncedRecipes() &&
				hasVanillaRecipes(Internal.getClientSyncedRecipes()) &&
				Internal.getServerConnection().isJeiOnServer() &&
				Internal.getServerConnection().isSameModLoader(),
			ASSERTION_TIMEOUT,
			() -> "Expected JEI to detect the integrated NeoForge server with JEI, and use synced recipes. " + describeRecipeState()
		);
		JUnitXmlTestReporter.runAndReport("neoforge-client-rendering", "itemTooltipWrapping", () -> ClientTestUtil.runOnClient(JeiNeoForgeClientRecipeSyncTests::assertItemTooltipWrapping));
	}

	private static void assertItemTooltipWrapping(Minecraft client) {
		Component addonLine = Component.literal("An extra line supplied by the NeoForge tooltip event.");
		Consumer<RenderTooltipEvent.GatherComponents> listener = event -> event.getTooltipElements().add(Either.left(addonLine));
		NeoForge.EVENT_BUS.addListener(RenderTooltipEvent.GatherComponents.class, listener);
		try {
			ItemTooltipWrappingTest.run(client, List.of(addonLine));
		} finally {
			NeoForge.EVENT_BUS.unregister(listener);
		}
	}

	private static void assertSyncedRecipesFromJeiServer() {
		ClientTestUtil.waitForAsync(
			client -> Internal.getOptionalJeiRuntime().isPresent() &&
				Internal.hasClientSyncedRecipes() &&
				hasVanillaRecipes(Internal.getClientSyncedRecipes()) &&
				Internal.getServerConnection().isJeiOnServer() &&
				Internal.getServerConnection().isSameModLoader(),
			ASSERTION_TIMEOUT,
			() -> "Expected JEI to detect a server with the client's mod loader and JEI, and use synced recipes. " + describeRecipeState()
		);
	}

	private static void assertFallbackRecipesFromVanillaServer() {
		ClientTestUtil.waitForAsync(
			client -> Internal.getOptionalJeiRuntime().isPresent() &&
				!Internal.hasClientSyncedRecipes() &&
				hasVanillaRecipes(Internal.getClientSyncedRecipes()) &&
				!Internal.getServerConnection().isJeiOnServer() &&
				!Internal.getServerConnection().isSameModLoader(),
			ASSERTION_TIMEOUT,
			() -> "Expected JEI to detect a server without the client's mod loader and use fallback vanilla recipes. " + describeRecipeState()
		);
	}

	private static void assertFallbackRecipesFromServerWithoutJei() {
		ClientTestUtil.waitForAsync(
			client -> Internal.getOptionalJeiRuntime().isPresent() &&
				!Internal.hasClientSyncedRecipes() &&
				hasVanillaRecipes(Internal.getClientSyncedRecipes()) &&
				!Internal.getServerConnection().isJeiOnServer() &&
				Internal.getServerConnection().isSameModLoader(),
			ASSERTION_TIMEOUT,
			() -> "Expected JEI to detect a server with the client's mod loader but without JEI and use fallback vanilla recipes. " + describeRecipeState()
		);
	}

	private static void assertRecipeUpdatesReplaceRecipesOnSameConnection() {
		RecipeMap updatedRecipes = ClientTestUtil.computeOnClient(client -> {
			RecipeMap syncedRecipes = Internal.getClientSyncedRecipes();
			List<RecipeHolder<?>> recipes = syncedRecipes.values().stream()
				.filter(recipe -> !recipe.id().equals(CRAFTING_TABLE_RECIPE_KEY))
				.toList();
			if (recipes.size() == syncedRecipes.values().size()) {
				throw new AssertionError("Expected the synced recipes to contain the crafting table recipe before the update.");
			}
			var recipeRegistries = new RegistrySetBuilder()
				.add(
					Registries.RECIPE,
					context -> recipes.forEach(recipe -> context.register(recipe.id(), recipe.value()))
				)
				.build(client.level.registryAccess());
			return RecipeMap.create(recipeRegistries.lookupOrThrow(Registries.RECIPE));
		});

		ClientTestUtil.runOnClient(client -> {
			Object initialRuntime = Internal.getJeiRuntime();
			NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(Set.<RecipeType<?>>of(RecipeType.CRAFTING), updatedRecipes));
			if (!Internal.hasClientSyncedRecipes() ||
				Internal.getClientSyncedRecipes().byKey(CRAFTING_TABLE_RECIPE_KEY) != null ||
				Internal.getJeiRuntime() == initialRuntime
			) {
				throw new AssertionError("Expected the recipe update to replace the runtime and remove the crafting table recipe.");
			}

			Object updatedRuntime = Internal.getJeiRuntime();
			NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(Set.of(), RecipeMap.EMPTY));
			if (!Internal.hasClientFallbackRecipes() ||
				Internal.getClientSyncedRecipes().byKey(CRAFTING_TABLE_RECIPE_KEY) == null ||
				Internal.getJeiRuntime() == updatedRuntime
			) {
				throw new AssertionError("Expected the empty update to replace the runtime and restore fallback recipes.");
			}

			Object fallbackRuntime = Internal.getJeiRuntime();
			NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(Set.<RecipeType<?>>of(RecipeType.CRAFTING), RecipeMap.EMPTY));
			if (!Internal.hasClientSyncedRecipes() ||
				!Internal.getClientSyncedRecipes().values().isEmpty() ||
				Internal.getJeiRuntime() == fallbackRuntime
			) {
				throw new AssertionError("Expected the explicit empty recipe sync to replace the runtime and preserve the empty map.");
			}
		}, ASSERTION_TIMEOUT);
	}

	private static boolean hasVanillaRecipes(RecipeMap recipeMap) {
		return !recipeMap.values().isEmpty() &&
			recipeMap.byKey(CRAFTING_TABLE_RECIPE_KEY) != null &&
			recipeMap.byKey(AWKWARD_POTION_RECIPE_KEY) != null;
	}

	private static void assertJeiClientStateCleared(String name) {
		ClientTestUtil.waitForAsync(
			client -> {
				return Internal.getOptionalJeiRuntime().isEmpty() &&
					!Internal.hasClientRecipes() &&
					!Internal.hasClientSyncedRecipes() &&
					!Internal.hasClientFallbackRecipes() &&
					Internal.getClientSyncedRecipes().values().isEmpty() &&
					!Internal.getServerConnection().isJeiOnServer() &&
					!Internal.getServerConnection().isSameModLoader();
			},
			ASSERTION_TIMEOUT,
			() -> "Expected JEI client state to be cleared after disconnecting from " + name + ". " + describeJeiClientState()
		);
	}

	private static String describeJeiClientState() {
		return ClientTestUtil.computeOnClient(client -> {
			boolean hasRuntime = Internal.getOptionalJeiRuntime().isPresent();
			boolean hasClientRecipes = Internal.hasClientRecipes();
			boolean hasSyncedRecipes = Internal.hasClientSyncedRecipes();
			boolean hasFallbackRecipes = Internal.hasClientFallbackRecipes();
			RecipeMap recipes = Internal.getClientSyncedRecipes();
			return "runtime=" + hasRuntime +
				", hasClientRecipes=" + hasClientRecipes +
				", synced=" + hasSyncedRecipes +
				", fallback=" + hasFallbackRecipes +
				", recipeCount=" + recipes.values().size() +
				", hasCraftingTable=" + (recipes.byKey(CRAFTING_TABLE_RECIPE_KEY) != null) +
				", jeiOnServer=" + Internal.getServerConnection().isJeiOnServer() +
				", sameModLoader=" + Internal.getServerConnection().isSameModLoader() +
				", serverBrand=" + ClientConnectionHelper.getServerBrand();
		});
	}

	private static String describeRecipeState() {
		return ClientTestUtil.computeOnClient(client -> {
			boolean hasRuntime = Internal.getOptionalJeiRuntime().isPresent();
			boolean hasSyncedRecipes = Internal.hasClientSyncedRecipes();
			RecipeMap recipes = Internal.getClientSyncedRecipes();
			return "runtime=" + hasRuntime +
				", synced=" + hasSyncedRecipes +
				", recipeCount=" + recipes.values().size() +
				", hasCraftingTable=" + (recipes.byKey(CRAFTING_TABLE_RECIPE_KEY) != null) +
				", hasAwkwardPotion=" + (recipes.byKey(AWKWARD_POTION_RECIPE_KEY) != null) +
				", jeiOnServer=" + Internal.getServerConnection().isJeiOnServer() +
				", sameModLoader=" + Internal.getServerConnection().isSameModLoader() +
				", serverBrand=" + ClientConnectionHelper.getServerBrand() +
				", hasLevel=" + (client.level != null) +
				", hasSingleplayerServer=" + client.hasSingleplayerServer();
		});
	}

	private static void stopClient(int exitCode) {
		try {
			ClientTestUtil.runOnClient(Minecraft::stop);
		} catch (Throwable t) {
			exitCode = 1;
			LOGGER.error("Failed to stop Minecraft after JEI NeoForge client recipe sync tests.", t);
		}
		startClientShutdownWatchdog();
		if (exitCode != 0) {
			System.exit(exitCode);
		}
	}

	private static void startClientShutdownWatchdog() {
		Thread watchdog = new Thread(() -> {
			try {
				Thread.sleep(CLIENT_SHUTDOWN_TIMEOUT);
			} catch (InterruptedException ignored) {
				return;
			}
			System.err.println("Minecraft client did not exit within " + CLIENT_SHUTDOWN_TIMEOUT + "; failing the client test JVM.");
			Runtime.getRuntime().halt(1);
		}, "JEI NeoForge Client Test Shutdown Watchdog");
		watchdog.setDaemon(true);
		watchdog.start();
	}

	private enum TestCase {
		INSPECTION("inspection", "NeoForge inspection API") {
			@Override
			public void run() {
				runSingleplayerTestCase(displayName(), GameType.SURVIVAL, () -> {
					assertSyncedRecipesFromSingleplayer();
					RecipeIngredientNavigationTest.run();
					JeiNeoForgeInspectionTests.run();
				});
			}
		},
		SINGLEPLAYER("singleplayer", "NeoForge singleplayer") {
			@Override
			public void run() {
				runSingleplayerTestCase(displayName(), () -> {
					assertSyncedRecipesFromSingleplayer();
					JeiNeoForgeClientTextInputTests.run();
					FakeMenuClientTest.run(ClientTestUtil::runOnClient, condition -> ClientTestUtil.waitForAsync(
						condition, ASSERTION_TIMEOUT, () -> "Timed out waiting for fake-menu player replacement"
					));
				});
			}
		},
		NEOFORGE_SERVER_WITH_JEI("neoforgeServerWithJei", "NeoForge server with JEI") {
			@Override
			public void run() {
				try (NeoForgeExternalTestServer server = NeoForgeExternalTestServer.startNeoForgeWithJei()) {
					runTestCase(displayName(), server, () -> {
						assertSyncedRecipesFromJeiServer();
						assertRecipeUpdatesReplaceRecipesOnSameConnection();
					});
				}
			}
		},
		NEOFORGE_SERVER_WITHOUT_JEI("neoforgeServerWithoutJei", "NeoForge server without JEI") {
			@Override
			public void run() {
				try (NeoForgeExternalTestServer server = NeoForgeExternalTestServer.startNeoForgeWithoutJei()) {
					runTestCase(displayName(), server, JeiNeoForgeClientRecipeSyncTests::assertFallbackRecipesFromServerWithoutJei);
				}
			}
		},
		VANILLA_SERVER_WITHOUT_JEI("vanillaServerWithoutJei", "vanilla server without JEI") {
			@Override
			public void run() {
				try (NeoForgeExternalTestServer server = NeoForgeExternalTestServer.startVanilla()) {
					runTestCase(displayName(), server, JeiNeoForgeClientRecipeSyncTests::assertFallbackRecipesFromVanillaServer);
				}
			}
		};

		private final String id;
		private final String displayName;

		TestCase(String id, String displayName) {
			this.id = id;
			this.displayName = displayName;
		}

		public abstract void run();

		protected String displayName() {
			return displayName;
		}

		public static List<TestCase> fromSystemProperty() {
			String id = fromSystemPropertyId();
			if (ALL_TEST_CASES.equals(id)) {
				return Arrays.asList(values());
			}
			return Arrays.stream(values())
				.filter(testCase -> testCase.id.equals(id))
				.findFirst()
				.map(List::of)
				.orElseThrow(() -> new IllegalArgumentException(
					"Unknown JEI client recipe sync test case '" + id + "'. Expected one of: " + validIds()
				));
		}

		public static String fromSystemPropertyId() {
			return System.getProperty(TEST_CASE_PROPERTY, "");
		}

		private static String validIds() {
			String singleTestCaseIds = Arrays.stream(values())
				.map(testCase -> testCase.id)
				.collect(Collectors.joining(", "));
			return "[" + ALL_TEST_CASES + ", " + singleTestCaseIds + "]";
		}
	}

	private static final class SingleplayerWorld implements AutoCloseable {
		private final String levelId;

		private SingleplayerWorld(String levelId) {
			this.levelId = levelId;
		}

		public static SingleplayerWorld create(GameType gameType) {
			String levelId = "jei-client-test-" + UUID.randomUUID();
			ClientTestUtil.runOnClient(client -> {
				LevelSettings levelSettings = new LevelSettings(
					"JEI Client Test",
					gameType,
					LevelSettings.DifficultySettings.DEFAULT,
					true,
					WorldDataConfiguration.DEFAULT
				);
				client.createWorldOpenFlows()
					.createFreshLevel(levelId, levelSettings, WorldOptions.testWorldWithRandomSeed(), WorldPresets::createTestWorldDimensions, new TitleScreen());
			}, WORLD_LOAD_TIMEOUT);
			ClientTestUtil.waitForAsync(
				client -> client.level != null && client.hasSingleplayerServer(),
				ASSERTION_TIMEOUT,
				() -> "Timed out creating integrated server world: " + levelId
			);
			return new SingleplayerWorld(levelId);
		}

		@Override
		public void close() {
			ClientTestUtil.runOnClient(client -> {
				if (client.level != null) {
					client.level.disconnect(Component.literal("Disconnecting"));
					client.disconnectWithSavingScreen();
				}
			}, WORLD_LOAD_TIMEOUT);
			ClientTestUtil.waitForAsync(
				client -> client.level == null && !client.hasSingleplayerServer(),
				ASSERTION_TIMEOUT,
				() -> "Timed out disconnecting from integrated server world: " + levelId
			);
			ClientTestUtil.runOnClient(client -> {
				try (LevelStorageSource.LevelStorageAccess access = client.getLevelSource().createAccess(levelId)) {
					access.deleteLevel();
				} catch (IOException e) {
					throw new AssertionError("Failed to delete integrated server test world: " + levelId, e);
				}
				client.gui.setScreen(new TitleScreen());
			}, WORLD_LOAD_TIMEOUT);
		}
	}
}
