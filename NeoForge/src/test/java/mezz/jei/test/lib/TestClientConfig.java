package mezz.jei.test.lib;

import net.mezzdev.config.api.value.IConfigValue;
import mezz.jei.common.config.BookmarkAddPosition;
import mezz.jei.common.config.GiveMode;
import mezz.jei.common.config.HistoryDisplayMode;
import mezz.jei.common.config.HistoryDisplaySide;
import mezz.jei.common.config.IClientConfig;
import mezz.jei.common.config.IngredientSortStage;
import mezz.jei.common.config.SearchBarPosition;
import mezz.jei.common.config.RecipeGuiNavigationMode;

import java.util.List;

public class TestClientConfig implements IClientConfig {
	private final IConfigValue<Boolean> overlaysEnabled = value("overlaysEnabled", true);
	private final IConfigValue<SearchBarPosition> searchBarPosition = value("searchBarPosition", SearchBarPosition.STANDARD);
	private final IConfigValue<Integer> maxRecipeGuiHeight = value("maxRecipeGuiHeight", 500);
	private final IConfigValue<Integer> recipeGuiWidth = value("recipeGuiWidth", minRecipeGuiWidth);
	private final IConfigValue<RecipeGuiNavigationMode> recipeGuiNavigationMode = value("navigationMode", RecipeGuiNavigationMode.PAGED);
	private final IConfigValue<Integer> maxRecipeGuiColumns = value("maxRecipeGuiColumns", 2);
	private final IConfigValue<Boolean> toastReflowEnabled = value("toastReflowEnabled", true);
	private final IConfigValue<Boolean> compactInventoryEffects = value("compactInventoryEffects", true);
	private final IConfigValue<Boolean> hideIngredientsWhenNotSearching = value("hideIngredientsWhenNotSearching", false);
	private final IConfigValue<List<String>> ignoredIngredientComponents = value("ignoredIngredientComponents", List.of("minecraft:damage", "minecraft:repair_cost"));
	private final IConfigValue<GiveMode> giveMode = value("giveMode", GiveMode.INVENTORY);
	private final IConfigValue<Boolean> cheatToHotbarUsingHotkeysEnabled = value("cheatToHotbarUsingHotkeysEnabled", false);
	private final IConfigValue<Boolean> showHiddenIngredients = value("showHiddenIngredients", false);
	private final IConfigValue<BookmarkAddPosition> bookmarkAddPosition = value("bookmarkAddPosition", BookmarkAddPosition.END);
	private final IConfigValue<Boolean> bookmarkOutputAsRecipe = value("bookmarkOutputAsRecipe", true);
	private final IConfigValue<Boolean> bookmarkTooltipPreviewEnabled = value("bookmarkTooltipPreviewEnabled", false);
	private final IConfigValue<Boolean> bookmarkTooltipIngredientsEnabled = value("bookmarkTooltipIngredientsEnabled", false);
	private final IConfigValue<Boolean> holdShiftToShowBookmarkTooltipFeaturesEnabled = value("holdShiftToShowBookmarkTooltipFeaturesEnabled", true);
	private final IConfigValue<Boolean> dragToRearrangeBookmarksEnabled = value("dragToRearrangeBookmarksEnabled", false);
	private final IConfigValue<Boolean> lookupHistoryEnabled = value("lookupHistoryEnabled", false);
	private final IConfigValue<HistoryDisplayMode> lookupHistoryDisplayMode = value("lookupHistoryDisplayMode", HistoryDisplayMode.FULL_HISTORY);
	private final IConfigValue<Integer> maxLookupHistoryRows = value("maxLookupHistoryRows", 0);
	private final IConfigValue<Integer> maxLookupHistoryColumns = value("maxLookupHistoryColumns", 0);
	private final IConfigValue<Integer> maxLookupHistoryIngredients = value("maxLookupHistoryIngredients", 0);
	private final IConfigValue<HistoryDisplaySide> lookupHistoryDisplaySide = value("lookupHistoryDisplaySide", HistoryDisplaySide.LEFT);
	private final IConfigValue<Boolean> ingredientsSummaryEnabled = value("ingredientsSummaryEnabled", true);
	private final IConfigValue<Boolean> showTagBadges = value("showTagBadges", true);
	private final IConfigValue<Boolean> showListBadges = value("showListBadges", true);
	private final IConfigValue<Boolean> showTagRecipesEnabled = value("showTagRecipesEnabled", false);
	private final IConfigValue<Boolean> catchRenderErrorsEnabled = value("catchRenderErrorsEnabled", false);
	private final IConfigValue<Boolean> recipeSyncWarningEnabled = value("recipeSyncWarningEnabled", true);
	private final IConfigValue<Boolean> lookupFluidContentsEnabled = value("lookupFluidContentsEnabled", false);
	private final IConfigValue<Boolean> lookupBlockTagsEnabled = value("lookupBlockTagsEnabled", false);
	private final IConfigValue<Boolean> showCreativeTabNamesEnabled = value("showCreativeTabNamesEnabled", false);
	private final IConfigValue<Boolean> guiResizeEnabled = value("guiResizeEnabled", true);
	private final IConfigValue<Integer> dragDelayMs = value("dragDelayMs", 0);
	private final IConfigValue<Boolean> smoothScrollingEnabled = value("smoothScrollingEnabled", true);
	private final IConfigValue<Integer> smoothScrollRate = value("smoothScrollRate", 9);
	private final IConfigValue<Boolean> searchCompletionEnabled = value("searchCompletionEnabled", false);
	private final IConfigValue<Integer> maxSearchCompletionRows = value("maxSearchCompletionRows", 5);
	private final IConfigValue<Boolean> recipeSlotCyclingEnabled = value("recipeSlotCyclingEnabled", true);
	private final IConfigValue<List<IngredientSortStage>> ingredientSorterStages = value("ingredientSorterStages", List.<IngredientSortStage>of());
	private final IConfigValue<Boolean> recipeSortingBookmarksEnabled = value("recipeSortingBookmarksEnabled", false);
	private final IConfigValue<Boolean> recipeSortingCraftableEnabled = value("recipeSortingCraftableEnabled", false);
	private final IConfigValue<Boolean> tagContentTooltipEnabled = value("tagContentTooltipEnabled", true);
	private final IConfigValue<Boolean> hideSingleTagContentTooltipEnabled = value("hideSingleTagContentTooltipEnabled", true);

	private static <T> IConfigValue<T> value(String name, T value) {
		return new TestJeiConfigValue<>(name, value);
	}

	@Override
	public IConfigValue<Boolean> overlaysEnabled() {
		return overlaysEnabled;
	}

	@Override
	public IConfigValue<SearchBarPosition> searchBarPosition() {
		return searchBarPosition;
	}

	@Override
	public IConfigValue<Integer> maxRecipeGuiHeight() {
		return maxRecipeGuiHeight;
	}

	@Override
	public IConfigValue<Integer> recipeGuiWidth() {
		return recipeGuiWidth;
	}

	@Override
	public IConfigValue<RecipeGuiNavigationMode> recipeGuiNavigationMode() {
		return recipeGuiNavigationMode;
	}

	@Override
	public IConfigValue<Integer> maxRecipeGuiColumns() {
		return maxRecipeGuiColumns;
	}

	@Override
	public IConfigValue<Boolean> toastReflowEnabled() {
		return toastReflowEnabled;
	}

	@Override
	public IConfigValue<Boolean> compactInventoryEffects() {
		return compactInventoryEffects;
	}

	@Override
	public IConfigValue<Boolean> hideIngredientsWhenNotSearching() {
		return hideIngredientsWhenNotSearching;
	}

	@Override
	public IConfigValue<List<String>> ignoredIngredientComponents() {
		return ignoredIngredientComponents;
	}

	@Override
	public IConfigValue<GiveMode> giveMode() {
		return giveMode;
	}

	@Override
	public IConfigValue<Boolean> cheatToHotbarUsingHotkeysEnabled() {
		return cheatToHotbarUsingHotkeysEnabled;
	}

	@Override
	public IConfigValue<Boolean> showHiddenIngredients() {
		return showHiddenIngredients;
	}

	@Override
	public IConfigValue<BookmarkAddPosition> bookmarkAddPosition() {
		return bookmarkAddPosition;
	}

	@Override
	public IConfigValue<Boolean> bookmarkOutputAsRecipe() {
		return bookmarkOutputAsRecipe;
	}

	@Override
	public IConfigValue<Boolean> bookmarkTooltipPreviewEnabled() {
		return bookmarkTooltipPreviewEnabled;
	}

	@Override
	public IConfigValue<Boolean> bookmarkTooltipIngredientsEnabled() {
		return bookmarkTooltipIngredientsEnabled;
	}

	@Override
	public IConfigValue<Boolean> holdShiftToShowBookmarkTooltipFeaturesEnabled() {
		return holdShiftToShowBookmarkTooltipFeaturesEnabled;
	}

	@Override
	public IConfigValue<Boolean> dragToRearrangeBookmarksEnabled() {
		return dragToRearrangeBookmarksEnabled;
	}

	@Override
	public IConfigValue<Boolean> lookupHistoryEnabled() {
		return lookupHistoryEnabled;
	}

	@Override
	public IConfigValue<HistoryDisplayMode> lookupHistoryDisplayMode() {
		return lookupHistoryDisplayMode;
	}

	@Override
	public IConfigValue<Integer> maxLookupHistoryRows() {
		return maxLookupHistoryRows;
	}

	@Override
	public IConfigValue<Integer> maxLookupHistoryColumns() {
		return maxLookupHistoryColumns;
	}

	@Override
	public IConfigValue<Integer> maxLookupHistoryIngredients() {
		return maxLookupHistoryIngredients;
	}

	@Override
	public IConfigValue<HistoryDisplaySide> lookupHistoryDisplaySide() {
		return lookupHistoryDisplaySide;
	}

	@Override
	public IConfigValue<Boolean> ingredientsSummaryEnabled() {
		return ingredientsSummaryEnabled;
	}

	@Override
	public IConfigValue<Boolean> showTagBadges() {
		return showTagBadges;
	}

	@Override
	public IConfigValue<Boolean> showListBadges() {
		return showListBadges;
	}

	@Override
	public IConfigValue<Boolean> showTagRecipesEnabled() {
		return showTagRecipesEnabled;
	}

	@Override
	public IConfigValue<Boolean> catchRenderErrorsEnabled() {
		return catchRenderErrorsEnabled;
	}

	@Override
	public IConfigValue<Boolean> recipeSyncWarningEnabled() {
		return recipeSyncWarningEnabled;
	}

	@Override
	public IConfigValue<Boolean> lookupFluidContentsEnabled() {
		return lookupFluidContentsEnabled;
	}

	@Override
	public IConfigValue<Boolean> lookupBlockTagsEnabled() {
		return lookupBlockTagsEnabled;
	}

	@Override
	public IConfigValue<Boolean> showCreativeTabNamesEnabled() {
		return showCreativeTabNamesEnabled;
	}

	@Override
	public IConfigValue<Boolean> guiResizeEnabled() {
		return guiResizeEnabled;
	}

	@Override
	public IConfigValue<Integer> dragDelayMs() {
		return dragDelayMs;
	}

	@Override
	public IConfigValue<Boolean> smoothScrollingEnabled() {
		return smoothScrollingEnabled;
	}

	@Override
	public IConfigValue<Integer> smoothScrollRate() {
		return smoothScrollRate;
	}

	@Override
	public IConfigValue<Boolean> searchCompletionEnabled() {
		return searchCompletionEnabled;
	}

	@Override
	public IConfigValue<Integer> maxSearchCompletionRows() {
		return maxSearchCompletionRows;
	}

	@Override
	public IConfigValue<Boolean> recipeSlotCyclingEnabled() {
		return recipeSlotCyclingEnabled;
	}

	@Override
	public IConfigValue<List<IngredientSortStage>> ingredientSorterStages() {
		return ingredientSorterStages;
	}

	@Override
	public IConfigValue<Boolean> recipeSortingBookmarksEnabled() {
		return recipeSortingBookmarksEnabled;
	}

	@Override
	public IConfigValue<Boolean> recipeSortingCraftableEnabled() {
		return recipeSortingCraftableEnabled;
	}

	@Override
	public IConfigValue<Boolean> tagContentTooltipEnabled() {
		return tagContentTooltipEnabled;
	}

	@Override
	public IConfigValue<Boolean> hideSingleTagContentTooltipEnabled() {
		return hideSingleTagContentTooltipEnabled;
	}
}
