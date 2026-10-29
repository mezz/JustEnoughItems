package mezz.jei.gui.overlay.bookmarks;

import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.input.UserInput;
import mezz.jei.common.util.ImmutablePoint2i;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.common.util.MathUtil;
import mezz.jei.common.util.SafeIngredientUtil;
import mezz.jei.gui.bookmarks.IBookmark;
import mezz.jei.gui.input.IPaged;
import mezz.jei.gui.overlay.bookmarks.PageFlipHover.Direction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec2;

import java.util.List;

public class BookmarkDrag<T> {
	private final BookmarkOverlay bookmarkOverlay;
	private final IIngredientRenderer<T> ingredientRenderer;
	private final ITypedIngredient<T> ingredient;
	private final double mouseStartX;
	private final double mouseStartY;
	private final IBookmark bookmark;
	private final ImmutableRect2i origin;
	private final long dragCanStartTime;
	private final PageFlipHover pageFlipHover = new PageFlipHover(System::currentTimeMillis);
	private final BookmarkDragScroll dragScroll = new BookmarkDragScroll(System::nanoTime);

	public BookmarkDrag(
		BookmarkOverlay bookmarkOverlay,
		IIngredientRenderer<T> ingredientRenderer,
		ITypedIngredient<T> ingredient,
		IBookmark bookmark,
		double mouseX,
		double mouseY,
		ImmutableRect2i origin
	) {
		this.bookmarkOverlay = bookmarkOverlay;
		this.ingredientRenderer = ingredientRenderer;
		this.ingredient = ingredient;
		this.bookmark = bookmark;
		this.origin = origin;
		this.mouseStartX = mouseX;
		this.mouseStartY = mouseY;
		IClientConfig clientConfig = Internal.getClientConfigs().getClientConfig();
		this.dragCanStartTime = System.currentTimeMillis() + clientConfig.dragDelayMs().get();
	}

	public static boolean canStart(BookmarkDrag<?> drag, double mouseX, double mouseY) {
		if (System.currentTimeMillis() < drag.dragCanStartTime) {
			return false;
		}
		ImmutableRect2i origin = drag.origin;
		final Vec2 center;
		if (origin.isEmpty()) {
			center = new Vec2((float) drag.mouseStartX, (float) drag.mouseStartY);
		} else {
			if (origin.contains(mouseX, mouseY)) {
				return false;
			}
			center = new Vec2(
				origin.getX() + (origin.getWidth() / 2.0f),
				origin.getY() + (origin.getHeight() / 2.0f)
			);
		}

		double mouseXDist = center.x - mouseX;
		double mouseYDist = center.y - mouseY;
		double mouseDistSq = mouseXDist * mouseXDist + mouseYDist * mouseYDist;
		return mouseDistSq > 64.0;
	}

	public void update(int mouseX, int mouseY) {
		if (bookmark.isVisible() && !canStart(this, mouseX, mouseY)) {
			return;
		}

		bookmark.setVisible(false);
		bookmarkOverlay.getScreenPropertiesUpdater()
			.updateMouseExclusionArea(new ImmutablePoint2i(mouseX, mouseY))
			.update();
		bookmarkOverlay.scrollDuringDrag(dragScroll, mouseX, mouseY);

		Direction hoveredDirection = bookmarkOverlay.getHoveredPageEdge(mouseX, mouseY);
		Direction flipDirection = pageFlipHover.update(hoveredDirection);
		if (flipDirection != null) {
			IPaged pageDelegate = bookmarkOverlay.getPageDelegate();
			switch (flipDirection) {
				case NEXT -> pageDelegate.nextPage();
				case PREVIOUS -> pageDelegate.previousPage();
			}
		}
		bookmarkOverlay.setPageButtonsForcePressed(
			hoveredDirection == Direction.NEXT,
			hoveredDirection == Direction.PREVIOUS
		);
	}

	public boolean isDragging() {
		return !bookmark.isVisible();
	}

	public boolean drawItem(GuiGraphicsExtractor guiGraphics) {
		int mouseX = guiGraphics.mouseX();
		int mouseY = guiGraphics.mouseY();
		if (bookmark.isVisible()) {
			return false;
		}

		SafeIngredientUtil.render(guiGraphics, ingredientRenderer, ingredient, mouseX - 8, mouseY - 8, IIngredientRenderContext.INGREDIENT);
		return true;
	}

	public void complete(UserInput input) {
		if (bookmark.isVisible()) {
			return;
		}

		List<BookmarkDragTarget> targets = bookmarkOverlay.createBookmarkDragTargets(bookmark);
		for (BookmarkDragTarget target : targets) {
			ImmutableRect2i area = target.area();
			if (MathUtil.contains(area, input.getMouseX(), input.getMouseY())) {
				bookmarkOverlay.moveBookmark(bookmark, target.index());
				break;
			}
		}
		stop();
	}

	public void stop() {
		bookmarkOverlay.setPageButtonsForcePressed(false, false);
		bookmark.setVisible(true);
		bookmarkOverlay.getScreenPropertiesUpdater()
			.updateMouseExclusionArea(null)
			.update();
	}
}
