package mezz.jei.api.registration;

import com.mojang.serialization.Codec;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.helpers.IColorHelper;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.ISubtypeManager;
import mezz.jei.api.runtime.IIngredientManager;
import net.minecraft.util.context.ContextMap;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collection;

/**
 * Allows registration of new types of ingredients, beyond the basic ItemStack and FluidStack.
 * After every mod has registered its ingredients, the {@link IIngredientManager} is created from this information.
 *
 * This is given to your {@link IModPlugin#registerIngredients(IModIngredientRegistration)}.
 */
@ApiStatus.NonExtendable
public interface IModIngredientRegistration {
	ISubtypeManager getSubtypeManager();

	/**
	 * Gets an {@link IColorHelper} to help in implementing {@link IIngredientHelper#getColors(Object)} for {@link IIngredientHelper}s that are being registered.
	 *
	 * @since 7.6.3
	 */
	IColorHelper getColorHelper();

	/**
	 * @return the current context for resolving recipe displays.
	 *
	 * @since 30.27.0
	 */
	ContextMap getContextMap();

	/**
	 * Register a new type of ingredient.
	 *
	 * @param ingredientType       The type of the ingredient.
	 * @param allIngredients       The initial ingredients to display. JEI keeps the first valid ingredient for each UID in iteration order.
	 * @param ingredientHelper     The ingredient helper to allows JEI to get information about ingredients for searching and other purposes.
	 * @param ingredientRenderer   The ingredient render to allow JEI to render these ingredients in the ingredient list.
	 *                             This ingredient renderer must be configured to draw in a 16 by 16 pixel space.
	 * @param ingredientCodec      A serializer codec for this type of ingredient, used for saving ingredients to file.
	 *                             The codec should support "normalized" ingredients, so as an optimization the count does not need to be encoded.
	 *
	 * @since 19.9.0
	 */
	<V> void register(
		IIngredientType<V> ingredientType,
		Collection<V> allIngredients,
		IIngredientHelper<V> ingredientHelper,
		IIngredientRenderer<V> ingredientRenderer,
		Codec<V> ingredientCodec
	);

	/**
	 * Registers an ingredient type with a fallback subtype interpreter.
	 * The fallback applies to bases without interpreters registered through
	 * {@link ISubtypeRegistration#registerSubtypeInterpreter}.
	 *
	 * @param ingredientType             the type to register
	 * @param allIngredients             the initial ingredients to display. JEI keeps the first valid ingredient for each UID in iteration order
	 * @param ingredientHelper           the helper for ingredient identity, display information, and search
	 * @param ingredientRenderer         the renderer, configured for a 16 by 16 pixel area
	 * @param ingredientCodec            the codec for saving normalized ingredients
	 * @param fallbackSubtypeInterpreter supplies subtype data for the requested context
	 * @throws IllegalArgumentException if the type is already registered or the renderer is the wrong size
	 * @throws NullPointerException if an argument or an initial ingredient is null
	 *
	 * @since 31.25.0
	 */
	<V> void register(
		IIngredientTypeWithSubtypes<?, V> ingredientType,
		Collection<V> allIngredients,
		IIngredientHelper<V> ingredientHelper,
		IIngredientRenderer<V> ingredientRenderer,
		Codec<V> ingredientCodec,
		ISubtypeInterpreter<V> fallbackSubtypeInterpreter
	);
}
