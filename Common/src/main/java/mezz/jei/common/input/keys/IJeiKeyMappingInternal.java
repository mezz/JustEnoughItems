package mezz.jei.common.input.keys;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.sdl.SDLMouse;

import java.util.function.Consumer;

public interface IJeiKeyMappingInternal extends IJeiKeyMappingWithExtraModifiers {
	KeyMapping getKeyMapping();

	boolean isDown();

	IJeiKeyMappingInternal register(Consumer<KeyMapping> registerMethod);

	static boolean isKeyDown(InputConstants.Key key) {
		if (InputConstants.UNKNOWN.equals(key)) {
			return false;
		}

		return switch (key.getType()) {
			case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
			case MOUSE -> isMouseButtonDown(key.getValue());
		};
	}

	private static boolean isMouseButtonDown(int mouseButton) {
		int mask = switch (mouseButton) {
			case InputConstants.MOUSE_BUTTON_LEFT -> SDLMouse.SDL_BUTTON_LMASK;
			case InputConstants.MOUSE_BUTTON_MIDDLE -> SDLMouse.SDL_BUTTON_MMASK;
			case InputConstants.MOUSE_BUTTON_RIGHT -> SDLMouse.SDL_BUTTON_RMASK;
			default -> 0;
		};
		return mask != 0 && (SDLMouse.SDL_GetMouseState(null, null) & mask) != 0;
	}
}
