package mezz.jei.gui.recipes.lookups;

import com.google.common.base.Suppliers;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.common.recipes.IRecipeLookupInternal;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.function.Supplier;

public class FocusedRecipes<T> implements IFocusedRecipes<T> {
	private final IRecipeCategory<T> recipeCategory;
	private final Supplier<List<RecipeWithFocuses<T>>> recipes;

	public static <T> IFocusedRecipes<T> create(IFocusGroup focuses, IRecipeManager recipeManager, IRecipeCategory<T> recipeCategory) {
		return new FocusedRecipes<>(focuses, recipeManager, recipeCategory);
	}

	private FocusedRecipes(IFocusGroup focuses, IRecipeManager recipeManager, IRecipeCategory<T> recipeCategory) {
		this.recipeCategory = recipeCategory;
		this.recipes = Suppliers.memoize(() -> lookupRecipes(focuses, recipeManager, recipeCategory));
	}

	@Override
	public IRecipeCategory<T> getRecipeCategory() {
		return recipeCategory;
	}

	@Override
	@Unmodifiable
	public List<RecipeWithFocuses<T>> getRecipes() {
		return recipes.get();
	}

	private static <T> List<RecipeWithFocuses<T>> lookupRecipes(IFocusGroup focuses, IRecipeManager recipeManager, IRecipeCategory<T> recipeCategory) {
		var allFocuses = focuses.getAllFocuses();
		var lookup = recipeManager.createRecipeLookup(recipeCategory.getRecipeType())
			.limitFocus(allFocuses);
		if (allFocuses.size() <= 1) {
			return lookup.get()
				.map(recipe -> new RecipeWithFocuses<>(recipe, focuses))
				.toList();
		}
		var internalLookup = (IRecipeLookupInternal<T>) lookup;
		return internalLookup.getWithMatchingFocuses().entrySet().stream()
			.map(entry -> new RecipeWithFocuses<>(entry.getKey(), entry.getValue()))
			.toList();
	}
}
