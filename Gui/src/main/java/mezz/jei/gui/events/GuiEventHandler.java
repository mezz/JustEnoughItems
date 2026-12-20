package mezz.jei.gui.events;

import com.mojang.blaze3d.systems.RenderSystem;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.runtime.IScreenHelper;
import mezz.jei.common.config.DebugConfig;
import mezz.jei.common.gui.JeiGuiColors;
import mezz.jei.common.gui.JeiGuiColors.GuiColor;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.common.platform.IPlatformScreenHelper;
import mezz.jei.common.platform.Services;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.common.util.RectDebugger;
import mezz.jei.common.input.IGuiInputLayer;
import mezz.jei.common.input.MouseUtil;
import mezz.jei.gui.input.GuiInputScene;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import mezz.jei.gui.overlay.subsets.SubsetOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class GuiEventHandler {
	private static final int MOUSE_OUTSIDE_SCREEN = -1;

	private final IngredientListOverlay ingredientListOverlay;
	private final IScreenHelper screenHelper;
	private final BookmarkOverlay bookmarkOverlay;
	private final SubsetOverlay subsetOverlay;
	private final List<IGuiInputLayer> inputLayers;
	private boolean drawnOnBackground;
	private final GuiInputScene inputScene;

	public GuiEventHandler(
		IScreenHelper screenHelper,
		BookmarkOverlay bookmarkOverlay,
		IngredientListOverlay ingredientListOverlay,
		SubsetOverlay subsetOverlay,
		GuiInputScene inputScene
	) {
		this.screenHelper = screenHelper;
		this.bookmarkOverlay = bookmarkOverlay;
		this.ingredientListOverlay = ingredientListOverlay;
		this.subsetOverlay = subsetOverlay;
		this.inputScene = inputScene;
		this.inputLayers = inputScene.getForegroundLayers();
	}

	public void onGuiInit(Screen screen) {
		subsetOverlay.onScreenChanged();
		Set<ImmutableRect2i> guiExclusionAreas = screenHelper.getGuiExclusionAreas(screen)
			.map(ImmutableRect2i::new)
			.collect(Collectors.toUnmodifiableSet());
		ingredientListOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.updateExclusionAreas(guiExclusionAreas)
			.update();
		bookmarkOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.updateExclusionAreas(guiExclusionAreas)
			.update();
	}

	public void onGuiOpen(Screen screen) {
		subsetOverlay.onScreenChanged();
		ingredientListOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.update();
		bookmarkOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.update();
	}

	public void onClientTick() {
		ingredientListOverlay.tick();
		bookmarkOverlay.tick();
	}

	/**
	 * Updates input layers before the screen can render its tooltip.
	 */
	public void updateForScreenRender(Screen screen, int mouseX, int mouseY) {
		updateOverlayProperties(screen);
		this.inputLayers.forEach(inputLayer -> inputLayer.update(mouseX, mouseY));
		this.inputScene.updateKeyboardFocus();
	}

	public void onDrawBackgroundPost(GuiGraphics guiGraphics) {
		drawnOnBackground = true;
		drawOverlays(guiGraphics, (int) MouseUtil.getX(), (int) MouseUtil.getY());
	}

	/**
	 * Draws JEI overlays above most ContainerScreen elements, but below the tooltips.
	 */
	public void onDrawForeground(AbstractContainerScreen<?> screen, GuiGraphics guiGraphics, int mouseX, int mouseY) {
		var poseStack = guiGraphics.pose();
		poseStack.pushPose();
		{
			IPlatformScreenHelper screenHelper = Services.PLATFORM.getScreenHelper();
			poseStack.translate(-screenHelper.getGuiLeft(screen), -screenHelper.getGuiTop(screen), 0);
			onDrawForegroundAtIdentity(guiGraphics, mouseX, mouseY);
		}
		poseStack.popPose();
	}

	public void onDrawForegroundAtIdentity(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		bookmarkOverlay.drawOnForeground(guiGraphics, mouseX, mouseY);
		ingredientListOverlay.drawOnForeground(guiGraphics, mouseX, mouseY);
	}

	public void onDrawScreenPost(Screen screen, GuiGraphics guiGraphics, int mouseX, int mouseY) {
		Minecraft minecraft = Minecraft.getInstance();

		boolean mouseOverInputLayer = this.inputLayers.stream()
			.anyMatch(inputLayer -> inputLayer.containsMouse(mouseX, mouseY));
		if (!drawnOnBackground) {
			drawOverlays(guiGraphics, mouseX, mouseY);
		}
		drawnOnBackground = false;

		if (!mouseOverInputLayer && screen instanceof AbstractContainerScreen<?> guiContainer) {
			IPlatformScreenHelper screenHelper = Services.PLATFORM.getScreenHelper();
			int guiLeft = screenHelper.getGuiLeft(guiContainer);
			int guiTop = screenHelper.getGuiTop(guiContainer);
			this.screenHelper.getGuiClickableArea(guiContainer, mouseX - guiLeft, mouseY - guiTop)
				.filter(IGuiClickableArea::isTooltipEnabled)
				.findFirst()
				.ifPresent(area -> {
					JeiTooltip tooltip = new JeiTooltip();
					area.getTooltip(tooltip);
					if (tooltip.isEmpty()) {
						tooltip.add(Component.translatable("jei.tooltip.show.recipes"));
					}
					tooltip.draw(guiGraphics, mouseX, mouseY);
				});
		}

		if (!mouseOverInputLayer || inputScene.getKeyboardTarget().isPresent()) {
			ingredientListOverlay.drawTooltips(minecraft, guiGraphics, mouseX, mouseY);
			bookmarkOverlay.drawTooltips(minecraft, guiGraphics, mouseX, mouseY);
		}

		for (int i = this.inputLayers.size() - 1; i >= 0; i--) {
			this.inputLayers.get(i).draw(guiGraphics, mouseX, mouseY);
		}

		if (DebugConfig.isDebugGuisEnabled()) {
			drawDebugInfoForScreen(screen, guiGraphics);
		}
	}

	private void drawOverlays(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		Minecraft minecraft = Minecraft.getInstance();

		boolean mouseOverInputLayer = this.inputLayers.stream()
			.anyMatch(inputLayer -> inputLayer.containsMouse(mouseX, mouseY));
		int overlayMouseX = mouseX;
		int overlayMouseY = mouseY;
		if (mouseOverInputLayer) {
			overlayMouseX = MOUSE_OUTSIDE_SCREEN;
			overlayMouseY = MOUSE_OUTSIDE_SCREEN;
		}

		ingredientListOverlay.drawScreen(minecraft, guiGraphics, overlayMouseX, overlayMouseY, minecraft.getFrameTime());
		bookmarkOverlay.drawScreen(minecraft, guiGraphics, overlayMouseX, overlayMouseY, minecraft.getFrameTime());
	}

	private void updateOverlayProperties(Screen screen) {
		Set<ImmutableRect2i> guiExclusionAreas = screenHelper.getGuiExclusionAreas(screen)
			.map(ImmutableRect2i::new)
			.collect(Collectors.toUnmodifiableSet());
		ingredientListOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.updateExclusionAreas(guiExclusionAreas)
			.update();
		bookmarkOverlay.getScreenPropertiesUpdater()
			.updateScreen(screen)
			.updateExclusionAreas(guiExclusionAreas)
			.update();
	}

	public boolean renderCompactPotionIndicators(AbstractContainerScreen<?> screen) {
		return ingredientListOverlay.shouldRenderCompactInventoryEffects(screen);
	}

	public boolean isMouseOverSubsetOverlay(int mouseX, int mouseY) {
		return subsetOverlay.containsMouse(mouseX, mouseY);
	}

	private void drawDebugInfoForScreen(Screen screen, GuiGraphics guiGraphics) {
		RectDebugger.INSTANCE.draw(guiGraphics);

		screenHelper.getGuiProperties(screen)
			.ifPresent(guiProperties -> {
				Set<Rect2i> guiExclusionAreas = screenHelper.getGuiExclusionAreas(screen)
					.collect(Collectors.toUnmodifiableSet());

				RenderSystem.disableDepthTest();

				// draw the gui exclusion areas
				for (Rect2i area : guiExclusionAreas) {
					guiGraphics.fill(
						RenderType.gui(),
						area.getX(),
						area.getY(),
						area.getX() + area.getWidth(),
						area.getY() + area.getHeight(),
						JeiGuiColors.getColor(GuiColor.DEBUG_GUI_EXCLUSION_AREA)
					);
				}

				// draw the gui area
				guiGraphics.fill(
					RenderType.gui(),
					guiProperties.getGuiLeft(),
					guiProperties.getGuiTop(),
					guiProperties.getGuiLeft() + guiProperties.getGuiXSize(),
					guiProperties.getGuiTop() + guiProperties.getGuiYSize(),
					JeiGuiColors.getColor(GuiColor.DEBUG_GUI_AREA)
				);

				RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
			});
	}
}
