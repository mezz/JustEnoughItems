package mezz.jei.test.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InputConstants.class)
abstract class TestInputConstantsMixin {
	@Inject(
		method = {"grabMouse", "releaseMouse"},
		at = @At("HEAD"),
		cancellable = true
	)
	private static void preserveDesktopPointer(CallbackInfo callback) {
		// MouseHandler has already updated the game pointer. Both native calls warp the desktop pointer to the window center.
		callback.cancel();
	}
}
