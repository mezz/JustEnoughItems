package mezz.jei.library.ingredients.subtypes;

import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

public class SubtypeInterpreters {
	private final Map<IIngredientTypeWithSubtypes<?, ?>, ISubtypeInterpreter<?>> fallbacks = new IdentityHashMap<>();
	private final Map<IIngredientTypeWithSubtypes<?, ?>, Map<Object, BaseInterpreters<?>>> baseInterpreters = new IdentityHashMap<>();

	<I> void addFallback(IIngredientTypeWithSubtypes<?, I> type, ISubtypeInterpreter<I> interpreter) {
		if (fallbacks.putIfAbsent(type, interpreter) != null) {
			throw new IllegalStateException("A fallback subtype interpreter is already registered for " + type.getUid());
		}
	}

	void removeFallback(IIngredientTypeWithSubtypes<?, ?> type) {
		fallbacks.remove(type);
	}

	public <B, I> void addInterpreter(IIngredientTypeWithSubtypes<B, I> type, B base, Identifier pluginUid, ISubtypeInterpreter<I> interpreter) {
		getOrCreateForBase(type, base).interpretersByPlugin.computeIfAbsent(pluginUid, ignored -> new ArrayList<>(1)).add(interpreter);
	}

	private <B, I> BaseInterpreters<I> getOrCreateForBase(IIngredientTypeWithSubtypes<B, I> type, B base) {
		var byBase = baseInterpreters.computeIfAbsent(type, ignored -> new IdentityHashMap<>());
		@SuppressWarnings("unchecked")
		BaseInterpreters<I> interpreters = (BaseInterpreters<I>) byBase.computeIfAbsent(base, ignored -> new BaseInterpreters<>());
		return interpreters;
	}

	@Nullable
	public <B, I> ISubtypeInterpreter<I> get(IIngredientTypeWithSubtypes<B, I> type, I ingredient) {
		B base = type.getBase(ingredient);
		return getFromBase(type, base);
	}

	@Nullable
	public <B, I> ISubtypeInterpreter<I> getFromBase(IIngredientTypeWithSubtypes<B, I> type, B ingredientBase) {
		var byBase = baseInterpreters.getOrDefault(type, Map.of());
		ISubtypeInterpreter<?> interpreter = byBase.get(ingredientBase);
		if (interpreter == null) {
			return getFallback(type);
		}
		@SuppressWarnings("unchecked")
		ISubtypeInterpreter<I> cast = (ISubtypeInterpreter<I>) interpreter;
		return cast;
	}

	private <I> @Nullable ISubtypeInterpreter<I> getFallback(IIngredientTypeWithSubtypes<?, I> type) {
		@SuppressWarnings("unchecked")
		ISubtypeInterpreter<I> interpreter = (ISubtypeInterpreter<I>) fallbacks.get(type);
		return interpreter;
	}

	public <B, T> boolean hasSubtypes(IIngredientTypeWithSubtypes<B, T> type, T ingredient) {
		var byBase = baseInterpreters.get(type);
		if (byBase != null && byBase.containsKey(type.getBase(ingredient))) {
			return true;
		}
		// Check the recipe context so a fallback used for the ingredient list cannot make recipe inputs match every subtype.
		ISubtypeInterpreter<T> fallback = getFallback(type);
		return fallback != null && fallback.getSubtypeData(ingredient, UidContext.Recipe) != null;
	}

	private static final class BaseInterpreters<I> implements ISubtypeInterpreter<I> {
		private final SortedMap<Identifier, List<ISubtypeInterpreter<I>>> interpretersByPlugin = new TreeMap<>();

		@Override
		public @Nullable Object getSubtypeData(I ingredient, UidContext context) {
			if (interpretersByPlugin.size() == 1) {
				List<ISubtypeInterpreter<I>> pluginInterpreters = interpretersByPlugin.sequencedValues().getFirst();
				if (pluginInterpreters.size() == 1) {
					return pluginInterpreters.getFirst().getSubtypeData(ingredient, context);
				}
			}

			List<Contribution> contributions = null;
			for (var entry : interpretersByPlugin.entrySet()) {
				List<ISubtypeInterpreter<I>> pluginInterpreters = entry.getValue();
				for (int i = 0; i < pluginInterpreters.size(); i++) {
					Object data = pluginInterpreters.get(i).getSubtypeData(ingredient, context);
					if (data == null) {
						continue;
					}
					if (contributions == null) {
						contributions = new ArrayList<>(pluginInterpreters.size());
					}
					// Keep the registration position so a null result cannot shift the other contributions.
					contributions.add(new Contribution(entry.getKey(), i, data));
				}
			}
			if (contributions == null) {
				return null;
			}
			return List.copyOf(contributions);
		}
	}

	private record Contribution(Identifier pluginUid, int interpreterIndex, Object data) {
	}
}
