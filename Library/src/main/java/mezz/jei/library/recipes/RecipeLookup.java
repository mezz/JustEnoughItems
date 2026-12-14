package mezz.jei.library.recipes;

import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeLookup;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.recipes.IRecipeLookupInternal;
import mezz.jei.library.focus.FocusGroup;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public class RecipeLookup<R> implements IRecipeLookupInternal<R> {
	private final IRecipeType<R> recipeType;
	private final RecipeManagerInternal recipeManager;
	private final IIngredientManager ingredientManager;

	private boolean includeHidden = false;
	private IFocusGroup focusGroup = FocusGroup.EMPTY;

	public RecipeLookup(IRecipeType<R> recipeType, RecipeManagerInternal recipeManager, IIngredientManager ingredientManager) {
		this.recipeType = recipeType;
		this.recipeManager = recipeManager;
		this.ingredientManager = ingredientManager;
	}

	@Override
	public IRecipeLookup<R> limitFocus(Collection<? extends IFocus<?>> focuses) {
		this.focusGroup = FocusGroup.create(focuses, ingredientManager);
		return this;
	}

	@Override
	public IRecipeLookup<R> includeHidden() {
		this.includeHidden = true;
		return this;
	}

	@Override
	public Stream<R> get() {
		return recipeManager.getRecipesStream(recipeType, focusGroup, includeHidden);
	}

	@Override
	public Map<R, IFocusGroup> getWithMatchingFocuses() {
		Map<R, IFocusGroup> results = new LinkedHashMap<>();
		List<IFocus<?>> focuses = focusGroup.getAllFocuses();
		if (focuses.size() <= 1) {
			get().forEachOrdered(recipe -> results.put(recipe, focusGroup));
		} else {
			var lookup = recipeManager.getRecipeResults(recipeType, focusGroup, includeHidden);
			Map<R, Set<IFocus<?>>> matches = new LinkedHashMap<>();
			lookup.groups().forEachOrdered(group -> {
				for (R recipe : group.recipes()) {
					// Use identity so equivalent entries in the query can retain separate matches.
					Set<IFocus<?>> recipeFocuses = matches.computeIfAbsent(recipe, key -> Collections.newSetFromMap(new IdentityHashMap<>(2)));
					recipeFocuses.addAll(group.focuses());
				}
			});

			// Build focus groups after collecting all results so recipes include matches from later plugins.
			Map<Set<IFocus<?>>, IFocusGroup> groups = new HashMap<>();
			matches.forEach((recipe, matchingFocuses) -> {
				if (lookup.isVisible().test(recipe)) {
					results.put(recipe, groups.computeIfAbsent(matchingFocuses, this::getMatchingFocusGroup));
				}
			});
		}
		return Collections.unmodifiableMap(results);
	}

	private IFocusGroup getMatchingFocusGroup(Set<IFocus<?>> matchingFocuses) {
		List<IFocus<?>> focuses = focusGroup.getAllFocuses();
		if (matchingFocuses.size() == focuses.size()) {
			return focusGroup;
		}
		List<IFocus<?>> orderedFocuses = focuses.stream()
			.filter(matchingFocuses::contains)
			.toList();
		return FocusGroup.create(orderedFocuses, ingredientManager);
	}
}
