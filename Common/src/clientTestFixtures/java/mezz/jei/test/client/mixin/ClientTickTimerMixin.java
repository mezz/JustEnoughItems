package mezz.jei.test.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mezz.jei.test.client.ClientTickWait;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DeltaTracker.Timer.class)
abstract class ClientTickTimerMixin {
	@ModifyReturnValue(method = "advanceGameTime", at = @At("RETURN"))
	private int advanceWaitingTest(int scheduledTicks) {
		// Adjust the timer result here so Fabric's test runner observes the same tick count as the game loop.
		if (ClientTickWait.isWaiting()) {
			return Math.max(1, scheduledTicks);
		}
		return scheduledTicks;
	}
}
