package mezz.jei.api.registration;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.ApiStatus;

/**
 * Tell JEI how to interpret Components and capabilities when comparing and looking up ingredients.
 *
 * If your ingredient has subtypes that depend on Components or capabilities,
 * use this so JEI can tell those subtypes apart.
 */
@ApiStatus.NonExtendable
public interface ISubtypeRegistration {

	/**
	 * Registers an interpreter that contributes subtype data for the given base.
	 * The ingredient type's fallback applies only to bases with no registered interpreters.
	 * Each plugin can register multiple interpreters for the same base.
	 * JEI combines contributions in plugin UID order and preserves each plugin's registration order.
	 * If every registered interpreter returns null in a context, the base has no subtype data in that context.
	 *
	 * @param type        the ingredient type (for example {@link VanillaTypes#ITEM_STACK})
	 * @param base        the base ingredient (for example {@link Items#ENCHANTED_BOOK})
	 * @param interpreter supplies subtype data for the requested context, or null to omit its contribution
	 *
	 * @since 19.9.0
	 */
	<B, I> void registerSubtypeInterpreter(IIngredientTypeWithSubtypes<B, I> type, B base, ISubtypeInterpreter<I> interpreter);

	/**
	 * Registers an interpreter that contributes subtype data for the given item.
	 *
	 * @param item        the item base of the ItemStack (for example {@link Items#ENCHANTED_BOOK})
	 * @param interpreter supplies subtype data for the requested context, or null to omit its contribution
	 *
	 * @see #registerSubtypeInterpreter(IIngredientTypeWithSubtypes, Object, ISubtypeInterpreter)
	 * @since 19.9.0
	 */
	default void registerSubtypeInterpreter(Item item, ISubtypeInterpreter<ItemStack> interpreter) {
		registerSubtypeInterpreter(VanillaTypes.ITEM_STACK, item, interpreter);
	}

	/**
	 * Registers an interpreter that contributes the selected data component values in every context.
	 *
	 * @param item               the item base of the ItemStack that has subtypes (for example, {@link Items#ENCHANTED_BOOK}).
	 *                           All ItemStacks with this base will use the given interpreter.
	 * @param dataComponentTypes the data component types that is used for the ItemStack's subtypes
	 *
	 * @see #registerSubtypeInterpreter(Item, ISubtypeInterpreter)
	 * @since 20.0.0
	 */
	void registerFromDataComponentTypes(Item item, DataComponentType<?>... dataComponentTypes);
}
