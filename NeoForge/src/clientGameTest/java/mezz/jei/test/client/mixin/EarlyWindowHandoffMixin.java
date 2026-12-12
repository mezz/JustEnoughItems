package mezz.jei.test.client.mixin;

import net.neoforged.neoforge.client.loading.earlydisplay.EarlyWindowHandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EarlyWindowHandoff.class)
abstract class EarlyWindowHandoffMixin {
	@Redirect(method = "completeWindowHandoff", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
	private static boolean keepWindowHidden(long handle) {
		// NeoForge shows the game window during handoff even when the early loading screen is disabled.
		return true;
	}
}
