package mezz.jei.gui.recipes;

import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.Internal;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IClientConfigs;
import mezz.jei.common.config.RecipeSorterStage;
import mezz.jei.common.config.RecipeGuiNavigationMode;
import mezz.jei.common.recipes.IRecipeVisibility;
import mezz.jei.common.transfer.RecipeTransferService;
import mezz.jei.common.util.ImmutableSize2i;
import mezz.jei.gui.bookmarks.BookmarkList;
import mezz.jei.gui.bookmarks.IngredientBookmark;
import mezz.jei.gui.bookmarks.BookmarkFactory;
import mezz.jei.gui.bookmarks.RecipeBookmark;
import mezz.jei.gui.overlay.bookmarks.history.LookupHistory;
import mezz.jei.gui.recipes.layouts.IRecipeLayoutList;
import mezz.jei.gui.recipes.lookups.IFocusedRecipes;
import mezz.jei.gui.recipes.lookups.ILookupState;
import mezz.jei.gui.recipes.lookups.IngredientLookupState;
import mezz.jei.gui.recipes.lookups.SingleCategoryLookupState;
import mezz.jei.gui.recipes.lookups.StaticFocusedRecipes;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

public class RecipeGuiLogic implements IRecipeGuiLogic {
	private final IRecipeManager recipeManager;
	private final IIngredientManager ingredientManager;
	private final RecipeTransferService recipeTransferService;
	private final IRecipeLogicStateListener stateListener;

	private boolean initialState = true;
	private ILookupState state;
	private boolean scrolling;
	private RecipeGuiGrid recipeGuiGrid = new RecipeGuiGrid(1, 1);
	private final NavigationHistory<ILookupState> stateHistory = new NavigationHistory<>();
	private final LookupHistory lookupHistory;
	private final IFocusFactory focusFactory;
	private final BookmarkFactory bookmarkFactory;
	private @Nullable IRecipeCategory<?> cachedRecipeCategory;
	private @Nullable IRecipeLayoutList cachedRecipeLayoutsWithButtons;
	private int cachedContainerId = -1;
	private Set<RecipeSorterStage> cachedSorterStages = Set.of();

	public RecipeGuiLogic(
		IRecipeManager recipeManager,
		IIngredientManager ingredientManager,
		LookupHistory lookupHistory,
		RecipeTransferService recipeTransferService,
		IRecipeLogicStateListener stateListener,
		IFocusFactory focusFactory,
		BookmarkFactory bookmarkFactory
	) {
		this.recipeManager = recipeManager;
		this.ingredientManager = ingredientManager;
		this.lookupHistory = lookupHistory;
		this.recipeTransferService = recipeTransferService;
		this.stateListener = stateListener;
		List<IRecipeCategory<?>> recipeCategories = recipeManager.createRecipeCategoryLookup()
			.get()
			.toList();
		this.state = IngredientLookupState.create(
			recipeManager,
			focusFactory.getEmptyFocusGroup(),
			recipeCategories,
			recipeTransferService
		);
		this.focusFactory = focusFactory;
		this.bookmarkFactory = bookmarkFactory;
	}

	@Override
	public void tick() {
		if (cachedRecipeLayoutsWithButtons != null) {
			cachedRecipeLayoutsWithButtons.tick();
		}
	}

	@Override
	public boolean showFocus(IFocusGroup focuses) {
		List<IFocus<?>> allFocuses = focuses.getAllFocuses();
		List<IRecipeCategory<?>> recipeCategories = recipeManager.createRecipeCategoryLookup()
			.limitFocus(allFocuses)
			.get()
			.toList();
		ILookupState state = IngredientLookupState.create(
			recipeManager,
			focuses,
			recipeCategories,
			recipeTransferService
		);

		for (IFocus<?> focus : allFocuses) {
			IngredientBookmark<?> ingredientBookmark = bookmarkFactory.create(focus.getTypedValue());
			this.lookupHistory.add(ingredientBookmark);
		}

		return setState(state, true);
	}

	@Override
	public boolean showRecipes(StaticFocusedRecipes<?> focusedRecipes) {
		focusedRecipes = filterVisibleRecipes(focusedRecipes);
		if (focusedRecipes.getRecipes().isEmpty()) {
			return false;
		}
		var recipeBookmark = createRecipeBookmark(recipeManager, ingredientManager, recipeTransferService, focusedRecipes);
		if (recipeBookmark != null) {
			this.lookupHistory.add(recipeBookmark);
		} else {
			for (IFocus<?> focus : focusedRecipes.displayFocuses().getAllFocuses()) {
				IngredientBookmark<?> ingredientBookmark = bookmarkFactory.create(focus.getTypedValue());
				this.lookupHistory.add(ingredientBookmark);
			}
		}
		ILookupState state = new SingleCategoryLookupState(focusedRecipes);
		return setState(state, true);
	}

	private <T> StaticFocusedRecipes<T> filterVisibleRecipes(StaticFocusedRecipes<T> focusedRecipes) {
		if (!(recipeManager instanceof IRecipeVisibility recipeVisibility)) {
			return focusedRecipes;
		}
		IRecipeCategory<T> recipeCategory = focusedRecipes.getRecipeCategory();
		var visibleRecipes = focusedRecipes.getRecipes().stream()
			.filter(focusedRecipe -> recipeVisibility.isRecipeVisible(recipeCategory, focusedRecipe.recipe(), focusedRecipe.focuses()))
			.toList();
		return new StaticFocusedRecipes<>(recipeCategory, visibleRecipes, focusedRecipes.displayFocuses());
	}

	private static <T> @Nullable RecipeBookmark<T, ?> createRecipeBookmark(
		IRecipeManager recipeManager,
		IIngredientManager ingredientManager,
		RecipeTransferService recipeTransferService,
		IFocusedRecipes<T> focusedRecipes
	) {
		IRecipeCategory<T> recipeCategory = focusedRecipes.getRecipeCategory();
		var recipes = focusedRecipes.getRecipes();
		if (recipes.size() != 1) {
			return null;
		}
		var focusedRecipe = recipes.getFirst();
		return recipeManager.createRecipeLayoutDrawable(recipeCategory, focusedRecipe.recipe(), focusedRecipe.focuses())
			.map(drawable -> RecipeBookmark.create(drawable, ingredientManager, recipeTransferService))
			.orElse(null);
	}

	@Override
	public boolean back() {
		return stateHistory.goBack(state)
			.map(previousState -> setState(previousState, false))
			.orElse(false);
	}

	@Override
	public boolean forward() {
		return stateHistory.goForward(state)
			.map(nextState -> setState(nextState, false))
			.orElse(false);
	}

	@Override
	public void clearHistory() {
		stateHistory.clear();
	}

	private boolean setState(ILookupState state, boolean saveHistory) {
		List<IRecipeCategory<?>> recipeCategories = state.getRecipeCategories();
		if (recipeCategories.isEmpty()) {
			return false;
		}

		if (saveHistory && !initialState) {
			stateHistory.record(this.state);
		}
		this.state = state;
		this.initialState = false;
		this.cachedRecipeCategory = null;
		this.cachedRecipeLayoutsWithButtons = null;
		this.cachedContainerId = -1;
		stateListener.onStateChange();
		return true;
	}

	@Override
	public boolean showAllRecipes() {
		IRecipeCategory<?> recipeCategory = getSelectedRecipeCategory();

		List<IRecipeCategory<?>> recipeCategories = recipeManager.createRecipeCategoryLookup()
			.get()
			.toList();
		final ILookupState state = IngredientLookupState.create(
			recipeManager,
			focusFactory.getEmptyFocusGroup(),
			recipeCategories,
			recipeTransferService
		);
		state.moveToRecipeCategory(recipeCategory);
		setState(state, true);

		return true;
	}

	@Override
	public boolean showCategories(List<IRecipeType<?>> recipeTypes) {
		List<IRecipeCategory<?>> recipeCategories = recipeManager.createRecipeCategoryLookup()
			.limitTypes(recipeTypes)
			.get()
			.toList();

		final ILookupState state = IngredientLookupState.create(
			recipeManager,
			focusFactory.getEmptyFocusGroup(),
			recipeCategories,
			recipeTransferService
		);
		if (state.getRecipeCategories().isEmpty()) {
			return false;
		}

		setState(state, true);

		return true;
	}

	@Override
	public Stream<Consumer<IIngredientAcceptor<?>>> getCraftingStations() {
		IRecipeCategory<?> category = getSelectedRecipeCategory();
		IRecipeType<?> recipeType = category.getRecipeType();
		return recipeManager.createCraftingStationLookup(recipeType)
			.getGroups();
	}

	@Override
	public IRecipeCategory<?> getSelectedRecipeCategory() {
		return state.getFocusedRecipes().getRecipeCategory();
	}

	@Override
	@Unmodifiable
	public List<IRecipeCategory<?>> getRecipeCategories() {
		return state.getRecipeCategories();
	}

	@Override
	public List<IRecipeLayoutWithButtons<?>> getVisibleRecipeLayoutsWithButtons(
		ImmutableSize2i availableSize,
		@Nullable AbstractContainerMenu container,
		BookmarkList bookmarkList,
		RecipesGui recipesGui
	) {
		IRecipeCategory<?> recipeCategory = getSelectedRecipeCategory();

		IClientConfigs jeiClientConfigs = Internal.getClientConfigs();
		IClientConfig clientConfig = jeiClientConfigs.getClientConfig();
		Set<RecipeSorterStage> recipeSorterStages = RecipeSorterStage.getEnabled(clientConfig);

		int containerId = -1;
		if (container != null) {
			containerId = container.containerId;
		}
		if (!recipeSorterStages.equals(cachedSorterStages) ||
			this.cachedRecipeLayoutsWithButtons == null ||
			this.cachedRecipeCategory != recipeCategory ||
			this.cachedContainerId != containerId
		) {
			IFocusedRecipes<?> focusedRecipes = this.state.getFocusedRecipes();

			this.cachedRecipeLayoutsWithButtons = IRecipeLayoutList.create(
				recipeSorterStages,
				container,
				focusedRecipes,
				bookmarkList,
				recipeManager,
				recipeTransferService,
				recipesGui
			);
			this.cachedRecipeCategory = recipeCategory;
			this.cachedSorterStages = Set.copyOf(recipeSorterStages);
			this.cachedContainerId = containerId;
		}

		ImmutableSize2i recipeSizeWithButtons = this.cachedRecipeLayoutsWithButtons.findFirst()
			.map(layout -> new ImmutableSize2i(layout.totalWidth(), layout.getRecipeLayout().getRectWithBorder().getHeight()))
			.orElseGet(() -> new ImmutableSize2i(recipeCategory.getWidth(), recipeCategory.getHeight()));

		this.recipeGuiGrid = RecipeGuiGrid.calculate(availableSize, recipeSizeWithButtons, clientConfig.maxRecipeGuiColumns().get());
		this.state.setRecipesPerPage(recipeGuiGrid.recipesPerPage());

		boolean scrolling = isScrolling();
		RecipeGuiScrollState scrollState = getScrollState();
		scrollState.update(recipeGuiGrid.columns(), recipeSizeWithButtons.height(), cachedRecipeLayoutsWithButtons.size(), availableSize.height());
		if (this.scrolling != scrolling) {
			if (scrolling) {
				int pageStart = state.getRecipeIndex() - state.getRecipeIndex() % state.getRecipesPerPage();
				scrollState.scrollToRecipe(pageStart);
			} else {
				state.setRecipeIndex(scrollState.getFirstRecipeIndex());
			}
			this.scrolling = scrolling;
		}
		if (scrolling) {
			return this.cachedRecipeLayoutsWithButtons.subList(scrollState.getFirstRecipeIndex(), scrollState.getEndRecipeIndex());
		}
		return this.state.getVisible(this.cachedRecipeLayoutsWithButtons);
	}

	@Override
	public boolean isScrolling() {
		return Internal.getClientConfigs().getClientConfig().recipeGuiNavigationMode().get() == RecipeGuiNavigationMode.SCROLLING;
	}

	@Override
	public RecipeGuiScrollState getScrollState() {
		return state.getScrollState();
	}

	@Override
	public boolean scrollRecipes(double pixels) {
		if (getScrollState().scroll(pixels)) {
			stateListener.onStateChange();
			return true;
		}
		return false;
	}

	@Override
	public int getVisibleScrollAmount() {
		return getScrollState().getVisibleHeight();
	}

	@Override
	public int getHiddenScrollAmount() {
		return getScrollState().getMaxScroll();
	}

	@Override
	public float getScrollOffsetY() {
		return getScrollState().getScrollOffset();
	}

	@Override
	public void setScrollOffsetY(float scrollOffsetY) {
		if (getScrollState().setScrollOffset(scrollOffsetY)) {
			stateListener.onStateChange();
		}
	}

	@Override
	public RecipeGuiGrid getRecipeGuiGrid() {
		return recipeGuiGrid;
	}

	@Override
	public boolean nextRecipeCategory() {
		if (state.nextRecipeCategory()) {
			stateListener.onStateChange();
			return true;
		}
		return false;
	}

	@Override
	public void setRecipeCategory(IRecipeCategory<?> category) {
		if (state.moveToRecipeCategory(category)) {
			stateListener.onStateChange();
		}
	}

	@Override
	public boolean hasMultiplePages() {
		List<?> recipes = state.getFocusedRecipes().getRecipes();
		return recipes.size() > state.getRecipesPerPage();
	}

	@Override
	public boolean previousRecipeCategory() {
		if (state.previousRecipeCategory()) {
			stateListener.onStateChange();
			return true;
		}
		return false;
	}

	@Override
	public void goToFirstPage() {
		state.goToFirstPage();
		stateListener.onStateChange();
	}

	@Override
	public boolean nextPage() {
		if (isScrolling()) {
			return scrollRecipes(getScrollState().getVisibleHeight());
		}
		if (state.nextPage()) {
			stateListener.onStateChange();
			return true;
		}
		return false;
	}

	@Override
	public boolean previousPage() {
		if (isScrolling()) {
			return scrollRecipes(-getScrollState().getVisibleHeight());
		}
		if (state.previousPage()) {
			stateListener.onStateChange();
			return true;
		}
		return false;
	}

	@Override
	public String getPageString() {
		return (getPageIndex() + 1) + "/" + getPageCount();
	}

	@Override
	public int getPageIndex() {
		int firstRecipeIndex;
		if (scrolling) {
			firstRecipeIndex = state.getScrollState().getFirstRecipeIndex();
		} else {
			firstRecipeIndex = state.getRecipeIndex();
		}
		return firstRecipeIndex / state.getRecipesPerPage();
	}

	@Override
	public int getPageCount() {
		return state.pageCount();
	}

	@Override
	public List<IFocus<?>> getFocuses() {
		return List.copyOf(state.getFocuses().getAllFocuses());
	}

	@Override
	public boolean hasMultipleCategories() {
		return state.getRecipeCategories().size() > 1;
	}

	@Override
	public boolean hasAllCategories() {
		long categoryCount = recipeManager.createRecipeCategoryLookup()
			.get()
			.count();

		return state.getRecipeCategories().size() == categoryCount;
	}

}
