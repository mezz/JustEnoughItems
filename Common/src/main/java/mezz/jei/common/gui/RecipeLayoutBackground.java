package mezz.jei.common.gui;

import mezz.jei.api.gui.drawable.IScalableDrawable;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.common.Internal;
import mezz.jei.common.gui.elements.DrawableBlank;

public record RecipeLayoutBackground(IScalableDrawable drawable, int borderPadding) {
	private static final RecipeLayoutBackground NO_BACKGROUND = new RecipeLayoutBackground(DrawableBlank.EMPTY, 0);

	public enum Style {
		RECIPE_SCREEN,
		BOOKMARK_PREVIEW,
		NONE;

		public RecipeLayoutBackground forCategory(IRecipeCategory<?> recipeCategory) {
			if (recipeCategory.needsRecipeBorder()) {
				return create();
			}
			return NONE.create();
		}

		public RecipeLayoutBackground create() {
			return switch (this) {
				case RECIPE_SCREEN -> bordered(Internal.getTextures().getRecipeBackground());
				case BOOKMARK_PREVIEW -> bordered(Internal.getTextures().getRecipePreviewBackground());
				case NONE -> NO_BACKGROUND;
			};
		}

		private static RecipeLayoutBackground bordered(IScalableDrawable drawable) {
			return new RecipeLayoutBackground(drawable, 4);
		}
	}
}
