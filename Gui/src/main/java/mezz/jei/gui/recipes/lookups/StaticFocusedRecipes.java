package mezz.jei.gui.recipes.lookups;

import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;

public record StaticFocusedRecipes<T>(
	IRecipeCategory<T> recipeCategory,
	List<RecipeWithFocuses<T>> recipes,
	IFocusGroup displayFocuses
) implements IFocusedRecipes<T> {
	public static <T> StaticFocusedRecipes<T> create(IRecipeCategory<T> recipeCategory, List<T> recipes, IFocusGroup displayFocuses) {
		var recipesWithFocuses = recipes.stream()
			.map(recipe -> new RecipeWithFocuses<>(recipe, displayFocuses))
			.toList();
		return new StaticFocusedRecipes<>(recipeCategory, recipesWithFocuses, displayFocuses);
	}

	@Override
	public IRecipeCategory<T> getRecipeCategory() {
		return recipeCategory;
	}

	@Override
	public @Unmodifiable List<RecipeWithFocuses<T>> getRecipes() {
		return recipes;
	}
}
