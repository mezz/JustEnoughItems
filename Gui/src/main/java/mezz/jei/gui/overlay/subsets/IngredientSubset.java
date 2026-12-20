package mezz.jei.gui.overlay.subsets;

import mezz.jei.gui.ingredients.IListElementInfo;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A node in the Item Subsets tree, inspired by NotEnoughItems' SubsetTag.
 * Each node can have child categories and its own list of ingredients.
 */
public final class IngredientSubset {
	private final String key;
	private final @Nullable String translationKey;
	private final @Nullable Component literalName;
	private final @Nullable String searchText;
	private final Map<String, IngredientSubset> childMap = new LinkedHashMap<>();
	private final List<IngredientSubset> children = new ArrayList<>();
	private final List<IListElementInfo<?>> elements = new ArrayList<>();
	@Nullable
	private Component cachedDisplayName;
	@Nullable
	private List<IngredientSubset> childrenView;
	@Nullable
	private List<IListElementInfo<?>> elementsView;

	private IngredientSubset(String key, @Nullable String translationKey, @Nullable Component literalName, @Nullable String searchText) {
		this.key = key;
		this.translationKey = translationKey;
		this.literalName = literalName;
		this.searchText = searchText;
	}

	public static IngredientSubset createRoot() {
		return new IngredientSubset("", null, null, null);
	}

	public String getKey() {
		return this.key;
	}

	@Nullable
	public String getSearchText() {
		return this.searchText;
	}

	public Component getDisplayName() {
		if (this.cachedDisplayName == null) {
			if (this.literalName != null) {
				this.cachedDisplayName = this.literalName;
			} else if (this.translationKey != null) {
				this.cachedDisplayName = Component.translatable(this.translationKey);
			} else {
				this.cachedDisplayName = Component.literal(this.key);
			}
		}
		return this.cachedDisplayName;
	}

	public List<IngredientSubset> getChildren() {
		if (this.childrenView != null) {
			return this.childrenView;
		}
		return Collections.unmodifiableList(this.children);
	}

	public List<IListElementInfo<?>> getElements() {
		if (this.elementsView != null) {
			return this.elementsView;
		}
		return Collections.unmodifiableList(this.elements);
	}

	public int getRowCount() {
		return this.children.size() + this.elements.size();
	}

	IngredientSubset getOrCreateChild(String childKey, @Nullable String childTranslationKey, @Nullable Component childLiteralName) {
		return getOrCreateChild(childKey, childTranslationKey, childLiteralName, null);
	}

	IngredientSubset getOrCreateChild(String childKey, @Nullable String childTranslationKey, @Nullable Component childLiteralName, @Nullable String childSearchText) {
		IngredientSubset existing = this.childMap.get(childKey);
		if (existing != null) {
			return existing;
		}
		IngredientSubset child = new IngredientSubset(childKey, childTranslationKey, childLiteralName, childSearchText);
		this.childMap.put(childKey, child);
		this.children.add(child);
		return child;
	}

	void addElement(IListElementInfo<?> info) {
		this.elements.add(info);
	}

	void sortAndPruneTree() {
		Iterator<IngredientSubset> iterator = this.children.iterator();
		while (iterator.hasNext()) {
			IngredientSubset child = iterator.next();
			child.sortAndPruneTree();
			if (child.children.isEmpty() && child.elements.isEmpty()) {
				iterator.remove();
			}
		}
		this.children.sort(Comparator.comparing(
			child -> child.getDisplayName().getString(),
			String.CASE_INSENSITIVE_ORDER
		));
		this.childMap.clear();
		this.childrenView = List.copyOf(this.children);
		this.elementsView = List.copyOf(this.elements);
	}
}
