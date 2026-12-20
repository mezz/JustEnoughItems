package mezz.jei.gui.overlay.subsets;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.config.file.JsonArrayFileHelper;
import mezz.jei.common.platform.Services;
import mezz.jei.gui.ingredients.IListElement;
import mezz.jei.gui.ingredients.IListElementInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TridentItem;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Manages the Item Subsets tree and the ingredients hidden by it.
 * Hidden ingredients are stored by their unique ids, similar to NotEnoughItems' hidden item GUIDs.
 */
public class SubsetManager {
	private static final Logger LOGGER = LogManager.getLogger();
	private static final int JSON_VERSION = 1;

	public static final int STATE_HIDDEN = 0;
	public static final int STATE_PARTIAL = 1;
	public static final int STATE_VISIBLE = 2;

	private final IIngredientManager ingredientManager;
	private final Supplier<Collection<IListElementInfo<?>>> elementsSupplier;
	@Nullable
	private final Path savePath;
	private final Set<String> hiddenUids = new HashSet<>();
	private final Map<IListElement<?>, String> elementUids = new IdentityHashMap<>();
	private final Map<IngredientSubset, Integer> stateCache = new IdentityHashMap<>();
	private IngredientSubset root = IngredientSubset.createRoot();
	private boolean treeDirty = true;
	private long stateVersion;
	private long cachedStateVersion = -1;
	private Runnable onChange = () -> {};

	public SubsetManager(
		IIngredientManager ingredientManager,
		Supplier<Collection<IListElementInfo<?>>> elementsSupplier
	) {
		this.ingredientManager = ingredientManager;
		this.elementsSupplier = elementsSupplier;
		this.savePath = resolveSavePath();
		load();
	}

	@Nullable
	private static Path resolveSavePath() {
		try {
			Path configDir = Services.PLATFORM.getConfigHelper().createJeiConfigDir();
			if (configDir == null) {
				return null;
			}
			return configDir.resolve("subsetHiddenIngredients.json");
		} catch (RuntimeException | LinkageError e) {
			LOGGER.debug("Unable to resolve JEI config directory, subset hidden ingredients will not be persisted", e);
			return null;
		}
	}

	public void setOnChange(Runnable onChange) {
		this.onChange = onChange;
	}

	public void markDirty() {
		this.treeDirty = true;
	}

	public synchronized IngredientSubset getRoot() {
		if (this.treeDirty) {
			this.root = buildTree();
			this.treeDirty = false;
		}
		return this.root;
	}

	private IngredientSubset buildTree() {
		IngredientSubset root = IngredientSubset.createRoot();
		IngredientSubset blocks = root.getOrCreateChild("Blocks", "jei.subsets.Blocks", null);
		IngredientSubset mobSpawners = blocks.getOrCreateChild("Blocks.MobSpawners", "jei.subsets.Blocks.MobSpawners", null);
		IngredientSubset items = root.getOrCreateChild("Items", "jei.subsets.Items", null);
		IngredientSubset tools = items.getOrCreateChild("Items.Tools", "jei.subsets.Items.Tools", null);
		IngredientSubset toolsPickaxes = tools.getOrCreateChild("Items.Tools.Pickaxes", "jei.subsets.Items.Tools.Pickaxes", null);
		IngredientSubset toolsShovels = tools.getOrCreateChild("Items.Tools.Shovels", "jei.subsets.Items.Tools.Shovels", null);
		IngredientSubset toolsAxes = tools.getOrCreateChild("Items.Tools.Axes", "jei.subsets.Items.Tools.Axes", null);
		IngredientSubset toolsHoes = tools.getOrCreateChild("Items.Tools.Hoes", "jei.subsets.Items.Tools.Hoes", null);
		IngredientSubset toolsOther = tools.getOrCreateChild("Items.Tools.Other", "jei.subsets.Items.Tools.Other", null);
		IngredientSubset weapons = items.getOrCreateChild("Items.Weapons", "jei.subsets.Items.Weapons", null);
		IngredientSubset weaponsSwords = weapons.getOrCreateChild("Items.Weapons.Swords", "jei.subsets.Items.Weapons.Swords", null);
		IngredientSubset weaponsRanged = weapons.getOrCreateChild("Items.Weapons.Ranged", "jei.subsets.Items.Weapons.Ranged", null);
		IngredientSubset armor = items.getOrCreateChild("Items.Armor", "jei.subsets.Items.Armor", null);
		IngredientSubset armorHelmets = armor.getOrCreateChild("Items.Armor.Helmets", "jei.subsets.Items.Armor.Helmets", null);
		IngredientSubset armorChestplates = armor.getOrCreateChild("Items.Armor.Chestplates", "jei.subsets.Items.Armor.Chestplates", null);
		IngredientSubset armorLeggings = armor.getOrCreateChild("Items.Armor.Leggings", "jei.subsets.Items.Armor.Leggings", null);
		IngredientSubset armorBoots = armor.getOrCreateChild("Items.Armor.Boots", "jei.subsets.Items.Armor.Boots", null);
		IngredientSubset food = items.getOrCreateChild("Items.Food", "jei.subsets.Items.Food", null);
		IngredientSubset fluids = items.getOrCreateChild("Items.Fluids", "jei.subsets.Items.Fluids", null);
		IngredientSubset potions = items.getOrCreateChild("Items.Potions", "jei.subsets.Items.Potions", null);
		IngredientSubset modGroup = root.getOrCreateChild("Mod", "jei.subsets.Mod", null);
		IngredientSubset creativeTabsGroup = root.getOrCreateChild("CreativeTabs", "jei.subsets.CreativeTabs", null);

		Map<String, IListElementInfo<?>> itemInfosByUid = new HashMap<>();
		IIngredientType<?> fluidIngredientType = Services.PLATFORM.getFluidHelper().getFluidIngredientType();
		this.elementUids.clear();

		for (IListElementInfo<?> info : this.elementsSupplier.get()) {
			ITypedIngredient<?> typedIngredient = info.getTypedIngredient();
			String uid = getUniqueId(this.ingredientManager, typedIngredient);
			this.elementUids.put(info.getElement(), uid);

			List<String> modIds = info.getModIds();
			List<String> modNames = info.getModNames();
			if (!modIds.isEmpty()) {
				String modId = modIds.get(0);
				String modName;
				if (modNames.isEmpty()) {
					modName = modId;
				} else {
					modName = modNames.get(0);
				}
				IngredientSubset modSubset = modGroup.getOrCreateChild("Mod." + modId, null, Component.literal(modName), "@" + modId);
				modSubset.addElement(info);
			}

			if (typedIngredient.getType() == VanillaTypes.ITEM_STACK) {
				ItemStack stack = typedIngredient.getItemStack().orElse(ItemStack.EMPTY);
				if (stack.isEmpty()) {
					continue;
				}
				itemInfosByUid.put(uid, info);
				Item item = stack.getItem();
				if (item instanceof BlockItem) {
					blocks.addElement(info);
					if (item == Items.SPAWNER) {
						mobSpawners.addElement(info);
					}
				} else {
					items.addElement(info);
					addItemSubsets(
						stack,
						item,
						info,
						toolsPickaxes,
						toolsShovels,
						toolsAxes,
						toolsHoes,
						toolsOther,
						weaponsSwords,
						weaponsRanged,
						armorHelmets,
						armorChestplates,
						armorLeggings,
						armorBoots,
						food,
						potions
					);
				}
			} else if (typedIngredient.getType() == fluidIngredientType) {
				fluids.addElement(info);
			}
		}

		addCreativeTabs(creativeTabsGroup, itemInfosByUid);
		root.sortAndPruneTree();

		this.stateCache.clear();
		this.cachedStateVersion = -1;
		this.stateVersion++;
		return root;
	}

	private static void addItemSubsets(
		ItemStack stack,
		Item item,
		IListElementInfo<?> info,
		IngredientSubset toolsPickaxes,
		IngredientSubset toolsShovels,
		IngredientSubset toolsAxes,
		IngredientSubset toolsHoes,
		IngredientSubset toolsOther,
		IngredientSubset weaponsSwords,
		IngredientSubset weaponsRanged,
		IngredientSubset armorHelmets,
		IngredientSubset armorChestplates,
		IngredientSubset armorLeggings,
		IngredientSubset armorBoots,
		IngredientSubset food,
		IngredientSubset potions
	) {
		if (stack.is(ItemTags.PICKAXES)) {
			toolsPickaxes.addElement(info);
		}
		if (stack.is(ItemTags.SHOVELS)) {
			toolsShovels.addElement(info);
		}
		if (stack.is(ItemTags.AXES)) {
			toolsAxes.addElement(info);
		}
		if (stack.is(ItemTags.HOES)) {
			toolsHoes.addElement(info);
		}
		if (item == Items.FISHING_ROD || item == Items.FLINT_AND_STEEL || item == Items.SHEARS) {
			toolsOther.addElement(info);
		}
		if (stack.is(ItemTags.SWORDS)) {
			weaponsSwords.addElement(info);
		}
		if (item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof ArrowItem) {
			weaponsRanged.addElement(info);
		}
		if (item instanceof ArmorItem armorItem) {
			switch (armorItem.getType()) {
				case HELMET -> armorHelmets.addElement(info);
				case CHESTPLATE -> armorChestplates.addElement(info);
				case LEGGINGS -> armorLeggings.addElement(info);
				case BOOTS -> armorBoots.addElement(info);
			}
		}
		if (stack.isEdible()) {
			food.addElement(info);
		}
		if (item instanceof PotionItem || item instanceof SplashPotionItem || item instanceof LingeringPotionItem) {
			potions.addElement(info);
		}
	}

	private void addCreativeTabs(IngredientSubset creativeTabsGroup, Map<String, IListElementInfo<?>> itemInfosByUid) {
		if (itemInfosByUid.isEmpty()) {
			return;
		}
		IIngredientHelper<ItemStack> itemHelper = this.ingredientManager.getIngredientHelper(VanillaTypes.ITEM_STACK);
		for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
			if (!tab.shouldDisplay() || tab.getType() != CreativeModeTab.Type.CATEGORY) {
				continue;
			}
			Collection<ItemStack> displayItems;
			try {
				displayItems = tab.getDisplayItems();
			} catch (RuntimeException e) {
				LOGGER.warn("Failed to get display items for creative tab {}", tab.getDisplayName().getString(), e);
				continue;
			}
			ResourceLocation tabId = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
			String tabName;
			if (tabId != null) {
				tabName = tabId.toString();
			} else {
				tabName = tab.getDisplayName().getString();
			}
			String tabKey = "CreativeTabs." + tabName;
			IngredientSubset tabSubset = null;
			Set<IListElementInfo<?>> addedToTab = Collections.newSetFromMap(new IdentityHashMap<>());
			for (ItemStack stack : displayItems) {
				if (stack.isEmpty()) {
					continue;
				}
				String uid;
				try {
					uid = itemHelper.getUniqueId(stack, UidContext.Ingredient);
				} catch (RuntimeException e) {
					continue;
				}
				IListElementInfo<?> info = itemInfosByUid.get(uid);
				if (info != null && addedToTab.add(info)) {
					if (tabSubset == null) {
						tabSubset = creativeTabsGroup.getOrCreateChild(tabKey, null, tab.getDisplayName());
					}
					tabSubset.addElement(info);
				}
			}
		}
	}

	private <V> String getUniqueId(IIngredientManager manager, ITypedIngredient<V> typedIngredient) {
		IIngredientHelper<V> ingredientHelper = manager.getIngredientHelper(typedIngredient.getType());
		return ingredientHelper.getUniqueId(typedIngredient.getIngredient(), UidContext.Ingredient);
	}

	private String getElementUid(IListElementInfo<?> info) {
		IListElement<?> element = info.getElement();
		String uid = this.elementUids.get(element);
		if (uid == null) {
			uid = getUniqueId(this.ingredientManager, info.getTypedIngredient());
			this.elementUids.put(element, uid);
		}
		return uid;
	}

	public boolean isHidden(IListElement<?> element, ITypedIngredient<?> typedIngredient) {
		Set<String> hidden = this.hiddenUids;
		if (hidden.isEmpty()) {
			return false;
		}
		String uid = this.elementUids.get(element);
		if (uid == null) {
			uid = getUniqueId(this.ingredientManager, typedIngredient);
			this.elementUids.put(element, uid);
		}
		return hidden.contains(uid);
	}

	public boolean isElementHidden(IListElementInfo<?> info) {
		return this.hiddenUids.contains(getElementUid(info));
	}

	public int getState(IngredientSubset subset) {
		ensureStateCache();
		Integer cached = this.stateCache.get(subset);
		if (cached != null) {
			return cached;
		}
		int state = calculateState(subset);
		this.stateCache.put(subset, state);
		return state;
	}

	private void ensureStateCache() {
		if (this.cachedStateVersion != this.stateVersion) {
			this.stateCache.clear();
			this.cachedStateVersion = this.stateVersion;
		}
	}

	private int calculateState(IngredientSubset subset) {
		boolean anyHidden = false;
		boolean anyVisible = false;
		for (IListElementInfo<?> info : subset.getElements()) {
			if (this.hiddenUids.contains(getElementUid(info))) {
				anyHidden = true;
			} else {
				anyVisible = true;
			}
			if (anyHidden && anyVisible) {
				return STATE_PARTIAL;
			}
		}
		for (IngredientSubset child : subset.getChildren()) {
			int childState = getState(child);
			if (childState == STATE_PARTIAL) {
				return STATE_PARTIAL;
			}
			if (childState == STATE_HIDDEN) {
				anyHidden = true;
			} else if (childState == STATE_VISIBLE) {
				anyVisible = true;
			}
			if (anyHidden && anyVisible) {
				return STATE_PARTIAL;
			}
		}
		if (anyVisible) {
			return STATE_VISIBLE;
		}
		return STATE_HIDDEN;
	}

	private Set<String> getAllUids(IngredientSubset subset) {
		Set<String> uids = new HashSet<>();
		collectUids(subset, uids);
		return uids;
	}

	private void collectUids(IngredientSubset subset, Set<String> out) {
		for (IListElementInfo<?> info : subset.getElements()) {
			out.add(getElementUid(info));
		}
		for (IngredientSubset child : subset.getChildren()) {
			collectUids(child, out);
		}
	}

	public void setSubsetHidden(IngredientSubset subset, boolean hidden) {
		Set<String> uids = getAllUids(subset);
		if (uids.isEmpty()) {
			return;
		}
		applyChange(() -> {
			if (hidden) {
				this.hiddenUids.addAll(uids);
			} else {
				this.hiddenUids.removeAll(uids);
			}
		});
	}

	public void showOnlySubset(IngredientSubset subset) {
		Set<String> visibleUids = getAllUids(subset);
		Set<String> allUids = new HashSet<>();
		for (IListElementInfo<?> info : this.elementsSupplier.get()) {
			allUids.add(getElementUid(info));
		}
		applyChange(() -> {
			this.hiddenUids.clear();
			this.hiddenUids.addAll(allUids);
			this.hiddenUids.removeAll(visibleUids);
		});
	}

	public void unhideAll() {
		if (this.hiddenUids.isEmpty()) {
			return;
		}
		applyChange(this.hiddenUids::clear);
	}

	public void setElementHidden(IListElementInfo<?> info, boolean hidden) {
		String uid = getElementUid(info);
		if (this.hiddenUids.contains(uid) == hidden) {
			return;
		}
		applyChange(() -> {
			if (hidden) {
				this.hiddenUids.add(uid);
			} else {
				this.hiddenUids.remove(uid);
			}
		});
	}

	private void applyChange(Runnable change) {
		change.run();
		this.stateVersion++;
		save();
		this.onChange.run();
	}

	private void load() {
		this.hiddenUids.clear();
		Path savePath = this.savePath;
		if (savePath == null || !Files.exists(savePath)) {
			return;
		}
		try {
			List<JsonElement> jsonElements = JsonArrayFileHelper.read(savePath, JSON_VERSION, (element, error) -> {
				LOGGER.error("Encountered error when loading subset hidden ingredients from file {}\n{}\n{}", savePath, element, error);
			});
			for (JsonElement jsonElement : jsonElements) {
				if (jsonElement.isJsonPrimitive()) {
					try {
						this.hiddenUids.add(jsonElement.getAsString());
						continue;
					} catch (UnsupportedOperationException ignored) {

					}
				}
				LOGGER.error("Failed to load subset hidden ingredient from file {}, expected a string:\n{}", savePath, jsonElement);
			}
		} catch (RuntimeException | IOException e) {
			LOGGER.error("Failed to load subset hidden ingredients from file {}", savePath, e);
		}
	}

	private void save() {
		Path savePath = this.savePath;
		if (savePath == null) {
			return;
		}
		try {
			List<JsonElement> values = this.hiddenUids.stream()
				.sorted()
				.map(JsonPrimitive::new)
				.<JsonElement>map(JsonElement.class::cast)
				.toList();
			JsonArrayFileHelper.write(savePath, JSON_VERSION, values);
			LOGGER.debug("Saved subset hidden ingredients to file: {}", savePath);
		} catch (RuntimeException | IOException e) {
			LOGGER.error("Failed to save subset hidden ingredients to file {}", savePath, e);
		}
	}
}
