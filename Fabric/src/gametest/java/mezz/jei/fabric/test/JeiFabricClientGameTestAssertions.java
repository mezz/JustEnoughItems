package mezz.jei.fabric.test;

import mezz.jei.common.Internal;
import mezz.jei.common.network.ClientConnectionHelper;
import mezz.jei.common.network.IConnectionToServer;
import mezz.jei.fabric.events.JeiLifecycleEvents;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.impl.recipe.sync.SynchronizedRecipesImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

@SuppressWarnings("UnstableApiUsage")
final class JeiFabricClientGameTestAssertions {
	private static final Duration ASYNC_TIMEOUT = Duration.ofSeconds(10);
	private static final ResourceKey<Recipe<?>> CRAFTING_TABLE_RECIPE_KEY = ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("crafting_table"));

	private JeiFabricClientGameTestAssertions() {

	}

	public static void assertJeiStartedWithSyncedRecipes(ClientGameTestContext context) {
		awaitJeiRuntime(context);
		assertJeiTexturesLoaded(context);

		boolean hasSyncedRecipes = context.computeOnClient(client -> Internal.hasClientSyncedRecipes());
		if (!hasSyncedRecipes) {
			throw new AssertionError("Expected JEI to keep Fabric's synced recipes after joining a world.");
		}

		RecipeMap syncedRecipes = context.computeOnClient(client -> Internal.getClientSyncedRecipes());
		assertHasVanillaRecipes(syncedRecipes, "Expected JEI to keep Fabric's synced recipes after joining a world.");
	}

	public static void assertJeiStartedWithFallbackRecipes(ClientGameTestContext context) {
		awaitJeiRuntime(context);
		assertJeiTexturesLoaded(context);

		boolean hasSyncedRecipes = context.computeOnClient(client -> Internal.hasClientSyncedRecipes());
		if (hasSyncedRecipes) {
			throw new AssertionError("Expected JEI to use fallback vanilla recipes when the server does not sync recipes.");
		}

		RecipeMap fallbackRecipes = context.computeOnClient(client -> Internal.getClientSyncedRecipes());
		assertHasVanillaRecipes(fallbackRecipes, "Expected JEI to use fallback vanilla recipes when the server does not sync recipes.");
	}

	public static void assertRecipeUpdatesReplaceRecipesOnSameConnection(ClientGameTestContext context) {
		RecipeMap updatedRecipes = context.computeOnClient(client -> {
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
					bootstrap -> recipes.forEach(recipe -> bootstrap.register(recipe.id(), recipe.value()))
				)
				.build(client.level.registryAccess());
			return RecipeMap.create(recipeRegistries.lookupOrThrow(Registries.RECIPE));
		});

		context.runOnClient(client -> {
			Object initialRuntime = Internal.getJeiRuntime();
			ClientRecipeSynchronizedEvent.EVENT.invoker()
				.onRecipesSynchronized(client, new SynchronizedRecipesImpl(updatedRecipes));
			JeiLifecycleEvents.AFTER_RECIPES_UPDATED.invoker().run();
			if (!Internal.hasClientSyncedRecipes() ||
				Internal.getClientSyncedRecipes().byKey(CRAFTING_TABLE_RECIPE_KEY) != null ||
				Internal.getJeiRuntime() == initialRuntime
			) {
				throw new AssertionError("Expected the recipe update to replace the runtime and remove the crafting table recipe.");
			}

			Object updatedRuntime = Internal.getJeiRuntime();
			JeiLifecycleEvents.AFTER_RECIPES_UPDATED.invoker().run();
			if (!Internal.hasClientFallbackRecipes() ||
				Internal.getClientSyncedRecipes().byKey(CRAFTING_TABLE_RECIPE_KEY) == null ||
				Internal.getJeiRuntime() == updatedRuntime
			) {
				throw new AssertionError("Expected the empty update to replace the runtime and restore fallback recipes.");
			}

			Object fallbackRuntime = Internal.getJeiRuntime();
			ClientRecipeSynchronizedEvent.EVENT.invoker()
				.onRecipesSynchronized(client, SynchronizedRecipesImpl.EMPTY);
			JeiLifecycleEvents.AFTER_RECIPES_UPDATED.invoker().run();
			if (!Internal.hasClientSyncedRecipes() ||
				!Internal.getClientSyncedRecipes().values().isEmpty() ||
				Internal.getJeiRuntime() == fallbackRuntime
			) {
				throw new AssertionError("Expected the explicit empty recipe sync to replace the runtime and preserve the empty map.");
			}
		});
	}

	static void awaitJeiRuntime(ClientGameTestContext context) {
		waitForAsync(context, client -> Internal.getOptionalJeiRuntime().isPresent(), "JEI did not start after joining the server");
	}

	static void waitForAsync(ClientGameTestContext context, Predicate<Minecraft> condition, String message) {
		waitForAsync(context, condition, ASYNC_TIMEOUT, () -> message);
	}

	static void waitForAsync(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> condition, String message) {
		waitForAsync(context, () -> server.computeOnServer(condition::test), ASYNC_TIMEOUT, () -> message);
	}

	static void waitForAsync(ClientGameTestContext context, Predicate<Minecraft> condition, Duration timeout, Supplier<String> timeoutMessage) {
		waitForAsync(context, () -> context.computeOnClient(condition::test), timeout, timeoutMessage);
	}

	private static void waitForAsync(ClientGameTestContext context, BooleanSupplier condition, Duration timeout, Supplier<String> timeoutMessage) {
		// Let Fabric advance the game between samples while the server or renderer completes its own work.
		long deadline = System.nanoTime() + timeout.toNanos();
		while (!condition.getAsBoolean()) {
			if (System.nanoTime() - deadline >= 0) {
				throw new AssertionError(timeoutMessage.get());
			}
			context.waitTick();
		}
	}

	/** Waits for the integrated server to process packets sent by the preceding client input. */
	static void awaitServerInput(ClientGameTestContext context, TestServerContext server) {
		int selected = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
		int next = (selected + 1) % Inventory.getSelectionSize();
		// Hotbar updates and JEI inventory actions arrive on the same ordered connection.
		// Observe a later slot change on the server before asserting that an input did nothing.
		waitForAsync(context, server, minecraft -> minecraft.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot() == selected,
			"Server did not receive the initial hotbar selection");
		try {
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(next));
			waitForAsync(context, server, minecraft -> minecraft.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot() == next,
				"Server did not receive the changed hotbar selection");
		} finally {
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(selected));
		}
		waitForAsync(context, server, minecraft -> minecraft.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot() == selected,
			"Server did not receive the restored hotbar selection");
	}

	public static void assertServerHasJei(ClientGameTestContext context) {
		assertSameModLoader(context);

		boolean isJeiOnServer = context.computeOnClient(client -> Internal.getServerConnection().isJeiOnServer());
		if (!isJeiOnServer) {
			String serverBrand = context.computeOnClient(client -> ClientConnectionHelper.getServerBrand());
			throw new AssertionError("Expected JEI to detect that JEI is installed on the " + serverBrand + " server.");
		}
	}

	public static void assertServerMissingJei(ClientGameTestContext context) {
		assertSameModLoader(context);

		boolean isJeiOnServer = context.computeOnClient(client -> Internal.getServerConnection().isJeiOnServer());
		if (isJeiOnServer) {
			String serverBrand = context.computeOnClient(client -> ClientConnectionHelper.getServerBrand());
			throw new AssertionError("Expected JEI to detect that JEI is missing from the " + serverBrand + " server.");
		}
	}

	public static void assertVanillaServer(ClientGameTestContext context) {
		boolean sameModLoader = context.computeOnClient(client -> Internal.getServerConnection().isSameModLoader());
		if (sameModLoader) {
			String serverBrand = context.computeOnClient(client -> ClientConnectionHelper.getServerBrand());
			throw new AssertionError("Expected JEI to detect a server without the client's mod loader, got: " + serverBrand);
		}

		boolean isJeiOnServer = context.computeOnClient(client -> Internal.getServerConnection().isJeiOnServer());
		if (isJeiOnServer) {
			throw new AssertionError("Expected JEI to detect that JEI is missing from the vanilla server.");
		}
	}

	public static void assertClientRecipesCleared(ClientGameTestContext context, String name) {
		waitForAsync(context, client -> client.level == null &&
			Internal.getOptionalJeiRuntime().isEmpty() &&
			!Internal.hasClientRecipes() &&
			Internal.getClientSyncedRecipes().values().isEmpty(),
			"Expected JEI to clear client recipes after disconnecting from " + name);
	}

	private static void assertSameModLoader(ClientGameTestContext context) {
		boolean sameModLoader = context.computeOnClient(client -> {
			IConnectionToServer serverConnection = Internal.getServerConnection();
			return serverConnection.isSameModLoader();
		});
		if (!sameModLoader) {
			String serverBrand = context.computeOnClient(client -> ClientConnectionHelper.getServerBrand());
			throw new AssertionError("Expected JEI to detect a server with the client's mod loader, got: " + serverBrand);
		}
	}

	private static void assertHasVanillaRecipes(RecipeMap recipeMap, String message) {
		if (recipeMap.values().isEmpty()) {
			throw new AssertionError(message);
		}
		if (recipeMap.byKey(CRAFTING_TABLE_RECIPE_KEY) == null) {
			throw new AssertionError(message);
		}
	}

	private static void assertJeiTexturesLoaded(ClientGameTestContext context) {
		String error = context.computeOnClient(client -> {
			var atlas = client.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
			Identifier slotId = Identifier.fromNamespaceAndPath("jei", "slot");
			if (atlas.getSprite(slotId) != atlas.missingSprite()) {
				return null;
			}

			int resourceCount = client.getResourceManager()
				.listResources("textures/gui/sprites", id -> id.getPath().endsWith(".png"))
				.size();
			return "Expected the JEI slot texture to be stitched; found " + resourceCount + " source textures.";
		});
		if (error != null) {
			throw new AssertionError(error);
		}
	}
}
