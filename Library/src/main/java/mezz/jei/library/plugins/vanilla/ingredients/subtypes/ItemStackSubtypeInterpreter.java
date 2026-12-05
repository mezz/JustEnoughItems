package mezz.jei.library.plugins.vanilla.ingredients.subtypes;

import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class ItemStackSubtypeInterpreter implements ISubtypeInterpreter<ItemStack> {
	private static final Logger LOGGER = LogManager.getLogger();

	private final Set<DataComponentType<?>> ignoredComponents;

	public ItemStackSubtypeInterpreter(Collection<DataComponentType<?>> ignoredComponents) {
		this.ignoredComponents = Set.copyOf(ignoredComponents);
	}

	public static ItemStackSubtypeInterpreter fromIgnoredComponentIds(List<String> ignoredComponentIds) {
		List<DataComponentType<?>> ignoredComponents = new ArrayList<>(ignoredComponentIds.size());
		for (String ignoredComponentId : ignoredComponentIds) {
			Identifier id = Identifier.tryParse(ignoredComponentId);
			if (id == null) {
				LOGGER.warn("Invalid data component ID '{}' in ignoredIngredientComponents", ignoredComponentId);
				continue;
			}
			DataComponentType<?> componentType = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
			if (componentType == null) {
				LOGGER.warn("Unknown data component '{}' in ignoredIngredientComponents", ignoredComponentId);
				continue;
			}
			ignoredComponents.add(componentType);
		}
		return new ItemStackSubtypeInterpreter(ignoredComponents);
	}

	@Override
	public @Nullable Object getSubtypeData(ItemStack ingredient, UidContext context) {
		if (context != UidContext.Ingredient || ingredient.isEmpty()) {
			return null;
		}

		DataComponentMap defaults = ingredient.getItem().components();
		DataComponentPatch subtypeData;
		if (ingredient.getPrototype() == defaults) {
			subtypeData = ingredient.getComponentsPatch().forget(ignoredComponents::contains);
		} else {
			// Compare against the item's defaults so a holder-specific default and an equivalent patch share a key.
			subtypeData = getPatchFromDefaults(ingredient.getComponents(), defaults);
		}
		if (subtypeData.isEmpty()) {
			return null;
		}
		return subtypeData;
	}

	private DataComponentPatch getPatchFromDefaults(DataComponentMap components, DataComponentMap defaults) {
		DataComponentPatch.Builder patch = DataComponentPatch.builder();
		for (TypedDataComponent<?> component : components) {
			DataComponentType<?> type = component.type();
			if (!ignoredComponents.contains(type) && !Objects.equals(component.value(), defaults.get(type))) {
				patch.set(component);
			}
		}
		for (DataComponentType<?> type : defaults.keySet()) {
			if (!ignoredComponents.contains(type) && components.get(type) == null) {
				patch.remove(type);
			}
		}
		return patch.build();
	}
}
