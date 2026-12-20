package mezz.jei.gui.overlay.subsets;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.common.gui.textures.Textures;
import mezz.jei.common.input.IGuiInputLayer;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.input.UserInput;
import mezz.jei.common.input.interaction.ConsumedInput;
import mezz.jei.common.input.interaction.IInputInteraction;
import mezz.jei.common.input.interaction.InputAction;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.common.util.SafeIngredientUtil;
import mezz.jei.common.util.StringUtil;
import mezz.jei.gui.filter.IFilterTextSource;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.gui.input.InputArea;
import mezz.jei.gui.input.InputCommands;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * Top-center "Item Subsets" button with a cascading dropdown menu, similar to NotEnoughItems' SubsetWidget.
 */
public class SubsetOverlay implements IGuiInputLayer {
	private static final int BAR_WIDTH = 150;
	private static final int BAR_HEIGHT = 16;
	private static final int MARGIN = 2;
	private static final int SLOT_HEIGHT = 18;
	private static final int ICON_SIZE = 16;
	private static final int TAG_PADDING = 4;
	private static final int TAG_MARGIN = 2;
	private static final int SCROLLBAR_WIDTH = 5;
	private static final int COLUMN_BACKGROUND = 0xFF202020;
	private static final int TEXT_COLOR_VISIBLE = 0xFFE0E0E0;
	private static final int TEXT_COLOR_DIM = 0xFFA0A0A0;
	private static final int TEXT_COLOR_HOVERED = 0xFFFFFFA0;
	private static final long CLOSE_DELAY_MS = 500;
	private static final long DOUBLE_CLICK_MS = 500;

	private final SubsetManager subsetManager;
	private final IIngredientManager ingredientManager;
	private final Textures textures;
	private final IFilterTextSource filterTextSource;
	private final BooleanSupplier active;
	private final List<Column> columns = new ArrayList<>();
	private final List<IngredientSubset> openPath = new ArrayList<>();
	private final Map<IngredientSubset, Integer> scrollOffsets = new IdentityHashMap<>();
	private final Map<IngredientSubset, Long> columnHideStarts = new IdentityHashMap<>();
	private IngredientSubset root = IngredientSubset.createRoot();
	private boolean open;
	private int screenWidth;
	private int screenHeight;
	private ImmutableRect2i barArea = ImmutableRect2i.EMPTY;
	private boolean mouseOverBar;
	private int hoveredColumnIndex = -1;
	private int hoveredRow = -1;
	@Nullable
	private IngredientSubset hoveredSubset;
	@Nullable
	private IListElementInfo<?> hoveredElement;
	private long lastBarClickTime;
	private long lastTagClickTime;
	@Nullable
	private IngredientSubset lastClickedTag;

	public SubsetOverlay(
		SubsetManager subsetManager,
		IIngredientManager ingredientManager,
		Textures textures,
		IFilterTextSource filterTextSource,
		BooleanSupplier active
	) {
		this.subsetManager = subsetManager;
		this.ingredientManager = ingredientManager;
		this.textures = textures;
		this.filterTextSource = filterTextSource;
		this.active = active;
	}

	public void onScreenChanged() {
		closeDropdown();
	}

	public boolean isOpen() {
		return this.open;
	}

	@Override
	public void update(double mouseX, double mouseY) {
		if (!this.active.getAsBoolean()) {
			closeDropdown();
			this.barArea = ImmutableRect2i.EMPTY;
			this.mouseOverBar = false;
			clearHover();
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		this.screenWidth = minecraft.getWindow().getGuiScaledWidth();
		this.screenHeight = minecraft.getWindow().getGuiScaledHeight();
		int barX = (this.screenWidth - BAR_WIDTH) / 2;
		this.barArea = new ImmutableRect2i(barX, MARGIN, BAR_WIDTH, BAR_HEIGHT);

		IngredientSubset currentRoot = this.subsetManager.getRoot();
		if (currentRoot != this.root) {
			this.root = currentRoot;
			if (this.open) {
				closeDropdown();
			}
		}

		this.mouseOverBar = this.barArea.contains(mouseX, mouseY);
		long now = System.currentTimeMillis();

		if (!this.open) {
			this.columns.clear();
			clearHover();
			return;
		}

		layoutColumns();
		clearHover();

		int protectedDepth = -1;
		if (this.mouseOverBar) {
			protectedDepth = 0;
		} else {
			int columnIndex = findColumnIndex(mouseX, mouseY);
			if (columnIndex >= 0) {
				protectedDepth = columnIndex;
				Column column = this.columns.get(columnIndex);
				int row = column.getRowIndex(mouseY);
				this.hoveredColumnIndex = columnIndex;
				this.hoveredRow = row;
				if (row >= 0) {
					if (row < column.tagCount) {
						IngredientSubset tag = column.subset.getChildren().get(row);
						this.hoveredSubset = tag;
						int childDepth = columnIndex + 1;
						boolean alreadySelected = childDepth < this.openPath.size() && this.openPath.get(childDepth) == tag;
						if (!alreadySelected) {
							truncateOpenPath(childDepth);
							this.openPath.add(tag);
							layoutColumns();
						}
						protectedDepth = childDepth;
					} else {
						this.hoveredElement = column.subset.getElements().get(row - column.tagCount);
					}
				}
			}
		}

		for (int i = 0; i <= protectedDepth && i < this.openPath.size(); i++) {
			this.columnHideStarts.remove(this.openPath.get(i));
		}

		boolean changed = false;
		while (this.openPath.size() - 1 > protectedDepth) {
			int deepest = this.openPath.size() - 1;
			IngredientSubset subset = this.openPath.get(deepest);
			Long hideStart = this.columnHideStarts.get(subset);
			if (hideStart == null) {
				this.columnHideStarts.put(subset, now);
				break;
			}
			if (now - hideStart < CLOSE_DELAY_MS) {
				break;
			}
			truncateOpenPath(deepest);
			changed = true;
		}

		if (changed) {
			if (this.openPath.isEmpty()) {
				closeDropdown();
				return;
			}
			layoutColumns();
		}
	}

	private void truncateOpenPath(int newSize) {
		while (this.openPath.size() > newSize) {
			IngredientSubset removed = this.openPath.remove(this.openPath.size() - 1);
			this.columnHideStarts.remove(removed);
		}
	}

	private void openDropdown() {
		this.open = true;
		this.scrollOffsets.clear();
		this.columnHideStarts.clear();
		this.openPath.clear();
		this.openPath.add(this.root);
		layoutColumns();
	}

	private void closeDropdown() {
		this.open = false;
		this.openPath.clear();
		this.columns.clear();
		this.scrollOffsets.clear();
		this.columnHideStarts.clear();
		this.hoveredColumnIndex = -1;
		this.hoveredRow = -1;
		clearHover();
	}

	private void clearHover() {
		this.hoveredColumnIndex = -1;
		this.hoveredRow = -1;
		this.hoveredSubset = null;
		this.hoveredElement = null;
	}

	private int findColumnIndex(double mouseX, double mouseY) {
		for (int i = this.columns.size() - 1; i >= 0; i--) {
			if (this.columns.get(i).area.contains(mouseX, mouseY)) {
				return i;
			}
		}
		return -1;
	}

	private void layoutColumns() {
		this.columns.clear();
		if (!this.open || this.openPath.isEmpty()) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		int screenX1 = MARGIN;
		int screenX2 = this.screenWidth - MARGIN;
		int barBottom = MARGIN + BAR_HEIGHT;
		int availableHeight = alignDown(this.screenHeight - MARGIN - barBottom);
		if (availableHeight < SLOT_HEIGHT) {
			return;
		}
		int bottomLimit = barBottom + availableHeight;
		boolean dropRight = this.barArea.x() < this.screenWidth / 2;
		int hoveredRowInParent = -1;

		for (int i = 0; i < this.openPath.size(); i++) {
			IngredientSubset subset = this.openPath.get(i);
			List<IngredientSubset> childList = subset.getChildren();
			List<IListElementInfo<?>> elementList = subset.getElements();
			int tagCount = childList.size();
			int totalRows = tagCount + elementList.size();
			if (totalRows == 0) {
				break;
			}
			int contentHeight = totalRows * SLOT_HEIGHT;
			int height = Math.min(contentHeight, availableHeight);
			boolean scrollbarVisible = contentHeight > height;
			int width = calculateColumnWidth(font, childList, elementList, scrollbarVisible);

			int x;
			int y;
			if (i == 0) {
				x = this.barArea.x();
				y = barBottom;
			} else {
				Column parent = this.columns.get(i - 1);
				if (dropRight) {
					x = parent.area.x() + parent.area.width();
				} else {
					x = parent.area.x() - width;
				}
				if (x + width > screenX2) {
					x = parent.area.x() - width;
					dropRight = false;
				}
				if (x < screenX1) {
					x = parent.area.x() + parent.area.width();
					dropRight = true;
				}
				x = Math.max(screenX1, Math.min(x, screenX2 - width));
				int targetTop = parent.area.y() + hoveredRowInParent * SLOT_HEIGHT - parent.scrollOffset;
				int offset = Math.min(0, alignDown(bottomLimit - targetTop - height));
				y = Math.max(barBottom, targetTop + offset);
			}

			int maxScroll = Math.max(0, contentHeight - height);
			int scrollOffset = this.scrollOffsets.getOrDefault(subset, 0);
			scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));
			if (scrollOffset == 0) {
				this.scrollOffsets.remove(subset);
			} else {
				this.scrollOffsets.put(subset, scrollOffset);
			}

			Column column = new Column(
				subset,
				new ImmutableRect2i(x, y, width, height),
				contentHeight,
				scrollOffset,
				maxScroll,
				scrollbarVisible,
				tagCount,
				totalRows
			);
			this.columns.add(column);

			if (i + 1 < this.openPath.size()) {
				IngredientSubset nextSubset = this.openPath.get(i + 1);
				hoveredRowInParent = childList.indexOf(nextSubset);
				if (hoveredRowInParent < 0) {
					truncateOpenPath(i + 1);
					break;
				}
			}
		}
	}

	private static int calculateColumnWidth(
		Font font,
		List<IngredientSubset> children,
		List<IListElementInfo<?>> elements,
		boolean scrollbarVisible
	) {
		int maxWidth = 0;
		for (IngredientSubset child : children) {
			maxWidth = Math.max(maxWidth, font.width(child.getDisplayName()) + TAG_PADDING + TAG_MARGIN);
		}
		if (!elements.isEmpty()) {
			maxWidth = Math.max(maxWidth, ICON_SIZE + MARGIN * 2);
		}
		if (maxWidth == 0) {
			maxWidth = SLOT_HEIGHT;
		}
		if (scrollbarVisible) {
			maxWidth += SCROLLBAR_WIDTH;
		}
		return maxWidth;
	}

	private static int alignDown(int value) {
		return Math.floorDiv(value, SLOT_HEIGHT) * SLOT_HEIGHT;
	}

	private static int darkenColor(int color, float factor) {
		int alpha = (color >>> 24) & 0xFF;
		int red = (int) (((color >> 16) & 0xFF) * factor);
		int green = (int) (((color >> 8) & 0xFF) * factor);
		int blue = (int) ((color & 0xFF) * factor);
		return (alpha << 24) | (red << 16) | (green << 8) | blue;
	}

	@Override
	public boolean containsMouse(double mouseX, double mouseY) {
		if (this.barArea.isEmpty()) {
			return false;
		}
		if (this.barArea.contains(mouseX, mouseY)) {
			return true;
		}
		return this.open && findColumnIndex(mouseX, mouseY) >= 0;
	}

	@Override
	public Optional<IInputInteraction> beginInput(Screen screen, UserInput input, IInternalKeyMappings keys) {
		if (!input.isMouseInput()) {
			return Optional.empty();
		}
		int button = input.getKey().getValue();
		if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) {
			return Optional.empty();
		}
		double mouseX = input.getMouseX();
		double mouseY = input.getMouseY();
		update(mouseX, mouseY);
		if (this.barArea.isEmpty()) {
			return Optional.empty();
		}
		if (this.barArea.contains(mouseX, mouseY)) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				return Optional.of(new InputAction(release -> handleBarClick())
					.within((x, y) -> this.barArea.contains(x, y)));
			}
			return Optional.of(ConsumedInput.INSTANCE);
		}
		if (!this.open) {
			return Optional.empty();
		}
		int columnIndex = findColumnIndex(mouseX, mouseY);
		if (columnIndex < 0) {
			return Optional.empty();
		}
		Column column = this.columns.get(columnIndex);
		int row = column.getRowIndex(mouseY);
		if (row < 0) {
			return Optional.of(ConsumedInput.INSTANCE);
		}
		if (row < column.tagCount) {
			IngredientSubset tag = column.subset.getChildren().get(row);
			return Optional.of(InputAction.run(() -> handleTagClick(tag, button))
				.within(this)
				.when(() -> this.open));
		}
		IListElementInfo<?> info = column.subset.getElements().get(row - column.tagCount);
		return Optional.of(InputAction.run(() -> handleElementClick(info, button))
			.within(this)
			.when(() -> this.open));
	}

	@Override
	public boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!this.active.getAsBoolean()) {
			return false;
		}
		update(mouseX, mouseY);
		if (this.barArea.contains(mouseX, mouseY)) {
			return true;
		}
		if (!this.open || scrollY == 0) {
			return false;
		}
		int columnIndex = findColumnIndex(mouseX, mouseY);
		if (columnIndex < 0) {
			return false;
		}
		Column column = this.columns.get(columnIndex);
		if (column.maxScroll <= 0) {
			return true;
		}
		int delta = (int) Math.round(scrollY * SLOT_HEIGHT);
		if (delta == 0) {
			if (scrollY > 0) {
				delta = SLOT_HEIGHT;
			} else {
				delta = -SLOT_HEIGHT;
			}
		}
		int newScroll = Math.max(0, Math.min(column.scrollOffset - delta, column.maxScroll));
		if (newScroll == 0) {
			this.scrollOffsets.remove(column.subset);
		} else {
			this.scrollOffsets.put(column.subset, newScroll);
		}
		layoutColumns();
		return true;
	}

	public InputArea createInputArea(IInternalKeyMappings keys) {
		InputCommands commands = new InputCommands();
		commands.add(InputCommands.Scope.SCREEN,
			"Close Item Subsets",
			input -> this.open && input.isMouseInput() &&
				input.ifMouseEvent((mouseX, mouseY, button) -> !containsMouse(mouseX, mouseY)),
			(screen, input) -> {
				closeDropdown();
				return Optional.empty();
			}
		);
		return InputArea.builder("Item Subsets", this)
			.blockUnhandledMouseInput()
			.controls(this)
			.commands(commands)
			.build();
	}

	private void handleBarClick() {
		long now = System.currentTimeMillis();
		if (now - this.lastBarClickTime < DOUBLE_CLICK_MS) {
			this.lastBarClickTime = 0;
			this.subsetManager.unhideAll();
		} else {
			this.lastBarClickTime = now;
			if (!this.open) {
				openDropdown();
			}
		}
		playClickSound();
	}

	private void handleTagClick(IngredientSubset tag, int button) {
		if (Screen.hasShiftDown()) {
			String searchText = tag.getSearchText();
			if (searchText != null) {
				this.lastClickedTag = null;
				this.filterTextSource.setFilterText(searchText);
				playClickSound();
				return;
			}
		}
		long now = System.currentTimeMillis();
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			this.lastClickedTag = null;
			this.subsetManager.setSubsetHidden(tag, true);
		} else if (tag == this.lastClickedTag && now - this.lastTagClickTime < DOUBLE_CLICK_MS) {
			this.lastClickedTag = null;
			this.subsetManager.showOnlySubset(tag);
		} else {
			this.lastClickedTag = tag;
			this.lastTagClickTime = now;
			this.subsetManager.setSubsetHidden(tag, false);
		}
		playClickSound();
	}

	private void handleElementClick(IListElementInfo<?> info, int button) {
		this.subsetManager.setElementHidden(info, button == InputConstants.MOUSE_BUTTON_RIGHT);
		playClickSound();
	}

	private static void playClickSound() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public void draw(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		update(mouseX, mouseY);
		if (this.barArea.isEmpty()) {
			return;
		}

		guiGraphics.flush();
		PoseStack pose = guiGraphics.pose();
		pose.pushPose();
		pose.translate(0.0F, 0.0F, 600.0F);
		try {
			drawOverlay(guiGraphics, mouseX, mouseY);
			guiGraphics.flush();
		} finally {
			pose.popPose();
		}
	}

	private void drawOverlay(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		boolean barHovered = this.barArea.contains(mouseX, mouseY);
		this.textures.getButtonForState(false, true, barHovered)
			.draw(guiGraphics, this.barArea.x(), this.barArea.y(), this.barArea.width(), this.barArea.height());
		String title = Component.translatable("jei.subsets.title").getString();
		StringUtil.drawCenteredStringWithShadow(guiGraphics, font, title, this.barArea, 0xFFFFFFFF);

		if (!this.open || this.columns.isEmpty()) {
			return;
		}

		for (int columnIndex = 0; columnIndex < this.columns.size(); columnIndex++) {
			drawColumn(guiGraphics, font, columnIndex, this.columns.get(columnIndex));
		}

		if (this.hoveredSubset != null) {
			drawTagTooltip(guiGraphics, this.hoveredSubset, mouseX, mouseY);
		} else if (this.hoveredElement != null) {
			drawElementTooltip(guiGraphics, this.hoveredElement, mouseX, mouseY);
		}
	}

	private void drawColumn(GuiGraphics guiGraphics, Font font, int columnIndex, Column column) {
		ImmutableRect2i area = column.area;
		int x = area.x();
		int y = area.y();
		int width = area.width();
		int height = area.height();
		guiGraphics.fill(x, y, x + width, y + height, COLUMN_BACKGROUND);

		int scrollbarWidth = 0;
		if (column.scrollbarVisible) {
			scrollbarWidth = SCROLLBAR_WIDTH;
		}
		int innerWidth = width - scrollbarWidth;
		List<IngredientSubset> children = column.subset.getChildren();
		List<IListElementInfo<?>> elements = column.subset.getElements();

		guiGraphics.enableScissor(x, y, x + width, y + height);
		int firstRow = Math.max(0, column.scrollOffset / SLOT_HEIGHT);
		int lastRow = Math.min(column.totalRows - 1, (column.scrollOffset + height - 1) / SLOT_HEIGHT);
		for (int row = firstRow; row <= lastRow; row++) {
			int rowY = y + row * SLOT_HEIGHT - column.scrollOffset;
			boolean rowHovered = columnIndex == this.hoveredColumnIndex && row == this.hoveredRow;
			if (row < column.tagCount) {
				IngredientSubset tag = children.get(row);
				int state = this.subsetManager.getState(tag);
				boolean enabled = state != SubsetManager.STATE_HIDDEN;
				boolean partiallyHidden = state == SubsetManager.STATE_PARTIAL;
				if (partiallyHidden) {
					guiGraphics.setColor(0.65F, 0.65F, 0.65F, 1.0F);
				}
				this.textures.getButtonForState(false, enabled, false)
					.draw(guiGraphics, x, rowY, innerWidth, SLOT_HEIGHT);
				if (partiallyHidden) {
					guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
				}
				int textColor;
				if (rowHovered) {
					textColor = TEXT_COLOR_HOVERED;
				} else if (state == SubsetManager.STATE_VISIBLE) {
					textColor = TEXT_COLOR_VISIBLE;
				} else {
					textColor = TEXT_COLOR_DIM;
				}
				if (partiallyHidden) {
					textColor = darkenColor(textColor, 0.65F);
				}
				Component displayName = tag.getDisplayName();
				int textY = rowY + (SLOT_HEIGHT - font.lineHeight) / 2;
				int textX = x + (innerWidth - font.width(displayName)) / 2;
				guiGraphics.drawString(font, displayName, textX, textY, textColor, false);
			} else {
				IListElementInfo<?> info = elements.get(row - column.tagCount);
				boolean hidden = this.subsetManager.isElementHidden(info);
				this.textures.getButtonForState(false, !hidden, rowHovered)
					.draw(guiGraphics, x, rowY, innerWidth, SLOT_HEIGHT);
				int iconX = x + (innerWidth - ICON_SIZE) / 2;
				renderElement(guiGraphics, info, iconX, rowY + 1);
			}
		}
		guiGraphics.disableScissor();

		if (column.scrollbarVisible) {
			drawScrollbar(guiGraphics, column, x + width - SCROLLBAR_WIDTH, y, height);
		}
	}

	private void drawScrollbar(GuiGraphics guiGraphics, Column column, int x, int areaY, int areaHeight) {
		guiGraphics.fill(x, areaY, x + SCROLLBAR_WIDTH, areaY + areaHeight, 0x80000000);
		int thumbHeight = Math.max(SLOT_HEIGHT, areaHeight * areaHeight / column.contentHeight);
		int thumbY = areaY;
		if (column.maxScroll > 0) {
			thumbY += (areaHeight - thumbHeight) * column.scrollOffset / column.maxScroll;
		}
		guiGraphics.fill(x + 1, thumbY + 1, x + SCROLLBAR_WIDTH - 1, thumbY + thumbHeight - 1, 0xFFC0C0C0);
	}

	private <T> void renderElement(GuiGraphics guiGraphics, IListElementInfo<T> info, int x, int y) {
		ITypedIngredient<T> typedIngredient = info.getTypedIngredient();
		IIngredientRenderer<T> ingredientRenderer = this.ingredientManager.getIngredientRenderer(typedIngredient.getType());
		SafeIngredientUtil.render(guiGraphics, ingredientRenderer, typedIngredient, x, y, IIngredientRenderContext.INGREDIENT);
	}

	private void drawTagTooltip(GuiGraphics guiGraphics, IngredientSubset tag, int mouseX, int mouseY) {
		JeiTooltip tooltip = new JeiTooltip();
		tooltip.add(tag.getDisplayName().copy().withStyle(ChatFormatting.WHITE));
		if (tag.getSearchText() != null) {
			tooltip.add(Component.translatable("jei.subsets.tag.search").withStyle(ChatFormatting.GRAY));
		}
		tooltip.add(Component.translatable("jei.subsets.tag.show").withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("jei.subsets.tag.hide").withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("jei.subsets.tag.onlythis").withStyle(ChatFormatting.GRAY));
		tooltip.draw(guiGraphics, mouseX, mouseY);
	}

	private <T> void drawElementTooltip(GuiGraphics guiGraphics, IListElementInfo<T> info, int mouseX, int mouseY) {
		JeiTooltip tooltip = new JeiTooltip();
		ITypedIngredient<T> typedIngredient = info.getTypedIngredient();
		IIngredientRenderer<T> ingredientRenderer = this.ingredientManager.getIngredientRenderer(typedIngredient.getType());
		SafeIngredientUtil.getRichTooltip(tooltip, this.ingredientManager, ingredientRenderer, typedIngredient);
		boolean hidden = this.subsetManager.isElementHidden(info);
		String hintKey;
		if (hidden) {
			hintKey = "jei.subsets.item.show";
		} else {
			hintKey = "jei.subsets.item.hide";
		}
		tooltip.add(Component.translatable(hintKey).withStyle(ChatFormatting.GRAY));
		tooltip.draw(guiGraphics, mouseX, mouseY);
	}

	private static final class Column {
		private final IngredientSubset subset;
		private final ImmutableRect2i area;
		private final int contentHeight;
		private final int scrollOffset;
		private final int maxScroll;
		private final boolean scrollbarVisible;
		private final int tagCount;
		private final int totalRows;

		private Column(
			IngredientSubset subset,
			ImmutableRect2i area,
			int contentHeight,
			int scrollOffset,
			int maxScroll,
			boolean scrollbarVisible,
			int tagCount,
			int totalRows
		) {
			this.subset = subset;
			this.area = area;
			this.contentHeight = contentHeight;
			this.scrollOffset = scrollOffset;
			this.maxScroll = maxScroll;
			this.scrollbarVisible = scrollbarVisible;
			this.tagCount = tagCount;
			this.totalRows = totalRows;
		}

		private int getRowIndex(double mouseY) {
			int row = (int) Math.floor((mouseY - this.area.y() + this.scrollOffset) / SLOT_HEIGHT);
			if (row < 0 || row >= this.totalRows) {
				return -1;
			}
			return row;
		}
	}
}
