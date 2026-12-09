package mezz.jei.api.neoforge;

import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidInstance;

import java.util.Optional;

/**
 * Built-in {@link IIngredientType} for NeoForge Minecraft.
 *
 * @since 17.0.0
 */
public final class NeoForgeTypes {
	/**
	 * @since 17.0.0
	 */
	public static final IIngredientTypeWithSubtypes<Fluid, FluidStack> FLUID_STACK = new IIngredientTypeWithSubtypes<>() {
		@Override
		public String getUid() {
			return "fluid_stack";
		}

		@Override
		public Class<? extends FluidStack> getIngredientClass() {
			return FluidStack.class;
		}

		@Override
		public Optional<FluidStack> getRepresentativeIngredient() {
			return Optional.of(new FluidStack(Fluids.WATER, FluidInstance.BUCKET_VOLUME));
		}

		@Override
		public Class<? extends Fluid> getIngredientBaseClass() {
			return Fluid.class;
		}

		@Override
		public Fluid getBase(FluidStack ingredient) {
			return ingredient.getFluid();
		}

		@Override
		public FluidStack getDefaultIngredient(Fluid base) {
			return new FluidStack(base, FluidInstance.BUCKET_VOLUME);
		}
	};

	private NeoForgeTypes() {}
}
