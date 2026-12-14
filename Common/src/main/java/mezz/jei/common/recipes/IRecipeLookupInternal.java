package mezz.jei.common.recipes;

import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeLookup;

import java.util.Map;

public interface IRecipeLookupInternal<T> extends IRecipeLookup<T> {
	/**
	 * Returns recipes in lookup order with the query focuses that matched each recipe.
	 */
	Map<T, IFocusGroup> getWithMatchingFocuses();
}
