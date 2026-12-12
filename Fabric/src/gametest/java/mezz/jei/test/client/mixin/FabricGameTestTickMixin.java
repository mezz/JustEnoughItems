package mezz.jei.test.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mezz.jei.test.client.ClientTickWait;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ThreadingImpl.class, remap = false)
abstract class FabricGameTestTickMixin {
	@WrapMethod(method = "runTick")
	private static void requestClientTick(Operation<Void> original) {
		// Fabric funnels single-tick, multi-tick, and condition waits through this handoff to the game loop.
		try (var ignored = new ClientTickWait()) {
			original.call();
		}
	}
}
