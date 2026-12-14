package mezz.jei.gui.recipes.lookups;

import mezz.jei.api.recipe.IFocusGroup;

public record RecipeWithFocuses<T>(T recipe, IFocusGroup focuses) {}
