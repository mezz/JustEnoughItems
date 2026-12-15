package mezz.jei.api.recipe;

import mezz.jei.api.recipe.types.IRecipeType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A recipe query for a single {@link IRecipeType}.
 * Create one with {@link IRecipeManager#createRecipeLookup(IRecipeType)}.
 *
 * @since 9.5.0
 */
@ApiStatus.NonExtendable
public interface IRecipeLookup<R> {
	/**
	 * Limit the results to only recipes matching the given focuses.
	 *
	 * @since 9.5.0
	 */
	IRecipeLookup<R> limitFocus(Collection<? extends IFocus<?>> focuses);

	/**
	 * By default, hidden results are not returned.
	 * Calling this will make this lookup include hidden recipes.
	 *
	 * @since 9.5.0
	 */
	IRecipeLookup<R> includeHidden();

	/**
	 * Get the recipe results for this lookup.
	 *
	 * @since 9.5.0
	 */
	Stream<R> get();

	/**
	 * Finds recipes and the query focuses that matched each one.
	 *
	 * @return an unmodifiable map in the same recipe order as {@link #get()}. Each focus group follows
	 *         the order supplied to {@link #limitFocus(Collection)} and is empty for an unfocused lookup.
	 *
	 * @since 32.5.0
	 */
	@Unmodifiable
	Map<R, IFocusGroup> getWithMatchingFocuses();
}
