package mezz.jei.test.client.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class TestMouseHandlerMixin {
	@Inject(
		method = "resyncMousePosition",
		at = @At("HEAD"),
		cancellable = true
	)
	private void keepTestPointerPosition(CallbackInfo callback) {
		// Resizing the framebuffer must preserve synthetic input coordinates even when the desktop pointer moves.
		callback.cancel();
	}
}
