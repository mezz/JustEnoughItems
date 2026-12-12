package mezz.jei.fabric.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Waits for the current screen to extract a new frame after a test changes its state. */
@SuppressWarnings("UnstableApiUsage")
final class ScreenRenderTracker {
	// Fabric replaces the event when a screen is initialized. Keep one listener per event
	// so repeated waits share the counter and closed screens can be collected.
	private static final Map<Event<ScreenEvents.AfterExtract>, ScreenRenderTracker> trackers = new WeakHashMap<>();
	private int frame;

	private ScreenRenderTracker(Event<ScreenEvents.AfterExtract> event) {
		event.register((screen, graphics) -> frame++);
	}

	static void awaitNextFrame(ClientGameTestContext context) {
		Predicate<Minecraft> rendered = context.computeOnClient(client -> {
			var event = ScreenEvents.afterExtract(Objects.requireNonNull(client.gui.screen()));
			var tracker = trackers.computeIfAbsent(event, ScreenRenderTracker::new);
			int previous = tracker.frame;
			return ignored -> tracker.frame != previous;
		});
		JeiFabricClientGameTestAssertions.waitForAsync(context, rendered, "The screen did not extract another frame");
	}
}
