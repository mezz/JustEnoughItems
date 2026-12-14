package mezz.jei.neoforge.chat;

import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.common.gui.JeiTooltip.TooltipRenderData;
import mezz.jei.common.platform.Services;
import mezz.jei.gui.chat.ChatIngredientTooltip;
import mezz.jei.gui.chat.ChatIngredientTooltip.IngredientTooltipData;
import mezz.jei.neoforge.events.PermanentEventSubscriptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

import java.util.Optional;

public final class JeiChatTooltipEventHandler {
	private static boolean renderingJeiChatTooltip;

	private JeiChatTooltipEventHandler() {
	}

	public static void register(PermanentEventSubscriptions subscriptions) {
		subscriptions.register(RenderTooltipEvent.Pre.class, JeiChatTooltipEventHandler::onRenderTooltipPre);
	}

	private static void onRenderTooltipPre(RenderTooltipEvent.Pre event) {
		if (renderingJeiChatTooltip) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		Screen screen = minecraft.gui.screen();
		Optional<IngredientTooltipData<?>> optionalTooltipData = ChatIngredientTooltip.getTooltipForHoveredChatLink(
			screen,
			event.getX(),
			event.getY()
		);
		if (optionalTooltipData.isEmpty()) {
			return;
		}

		IngredientTooltipData<?> tooltipData = optionalTooltipData.get();
		if (renderJeiChatTooltip(event, tooltipData)) {
			event.setCanceled(true);
		}
	}

	private static <T> boolean renderJeiChatTooltip(RenderTooltipEvent.Pre event, IngredientTooltipData<T> tooltipData) {
		JeiTooltip tooltip = tooltipData.tooltip();
		TooltipRenderData renderData = tooltip.prepareForIngredientTooltip(
			tooltipData.typedIngredient(),
			tooltipData.ingredientRenderer(),
			tooltipData.ingredientManager()
		);
		if (tooltip.isEmpty()) {
			return false;
		}

		renderingJeiChatTooltip = true;
		try {
			return Services.PLATFORM.getRenderHelper().renderTooltip(
				event.getGraphics(), tooltip.getLines(), event.getX(), event.getY(),
				renderData.font(), renderData.itemStack(), event.getTooltipPositioner()
			);
		} finally {
			renderingJeiChatTooltip = false;
		}
	}
}
