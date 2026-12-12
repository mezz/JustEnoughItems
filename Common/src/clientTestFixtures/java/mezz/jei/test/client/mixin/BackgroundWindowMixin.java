package mezz.jei.test.client.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Window.class)
abstract class BackgroundWindowMixin {
	@ModifyArg(method = "createWindow", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"), index = 3)
	private long createBackgroundWindow(long flags) {
		return flags | SDLVideo.SDL_WINDOW_HIDDEN | SDLVideo.SDL_WINDOW_NOT_FOCUSABLE;
	}

	@Redirect(method = "show", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
	private boolean keepWindowHidden(long handle) {
		// Skip the native show request so Minecraft can finish setting up the framebuffer in the background.
		return true;
	}

	@Inject(
		method = "isFocused",
		at = @At("HEAD"),
		cancellable = true
	)
	private void keepTestInputActive(CallbackInfoReturnable<Boolean> callback) {
		// Minecraft needs logical focus to run its input handlers while another application has desktop focus.
		callback.setReturnValue(true);
	}

	@Inject(
		method = {"updateWindowMouseGrab", "selectCursor"},
		at = @At("HEAD"),
		cancellable = true
	)
	private void preserveDesktopPointer(CallbackInfo callback) {
		callback.cancel();
	}
}
