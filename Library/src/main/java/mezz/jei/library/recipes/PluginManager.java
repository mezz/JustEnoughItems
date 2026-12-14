package mezz.jei.library.recipes;

import com.google.common.base.Stopwatch;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.advanced.IRecipeManagerPlugin;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.common.util.TimeUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class PluginManager {
	private static final Logger LOGGER = LogManager.getLogger();

	private List<IRecipeManagerPlugin> plugins = new ArrayList<>();

	public PluginManager(IRecipeManagerPlugin internalRecipeManagerPlugin) {
		this.plugins.add(internalRecipeManagerPlugin);
	}

	record RecipeGroup<T>(List<IFocus<?>> focuses, List<T> recipes) {}

	<T> Stream<RecipeGroup<T>> getRecipeGroups(IRecipeType<T> recipeType, IFocusGroup focusGroup) {
		List<IFocus<?>> focuses = focusGroup.getAllFocuses();
		if (focuses.isEmpty()) {
			return plugins.stream().map(plugin -> new RecipeGroup<>(List.of(), getRecipes(plugin, recipeType)));
		}
		return plugins.stream().flatMap(plugin -> focuses.stream()
			.map(focus -> new RecipeGroup<>(List.of(focus), getRecipes(plugin, recipeType, focus))));
	}

	public Stream<IRecipeType<?>> getRecipeTypes(IFocusGroup focusGroup) {
		return this.plugins.stream()
			.flatMap(p -> getPluginRecipeTypeStream(p, focusGroup))
			.distinct();
	}

	private Stream<IRecipeType<?>> getPluginRecipeTypeStream(IRecipeManagerPlugin plugin, IFocusGroup focuses) {
		List<IFocus<?>> allFocuses = focuses.getAllFocuses();
		return allFocuses.stream()
			.flatMap(focus -> getRecipeTypes(plugin, focus));
	}

	private Stream<IRecipeType<?>> getRecipeTypes(IRecipeManagerPlugin plugin, IFocus<?> focus) {
		return safeCallPlugin(plugin, () -> plugin.getRecipeTypes(focus)).stream();
	}

	private <T> List<T> getRecipes(IRecipeManagerPlugin plugin, IRecipeType<T> recipeType) {
		return safeCallPlugin(plugin, () -> plugin.getRecipes(recipeType));
	}

	private <T> List<T> getRecipes(IRecipeManagerPlugin plugin, IRecipeType<T> recipeType, IFocus<?> focus) {
		return safeCallPlugin(plugin, () -> plugin.getRecipes(recipeType, focus));
	}

	private <T> List<T> safeCallPlugin(IRecipeManagerPlugin plugin, Supplier<@Nullable List<T>> lookup) {
		Stopwatch stopwatch = Stopwatch.createStarted();
		try {
			List<T> result = lookup.get();
			stopwatch.stop();
			if (stopwatch.elapsed(TimeUnit.MILLISECONDS) > 10) {
				LOGGER.warn("Recipe registry plugin is slow, took {}. {}", TimeUtil.toHumanString(stopwatch.elapsed()), plugin.getClass());
			}
			if (result != null) {
				return result;
			}
			LOGGER.error("Recipe registry plugin returned null, it is being disabled: {}", plugin.getClass());
		} catch (RuntimeException | LinkageError e) {
			LOGGER.error("Recipe registry plugin crashed, it is being disabled: {}", plugin.getClass(), e);
		}
		// Copy the list so removing the failed plugin leaves active iterators valid.
		var remainingPlugins = new ArrayList<>(this.plugins);
		remainingPlugins.remove(plugin);
		this.plugins = remainingPlugins;
		return List.of();
	}

	public void addAll(List<IRecipeManagerPlugin> plugins) {
		this.plugins.addAll(plugins);
	}
}
