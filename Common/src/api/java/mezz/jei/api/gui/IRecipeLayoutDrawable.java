package mezz.jei.api.gui;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Optional;

/**
 * For addons that want to draw recipe layouts somewhere themselves.
 *
 * Create an instance with {@link IRecipeManager#createRecipeLayoutDrawable(IRecipeCategory, Object, IFocusGroup)}.
 *
 * @since 3.13.2
 */
@ApiStatus.NonExtendable
public interface IRecipeLayoutDrawable<R> {
	/**
	 * Set the position of the recipe layout in screen coordinates.
	 * To help decide on the position, you can get the width and height of this recipe from {@link #getRect()}.
	 *
	 * @since 3.13.2
	 */
	void setPosition(int posX, int posY);

	/**
	 * Draws the recipe without overlays, using the extractor's screen mouse position.
	 *
	 * @since 32.1.0
	 */
	@SuppressWarnings("deprecation")
	default void drawRecipe(GuiGraphicsExtractor guiGraphics) {
		drawRecipe(guiGraphics, guiGraphics.mouseX(), guiGraphics.mouseY());
	}

	/**
	 * Draw the recipe without overlays such as item tool tips.
	 *
	 * @since 3.13.2
	 * @deprecated use {@link #drawRecipe(GuiGraphicsExtractor)}
	 */
	@Deprecated(since = "32.1.0")
	void drawRecipe(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY);

	/**
	 * Draws recipe overlays such as tooltips, using the extractor's screen mouse position.
	 *
	 * @since 32.1.0
	 */
	@SuppressWarnings("deprecation")
	default void drawOverlays(GuiGraphicsExtractor guiGraphics) {
		drawOverlays(guiGraphics, guiGraphics.mouseX(), guiGraphics.mouseY());
	}

	/**
	 * Draw the recipe overlays such as item tool tips.
	 *
	 * @since 4.7.4
	 * @deprecated use {@link #drawOverlays(GuiGraphicsExtractor)}
	 */
	@Deprecated(since = "32.1.0")
	void drawOverlays(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY);

	/**
	 * Adds the tooltip for the given screen position to the builder.
	 * A hovered slot supplies the entire tooltip, even when its tooltip is empty.
	 *
	 * @param tooltip an empty builder, available from {@link mezz.jei.api.helpers.IGuiHelper#createTooltipBuilder()}
	 * @param mouseX the horizontal position in GUI-scaled screen coordinates
	 * @param mouseY the vertical position in GUI-scaled screen coordinates
	 * @since 31.21.0
	 */
	void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY);

	/**
	 * Returns true if the mouse is hovering over the recipe.
	 * Hovered recipes should be drawn after other recipes to have the drawn tooltips overlap other elements properly.
	 *
	 * @since 3.13.2
	 */
	boolean isMouseOver(double mouseX, double mouseY);

	/**
	 * Returns the ItemStack currently under the mouse, if there is one.
	 *
	 * @see #getIngredientUnderMouse(int, int, IIngredientType) to get other types of ingredient.
	 *
	 * @since 11.1.1
	 */
	default Optional<ItemStack> getItemStackUnderMouse(int mouseX, int mouseY) {
		return getIngredientUnderMouse(mouseX, mouseY, VanillaTypes.ITEM_STACK);
	}

	/**
	 * Returns the ingredient currently under the mouse, if there is one.
	 * Can be an ItemStack, FluidStack, or any other ingredient type registered with JEI.
	 *
	 * @since 11.0.0
	 */
	<T> Optional<T> getIngredientUnderMouse(int mouseX, int mouseY, IIngredientType<T> ingredientType);

	/**
	 * Get the recipe slot currently under the mouse, if there is one.
	 *
	 * @return the slot under the mouse, with an offset
	 *
	 * @since 19.6.0
	 */
	Optional<RecipeSlotUnderMouse> getSlotUnderMouse(double mouseX, double mouseY);

	/**
	 * Get position and size for the recipe in absolute screen coordinates.
	 * @since 11.5.0
	 */
	Rect2i getRect();

	/**
	 * Get position and size for the recipe, including the border drawn around it, in absolute screen coordinates.
	 * @since 19.1.1
	 */
	Rect2i getRectWithBorder();

	/**
	 * Get the position of the recipe transfer button area, relative to the recipe layout drawable.
	 * @since 11.5.0
	 */
	default Rect2i getRecipeTransferButtonArea() {
		return getSideButtonArea(0);
	}

	/**
	 * Get the position of the recipe bookmark button area, relative to the recipe layout drawable.
	 * @since 19.1.0
	 */
	default Rect2i getRecipeBookmarkButtonArea() {
		return getSideButtonArea(1);
	}

	/**
	 * Get the position of an extra button area, relative to the recipe layout drawable.
	 * These buttons are used for recipe transfer, bookmarking recipes, etc.
	 * @since 27.1.0
	 */
	Rect2i getSideButtonArea(int buttonIndex);

	/**
	 * Get a view of the recipe slots for this recipe layout.
	 * @since 11.5.0
	 */
	IRecipeSlotsView getRecipeSlotsView();

	/**
	 * Returns the widgets in this recipe layout, in the order they were added.
	 * Widget coordinates are relative to the layout's top-left corner.
	 *
	 * @since 31.21.0
	 */
	@Unmodifiable
	List<IRecipeWidget> getWidgets();

	/**
	 * Get the recipe category that this recipe layout is a part of.
	 * @since 11.5.0
	 */
	IRecipeCategory<R> getRecipeCategory();

	/**
	 * Get the recipe that this recipe layout displays.
	 * @since 11.5.0
	 */
	R getRecipe();

	/**
	 * Returns whether this layout displays JEI's shapeless indicator.
	 * @since 31.21.0
	 */
	boolean isShapeless();

	/**
	 * Return the underlying recipe IDs used for this layout's tooltips and copy-ID shortcut.
	 * JEI resolves and copies these IDs when creating the layout, including
	 * {@link IRecipeCategoryDecorator#decorateSourceRecipeIds(List, Object, IRecipeCategory)} changes.
	 *
	 * @return an unmodifiable list, empty if there is no underlying recipe
	 * @since 31.14.0
	 */
	@Unmodifiable
	List<Identifier> getSourceRecipeIds();

	/**
	 * Get the input handler for this recipe layout.
	 *
	 * @since 19.6.0
	 */
	IJeiInputHandler getInputHandler();

	/**
	 * Update the recipe layout on game tick.
	 *
	 * @since 19.7.0
	 */
	void tick();
}
