package mezz.jei.test.client;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;

public final class BackgroundWindowTest {
	private BackgroundWindowTest() {
	}

	public static void assertDesktopInputReleased(Minecraft client) {
		long window = client.getWindow().handle();
		long flags = SDLVideo.SDL_GetWindowFlags(window);
		long backgroundFlags = SDLVideo.SDL_WINDOW_HIDDEN | SDLVideo.SDL_WINDOW_NOT_FOCUSABLE;
		if ((flags & backgroundFlags) != backgroundFlags || (flags & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0) {
			throw new AssertionError("Expected a hidden, non-focusable SDL window without desktop focus, got flags 0x" + Long.toHexString(flags));
		}
		if (SDLVideo.SDL_GetWindowMouseGrab(window) || SDLMouse.SDL_GetWindowRelativeMouseMode(window)) {
			throw new AssertionError("The client GameTest window captured the desktop mouse.");
		}
	}
}
