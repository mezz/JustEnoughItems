package mezz.jei.common.input;

import net.minecraft.client.Minecraft;

public final class MouseUtil {
	public static double getX() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
	}

	public static double getY() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
	}
}
