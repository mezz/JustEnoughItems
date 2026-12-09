package mezz.jei.library.plugins.vanilla.gui;

import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.common.platform.IPlatformScreenHelper;
import mezz.jei.common.platform.Services;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.RecipeBookMenu;

import java.util.ArrayList;
import java.util.List;

public class RecipeBookGuiHandler<C extends RecipeBookMenu, T extends AbstractRecipeBookScreen<C>> implements IGuiContainerHandler<T> {
	@Override
	public List<Rect2i> getGuiExtraAreas(T containerScreen) {
		IPlatformScreenHelper screenHelper = Services.PLATFORM.getScreenHelper();
		RecipeBookComponent<?> guiRecipeBook = screenHelper.getRecipeBookComponent(containerScreen);
		if (!guiRecipeBook.isVisible()) {
			return List.of();
		}

		List<Rect2i> extraAreas = new ArrayList<>();
		extraAreas.add(new Rect2i(guiRecipeBook.getX(), guiRecipeBook.getY(), guiRecipeBook.getWidth(), guiRecipeBook.getHeight()));
		for (var child : guiRecipeBook.children()) {
			if (child instanceof TabNavigationBar tabBar && tabBar.isVisible()) {
				for (var button : tabBar.children()) {
					if (button instanceof AbstractWidget tab && tab.isVisible()) {
						extraAreas.add(new Rect2i(tab.getX(), tab.getY(), tab.getWidth(), tab.getHeight()));
					}
				}
			}
		}
		return extraAreas;
	}
}
