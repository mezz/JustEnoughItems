package mezz.jei.api.ingredients.subtypes;

import mezz.jei.api.registration.ISubtypeRegistration;
import org.jspecify.annotations.Nullable;

/**
 * A subtype interpreter tells JEI how to create unique ids for ingredients.
 *
 * Register an interpreter with {@link ISubtypeRegistration} to contribute data to an ingredient's subtype.
 * For example, a firework rocket can contribute its flight data when JEI compares ingredients in recipes.
 *
 * @since 19.9.0
 */
@FunctionalInterface
public interface ISubtypeInterpreter<T> {
	/**
	 * Gets the data this interpreter contributes to the ingredient's subtype.
	 *
	 * The returned value must implement {@link Object#equals} and {@link Object#hashCode}
	 * for use as map keys and for comparisons with other objects. The returned value must remain stable
	 * if the ingredient is later mutated.
	 *
	 * @param ingredient the ingredient to interpret
	 * @param context the context in which JEI compares the ingredient
	 * @return the subtype contribution, or null to omit it in the requested context
	 *
	 * @since 19.9.0
	 */
	@Nullable
	Object getSubtypeData(T ingredient, UidContext context);
}
