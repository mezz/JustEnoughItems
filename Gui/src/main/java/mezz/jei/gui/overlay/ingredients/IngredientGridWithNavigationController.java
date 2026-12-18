package mezz.jei.gui.overlay.ingredients;

import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IRecipesGui;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientToggleState;
import mezz.jei.common.config.IIngredientGridConfig;
import mezz.jei.common.ingredients.TypedIngredientUtil;
import mezz.jei.common.input.IInputTarget;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.input.IMouseOverable;
import mezz.jei.common.input.UserInput;
import mezz.jei.common.input.interaction.IInputInteraction;
import mezz.jei.common.input.interaction.InputAction;
import mezz.jei.gui.elements.IScrollbarController;
import mezz.jei.gui.ghost.GhostIngredientQuickMoveManager;
import mezz.jei.gui.input.DelegatingClickableIngredientInternal;
import mezz.jei.gui.input.IClickableIngredientInternal;
import mezz.jei.gui.input.IPaged;
import mezz.jei.gui.input.InputCommands;
import mezz.jei.gui.overlay.elements.IElement;
import mezz.jei.gui.recipes.RecipesGui;
import mezz.jei.gui.util.CommandUtil;
import mezz.jei.gui.util.FocusUtil;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

public class IngredientGridWithNavigationController implements IPaged, IInputTarget, IScrollbarController {
	private final IngredientGridPageState pageState = new IngredientGridPageState();
	private final IngredientGridScrollController scrollController;
	private boolean wasSinglePage;
	private final IIngredientGridSource ingredientSource;
	private final IIngredientGrid ingredientGrid;
	private final IIngredientGridConfig gridConfig;
	private final IClientToggleState toggleState;
	private final IClientConfig clientConfig;
	private final IMouseOverable mouseOverable;
	private final CommandUtil commandUtil;
	private final IIngredientManager ingredientManager;
	private final GhostIngredientQuickMoveManager ghostIngredientQuickMoveManager;
	private Runnable onLayoutChanged = () -> {};

	public IngredientGridWithNavigationController(
		IIngredientGridSource ingredientSource,
		IIngredientGrid ingredientGrid,
		IIngredientGridConfig gridConfig,
		IClientToggleState toggleState,
		IClientConfig clientConfig,
		CommandUtil commandUtil,
		IIngredientManager ingredientManager,
		IMouseOverable mouseOverable,
		GhostIngredientQuickMoveManager ghostIngredientQuickMoveManager
	) {
		this.ingredientSource = ingredientSource;
		this.ingredientGrid = ingredientGrid;
		this.gridConfig = gridConfig;
		this.toggleState = toggleState;
		this.clientConfig = clientConfig;
		this.mouseOverable = mouseOverable;
		this.commandUtil = commandUtil;
		this.ingredientManager = ingredientManager;
		this.ghostIngredientQuickMoveManager = ghostIngredientQuickMoveManager;
		this.scrollController = new IngredientGridScrollController(
			ingredientSource,
			ingredientGrid,
			gridConfig,
			clientConfig
		);
	}

	public void setOnLayoutChanged(Runnable onLayoutChanged) {
		this.onLayoutChanged = onLayoutChanged;
	}

	public void updateLayoutToFirstPage() {
		updateLayoutStartingAt(0);
	}

	public void updateLayoutKeepingPageAnchorVisible(@Nullable IElement<?> pageAnchorElement) {
		boolean singlePage = gridConfig.isSinglePage();
		boolean resetPosition = singlePage || wasSinglePage;
		wasSinglePage = singlePage;
		if (resetPosition) {
			// Keep the newest entries visible and discard the old scroll position when restoring navigation.
			updateLayoutToFirstPage();
			return;
		}
		if (usesScrollbar()) {
			this.scrollController.updateLayoutKeepingScrollAnchorVisible(pageAnchorElement);
		} else {
			List<IElement<?>> ingredientList = ingredientSource.getElements();
			int firstItemIndex = this.pageState.updateKeepingPageAnchorVisible(pageAnchorElement, ingredientList, ingredientGrid.size());
			this.ingredientGrid.set(firstItemIndex, ingredientList);
		}
		this.onLayoutChanged.run();
	}

	public void setPageAnchorElement(IElement<?> pageAnchorElement) {
		if (usesScrollbar()) {
			this.scrollController.setScrollAnchorElement(pageAnchorElement);
		} else {
			this.pageState.setPageAnchorElement(pageAnchorElement);
		}
	}

	/** Includes temporarily hidden elements, such as the bookmark currently being dragged. */
	public List<IElement<?>> getPageElements() {
		List<IElement<?>> elements = this.ingredientSource.getElements();
		int firstIndex;
		if (usesScrollbar()) {
			firstIndex = this.scrollController.getFirstVisibleScrollRow() * this.ingredientGrid.getColumnCount();
		} else {
			firstIndex = this.pageState.getFirstItemIndex();
		}
		firstIndex = Math.min(firstIndex, elements.size());
		int endIndex = Math.min(firstIndex + this.ingredientGrid.size(), elements.size());
		return elements.subList(firstIndex, endIndex);
	}

	@Nullable
	public IElement<?> getPageAnchorElement() {
		if (usesScrollbar()) {
			return this.scrollController.getScrollAnchorElement();
		}
		IElement<?> pageAnchorElement = this.pageState.getPageAnchorElement(ingredientSource.getElements());
		if (pageAnchorElement != null) {
			return pageAnchorElement;
		}
		return this.ingredientGrid.getVisibleElements()
			.findFirst()
			.orElse(null);
	}

	public <T> IClickableIngredientInternal<T> createPageAnchorIngredient(IClickableIngredientInternal<T> delegate) {
		return new PageAnchorClickableIngredient<>(delegate);
	}

	private void updateLayoutStartingAt(int firstItemIndex) {
		if (usesScrollbar()) {
			this.scrollController.updateLayoutStartingAt(firstItemIndex);
		} else {
			List<IElement<?>> ingredientList = ingredientSource.getElements();
			int renderFirstItemIndex = this.pageState.updateForPageNavigation(firstItemIndex, ingredientList.size(), ingredientGrid.size());
			this.ingredientGrid.set(renderFirstItemIndex, ingredientList);
			rememberFirstVisibleElementAsPageAnchor();
		}
		this.onLayoutChanged.run();
	}

	private void rememberFirstVisibleElementAsPageAnchor() {
		Optional<IElement<?>> firstVisibleElement = this.ingredientGrid.getVisibleElements()
			.findFirst();
		if (firstVisibleElement.isPresent()) {
			this.pageState.setPageAnchorElement(firstVisibleElement.get());
			return;
		}
		// the page can render empty while a drag hides its only bookmark
		List<IElement<?>> ingredientList = ingredientSource.getElements();
		int firstItemIndex = this.pageState.getFirstItemIndex();
		if (firstItemIndex < ingredientList.size()) {
			this.pageState.setPageAnchorElement(ingredientList.get(firstItemIndex));
		}
	}

	@Override
	public boolean nextPage() {
		if (usesScrollbar()) {
			return updateLayoutWhenChanged(this.scrollController.scrollByRows(this.scrollController.getVisibleScrollRows()));
		}

		if (getPageCount() <= 1) {
			return false;
		}
		final int itemsCount = ingredientSource.getElements().size();
		if (itemsCount > 0) {
			int nextFirstItemIndex = pageState.getFirstItemIndex() + ingredientGrid.size();
			if (nextFirstItemIndex >= itemsCount) {
				nextFirstItemIndex = 0;
			}
			updateLayoutStartingAt(nextFirstItemIndex);
			return true;
		} else {
			updateLayoutStartingAt(0);
			return false;
		}
	}

	@Override
	public boolean previousPage() {
		if (usesScrollbar()) {
			return updateLayoutWhenChanged(this.scrollController.scrollByRows(-this.scrollController.getVisibleScrollRows()));
		}

		if (getPageCount() <= 1) {
			return false;
		}

		final int itemsPerPage = ingredientGrid.size();
		if (itemsPerPage == 0) {
			updateLayoutStartingAt(0);
			return false;
		}
		final int itemsCount = ingredientSource.getElements().size();

		int pageNum = pageState.getFirstItemIndex() / itemsPerPage;
		if (pageNum == 0) {
			pageNum = itemsCount / itemsPerPage;
		} else {
			pageNum--;
		}

		int previousFirstItemIndex = itemsPerPage * pageNum;
		if (previousFirstItemIndex > 0 && previousFirstItemIndex == itemsCount) {
			pageNum--;
			previousFirstItemIndex = itemsPerPage * pageNum;
		}
		updateLayoutStartingAt(previousFirstItemIndex);
		return true;
	}

	@Override
	public boolean hasNext() {
		if (usesScrollbar()) {
			return this.scrollController.canScroll();
		}
		return getPageCount() > 1;
	}

	@Override
	public boolean hasPrevious() {
		if (usesScrollbar()) {
			return this.scrollController.canScroll();
		}
		return getPageCount() > 1;
	}

	@Override
	public int getPageCount() {
		if (gridConfig.isSinglePage()) {
			return 1;
		}
		if (usesScrollbar()) {
			return this.scrollController.getHiddenScrollRows() + 1;
		}
		return IngredientGridPageState.getPageCount(ingredientSource.getElements().size(), ingredientGrid.size());
	}

	@Override
	public int getPageNumber() {
		if (usesScrollbar()) {
			return this.scrollController.getFirstVisibleScrollRow();
		}
		return IngredientGridPageState.getPageNumberForFirstItemIndex(pageState.getFirstItemIndex(), ingredientGrid.size(), ingredientSource.getElements().size());
	}

	@Override
	public boolean scroll(double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
		if (!mouseOverable.isMouseOver(mouseX, mouseY)) {
			return false;
		}
		if (usesScrollbar()) {
			IngredientGridScrollController.ScrollResult scrollResult = this.scrollController.scrollByMouse(scrollDeltaY);
			updateLayoutWhenChanged(scrollResult.changed());
			if (scrollResult.consumed()) {
				return true;
			}
			return false;
		}
		if (scrollDeltaY < 0) {
			if (nextPage()) {
				return true;
			}
		} else if (scrollDeltaY > 0) {
			if (previousPage()) {
				return true;
			}
		}
		return false;
	}

	@Override
	public Optional<IInputInteraction> beginInput(Screen screen, UserInput input, IInternalKeyMappings keys) {
		return Optional.empty();
	}

	public void registerInputCommands(InputCommands commands, IInternalKeyMappings keys, BooleanSupplier active) {
		commands.add("Next Page", keys.getNextPage(), active, this::nextPage);
		commands.add("Previous Page", keys.getPreviousPage(), active, this::previousPage);
		commands.add(InputCommands.Scope.HOVERED, "Quick move", input -> active.getAsBoolean() && input.is(keys.getQuickMove()),
			(screen, input) -> ghostIngredientQuickMoveManager.prepareQuickMove(screen, input).map(action -> action.when(active)));
		commands.add(InputCommands.Scope.HOVERED, "Hotbar assignment", input -> active.getAsBoolean(), this::checkHotbarKeys);
	}

	public boolean usesScrollbar() {
		return this.gridConfig.usesScrollbar();
	}

	public boolean canScroll() {
		return this.scrollController.canScroll();
	}

	@Override
	public int getVisibleScrollAmount() {
		return this.scrollController.getVisibleScrollAmount();
	}

	@Override
	public int getHiddenScrollAmount() {
		return this.scrollController.getHiddenScrollAmount();
	}

	@Override
	public float getScrollOffsetY() {
		return this.scrollController.getScrollOffsetY();
	}

	@Override
	public void setScrollOffsetY(float scrollOffsetY) {
		updateLayoutWhenChanged(this.scrollController.setScrollOffsetY(scrollOffsetY));
	}

	public boolean scrollByPixels(double pixels) {
		return usesScrollbar() && updateLayoutWhenChanged(this.scrollController.scrollByPixels(pixels));
	}

	public boolean scrollByRows(int rows) {
		return usesScrollbar() && updateLayoutWhenChanged(this.scrollController.scrollByRows(rows));
	}

	private boolean updateLayoutWhenChanged(boolean layoutChanged) {
		if (layoutChanged) {
			this.onLayoutChanged.run();
		}
		return layoutChanged;
	}

	/**
	 * Modeled after ContainerScreen#checkHotbarKeys(int)
	 * Sets the stack in a hotbar slot to the one that's hovered over.
	 */
	private Optional<IInputInteraction> checkHotbarKeys(Screen screen, UserInput input) {
		if (!clientConfig.cheatToHotbarUsingHotkeysEnabled().get() ||
			!this.toggleState.isCheatItemsEnabled() ||
			screen instanceof RecipesGui
		) {
			return Optional.empty();
		}

		final double mouseX = input.getMouseX();
		final double mouseY = input.getMouseY();
		if (!this.mouseOverable.isMouseOver(mouseX, mouseY)) {
			return Optional.empty();
		}

		Minecraft minecraft = Minecraft.getInstance();
		Options gameSettings = minecraft.options;
		int hotbarSlot = getHotbarSlotForInput(input, gameSettings);
		if (hotbarSlot < 0) {
			return Optional.empty();
		}

		for (IClickableIngredientInternal<?> clicked : this.ingredientGrid.getIngredientUnderMouse(mouseX, mouseY).toList()) {
			if (!clicked.canClickToCheat()) {
				continue;
			}
			ItemStack cheatItemStack = TypedIngredientUtil.getCheatItemStack(ingredientManager, clicked.getTypedIngredient());
			if (!cheatItemStack.isEmpty()) {
				return Optional.of(InputAction.run(() -> commandUtil.setHotbarStack(cheatItemStack, hotbarSlot))
					.within(clicked::isMouseOver)
					.when(clicked.getElement()::isVisible)
					.when(toggleState::isCheatItemsEnabled));
			}
		}
		return Optional.empty();
	}

	private static int getHotbarSlotForInput(UserInput input, Options gameSettings) {
		for (int hotbarSlot = 0; hotbarSlot < gameSettings.keyHotbarSlots.length; ++hotbarSlot) {
			KeyMapping keyHotbarSlot = gameSettings.keyHotbarSlots[hotbarSlot];
			if (input.is(keyHotbarSlot)) {
				return hotbarSlot;
			}
		}
		return -1;
	}

	private class PageAnchorClickableIngredient<T> extends DelegatingClickableIngredientInternal<T> {
		PageAnchorClickableIngredient(IClickableIngredientInternal<T> delegate) {
			super(delegate);
		}

		@Override
		public void show(IRecipesGui recipesGui, FocusUtil focusUtil, List<RecipeIngredientRole> roles) {
			IElement<T> element = getElement();
			if (element.isVisible()) {
				pageState.setPageAnchorElement(element);
				scrollController.setScrollAnchorElement(element);
			}
			super.show(recipesGui, focusUtil, roles);
		}
	}
}
