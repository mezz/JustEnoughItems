package mezz.jei.fabric.startup;

import mezz.jei.common.input.InputPhase;
import mezz.jei.common.input.UserInput;
import mezz.jei.fabric.events.JeiCharTypedEvents;
import mezz.jei.fabric.events.JeiScreenEvents;
import mezz.jei.gui.events.GuiEventHandler;
import mezz.jei.gui.input.ClientInputHandler;
import mezz.jei.gui.input.PinnedTooltipManager;
import mezz.jei.gui.startup.JeiEventHandlers;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;

public class EventRegistration {
	@Nullable
	private ClientInputHandler clientInputHandler;
	@Nullable
	private GuiEventHandler guiEventHandler;
	private boolean registered;

	public void setEventHandlers(JeiEventHandlers eventHandlers) {
		clear();
		clientInputHandler = eventHandlers.clientInputHandler();
		guiEventHandler = eventHandlers.guiEventHandler();
		if (!registered) {
			registerEvents();
			registered = true;
		}
	}

	private void registerEvents() {
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> registerScreenEvents(screen));
		JeiCharTypedEvents.BEFORE_CHAR_TYPED.register(this::beforeCharTyped);
		ScreenEvents.AFTER_INIT.register(this::afterInit);
		JeiScreenEvents.AFTER_RENDER_BACKGROUND.register(this::afterRenderBackground);
		JeiScreenEvents.DRAW_FOREGROUND.register(this::drawForeground);
		JeiScreenEvents.ALLOW_MOUSE_DRAG.register(this::allowMouseDrag);
		JeiScreenEvents.SHOULD_SUPPRESS_SLOT_HOVER.register(this::shouldSuppressSlotHover);
		ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
		JeiScreenEvents.ALLOW_TOOLTIP.register(this::allowTooltip);
	}

	private void registerScreenEvents(Screen screen) {
		if (guiEventHandler == null) {
			return;
		}

		ScreenKeyboardEvents.allowKeyPress(screen).register(this::allowKeyPress);
		ScreenKeyboardEvents.allowKeyRelease(screen).register(this::allowKeyRelease);
		ScreenMouseEvents.allowMouseClick(screen).register(this::allowMouseClick);
		ScreenMouseEvents.allowMouseRelease(screen).register(this::allowMouseRelease);
		ScreenMouseEvents.allowMouseScroll(screen).register(this::allowMouseScroll);
		ScreenEvents.afterRender(screen).register(this::afterRender);
		ScreenEvents.afterTick(screen).register(this::afterTick);
		ScreenEvents.remove(screen).register(removed -> {
			if (clientInputHandler != null) {
				clientInputHandler.onGuiChanged();
			}
		});
		ScreenEvents.beforeRender(screen).register(this::beforeRender);
	}

	private void beforeRender(Screen screen, GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		if (guiEventHandler != null) {
			guiEventHandler.updateForScreenRender(screen, mouseX, mouseY);
		}
	}

	private boolean allowTooltip(GuiGraphics guiGraphics) {
		return guiEventHandler == null || !PinnedTooltipManager.shouldSuppressExternalTooltip();
	}

	private boolean allowMouseClick(Screen screen, double mouseX, double mouseY, int button) {
		if (clientInputHandler == null) {
			return true;
		}
		return UserInput.fromVanilla(mouseX, mouseY, button, InputPhase.PRESS)
			.map(input -> !clientInputHandler.onGuiMouseClicked(screen, input))
			.orElse(true);
	}

	private boolean allowMouseRelease(Screen screen, double mouseX, double mouseY, int button) {
		if (clientInputHandler == null) {
			return true;
		}
		return UserInput.fromVanilla(mouseX, mouseY, button, InputPhase.RELEASE)
			.map(input -> !clientInputHandler.onGuiMouseReleased(screen, input))
			.orElse(true);
	}

	private boolean allowKeyPress(Screen screen, int key, int scancode, int modifiers) {
		if (clientInputHandler == null) {
			return true;
		}
		UserInput userInput = UserInput.fromVanilla(key, scancode, modifiers);
		return !clientInputHandler.onKeyboardKeyPressedPre(screen, userInput);
	}

	private boolean allowKeyRelease(Screen screen, int key, int scancode, int modifiers) {
		if (clientInputHandler != null) {
			clientInputHandler.onKeyboardKeyReleased(key, scancode);
		}
		return true;
	}

	private boolean allowMouseScroll(Screen screen, double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (clientInputHandler == null) {
			return true;
		}
		return !clientInputHandler.onGuiMouseScroll(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	private boolean allowMouseDrag(Screen screen, double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (clientInputHandler == null) {
			return true;
		}
		return !clientInputHandler.onGuiMouseDragged(screen, mouseX, mouseY, button, dragX, dragY);
	}

	private boolean shouldSuppressSlotHover(AbstractContainerScreen<?> screen, int mouseX, int mouseY) {
		return guiEventHandler != null && guiEventHandler.isMouseOverSubsetOverlay(mouseX, mouseY);
	}

	private void afterRender(Screen screen, GuiGraphics guiGraphics, int mouseX, int mouseY, float tickDelta) {
		if (guiEventHandler != null) {
			guiEventHandler.onDrawScreenPost(screen, guiGraphics, mouseX, mouseY);
		}
	}

	private void afterRenderBackground(GuiGraphics guiGraphics) {
		if (guiEventHandler != null) {
			guiEventHandler.onDrawBackgroundPost(guiGraphics);
		}
	}

	private void afterTick(Screen screen) {
		if (guiEventHandler != null) {
			guiEventHandler.onClientTick();
		}
	}

	private boolean beforeCharTyped(GuiEventListener guiEventListener, char codepoint, int modifiers) {
		if (clientInputHandler != null && guiEventListener instanceof Screen screen) {
			return clientInputHandler.onKeyboardCharTypedPre(screen, codepoint, modifiers);
		}
		return false;
	}

	private void afterInit(Minecraft client, Screen screen, int scaledWidth, int scaledHeight) {
		if (clientInputHandler != null) {
			clientInputHandler.onGuiChanged();
		}
		if (guiEventHandler != null) {
			guiEventHandler.onGuiInit(screen);
			guiEventHandler.onGuiOpen(screen);
		}
	}

	private void drawForeground(AbstractContainerScreen<?> screen, GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (guiEventHandler != null) {
			guiEventHandler.onDrawForeground(screen, guiGraphics, mouseX, mouseY);
		}
	}

	private void onStartTick(Minecraft client) {
		if (guiEventHandler != null) {
			guiEventHandler.onClientTick();
		}
	}

	public void clear() {
		if (clientInputHandler != null) {
			clientInputHandler.onGuiChanged();
		}
		this.clientInputHandler = null;
		this.guiEventHandler = null;
	}
}
