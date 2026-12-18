package mezz.jei.common.config;

import net.mezzdev.config.api.value.IConfigValue;

import java.util.List;

public interface IClientConfig {
	int minRecipeGuiWidth = 198;
	int minRecipeGuiHeight = 175;
	int defaultRecipeGuiHeight = 350;
	boolean defaultCenterSearchBar = false;

	IConfigValue<Boolean> overlaysEnabled();

	IConfigValue<SearchBarPosition> searchBarPosition();

	IConfigValue<Integer> maxRecipeGuiHeight();

	IConfigValue<Integer> recipeGuiWidth();

	IConfigValue<Integer> maxRecipeGuiColumns();

	IConfigValue<RecipeGuiNavigationMode> recipeGuiNavigationMode();

	IConfigValue<Boolean> toastReflowEnabled();

	IConfigValue<Boolean> compactInventoryEffects();

	IConfigValue<Boolean> hideIngredientsWhenNotSearching();

	IConfigValue<List<String>> ignoredIngredientComponents();

	IConfigValue<GiveMode> giveMode();

	IConfigValue<Boolean> cheatToHotbarUsingHotkeysEnabled();

	IConfigValue<Boolean> showHiddenIngredients();

	IConfigValue<BookmarkAddPosition> bookmarkAddPosition();

	IConfigValue<Boolean> bookmarkOutputAsRecipe();

	IConfigValue<Boolean> bookmarkTooltipPreviewEnabled();

	IConfigValue<Boolean> bookmarkTooltipIngredientsEnabled();

	IConfigValue<Boolean> holdShiftToShowBookmarkTooltipFeaturesEnabled();

	IConfigValue<Boolean> dragToRearrangeBookmarksEnabled();

	IConfigValue<Boolean> lookupHistoryEnabled();

	IConfigValue<HistoryDisplayMode> lookupHistoryDisplayMode();

	IConfigValue<Integer> maxLookupHistoryRows();

	IConfigValue<Integer> maxLookupHistoryColumns();

	IConfigValue<Integer> maxLookupHistoryIngredients();

	IConfigValue<HistoryDisplaySide> lookupHistoryDisplaySide();

	IConfigValue<Boolean> ingredientsSummaryEnabled();

	IConfigValue<Boolean> showTagBadges();

	IConfigValue<Boolean> showListBadges();

	IConfigValue<Boolean> showTagRecipesEnabled();

	IConfigValue<Boolean> catchRenderErrorsEnabled();

	IConfigValue<Boolean> recipeSyncWarningEnabled();

	IConfigValue<Boolean> lookupFluidContentsEnabled();

	IConfigValue<Boolean> lookupBlockTagsEnabled();

	IConfigValue<Boolean> showCreativeTabNamesEnabled();

	IConfigValue<Boolean> guiResizeEnabled();

	IConfigValue<Integer> dragDelayMs();

	IConfigValue<Boolean> smoothScrollingEnabled();

	IConfigValue<Integer> smoothScrollRate();

	IConfigValue<Boolean> searchCompletionEnabled();

	IConfigValue<Integer> maxSearchCompletionRows();

	IConfigValue<Boolean> recipeSlotCyclingEnabled();

	IConfigValue<List<IngredientSortStage>> ingredientSorterStages();

	IConfigValue<Boolean> recipeSortingBookmarksEnabled();

	IConfigValue<Boolean> recipeSortingCraftableEnabled();

	IConfigValue<Boolean> tagContentTooltipEnabled();

	IConfigValue<Boolean> hideSingleTagContentTooltipEnabled();
}
