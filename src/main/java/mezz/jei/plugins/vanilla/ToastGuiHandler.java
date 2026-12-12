package mezz.jei.plugins.vanilla;

import java.awt.Rectangle;
import java.util.Collection;
import java.util.Collections;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.toasts.GuiToast;

import mezz.jei.api.gui.IGlobalGuiHandler;
import mezz.jei.config.Config;

class ToastGuiHandler implements IGlobalGuiHandler {
	private static final int TOAST_WIDTH = 160;
	private static final int TOAST_HEIGHT = 32;

	/**
	 * Modeled after {@link GuiToast#drawToast(ScaledResolution)}
	 */
	@Override
	public Collection<Rectangle> getGuiExtraAreas() {
		if (!Config.isToastReflowEnabled()) {
			return Collections.emptyList();
		}

		Minecraft minecraft = Minecraft.getMinecraft();
		// General render slots, null for invisible ones
		Object[] slots = minecraft.getToastGui().visible;
		int visibleSlots = 0;
		for (int i = 0; i < slots.length; i++) {
			if (slots[i] != null) {
				visibleSlots = i + 1;
			}
		}
		if (visibleSlots == 0) {
			return Collections.emptyList();
		}

		ScaledResolution resolution = new ScaledResolution(minecraft);
		int screenWidth = resolution.getScaledWidth();
		Rectangle area = new Rectangle(screenWidth - TOAST_WIDTH, 0, TOAST_WIDTH, visibleSlots * TOAST_HEIGHT);
		return Collections.singletonList(area);
	}
}
