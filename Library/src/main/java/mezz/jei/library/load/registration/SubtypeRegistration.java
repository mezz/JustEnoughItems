package mezz.jei.library.load.registration;

import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.common.util.ErrorUtil;
import mezz.jei.library.ingredients.subtypes.SubtypeInterpreters;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class SubtypeRegistration implements ISubtypeRegistration {
	private final SubtypeInterpreters interpreters;
	private final Identifier pluginUid;

	public SubtypeRegistration(SubtypeInterpreters interpreters, Identifier pluginUid) {
		this.interpreters = interpreters;
		this.pluginUid = pluginUid;
	}

	@Override
	public <B, I> void registerSubtypeInterpreter(IIngredientTypeWithSubtypes<B, I> type, B base, ISubtypeInterpreter<I> interpreter) {
		ErrorUtil.checkNotNull(type, "type");
		ErrorUtil.checkNotNull(base, "base");
		ErrorUtil.checkNotNull(interpreter, "interpreter");
		Class<? extends B> ingredientBaseClass = type.getIngredientBaseClass();
		if (!ingredientBaseClass.isInstance(base)) {
			throw new IllegalArgumentException(String.format("base (%s) must be an instance of %s", base.getClass(), ingredientBaseClass));
		}
		interpreters.addInterpreter(type, base, pluginUid, interpreter);
	}

	@Override
	public void registerFromDataComponentTypes(Item item, DataComponentType<?>... dataComponentTypes) {
		List<DataComponentType<?>> types = List.of(dataComponentTypes);
		if (types.size() == 1) {
			DataComponentType<?> type = types.getFirst();
			registerSubtypeInterpreter(item, (stack, context) -> stack.get(type));
		} else if (!types.isEmpty()) {
			registerSubtypeInterpreter(item, (stack, context) -> {
				List<@Nullable Object> values = new ArrayList<>(types.size());
				for (DataComponentType<?> type : types) {
					values.add(stack.get(type));
				}
				return values;
			});
		}
	}
}
