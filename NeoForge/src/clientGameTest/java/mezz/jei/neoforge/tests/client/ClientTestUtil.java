package mezz.jei.neoforge.tests.client;

import mezz.jei.test.client.ClientTickWait;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Helpers for coordinating assertions with the Minecraft render thread.
 */
final class ClientTestUtil {
	private static final int NO_TICK_LIMIT = 0;
	private static final Duration CLIENT_TASK_TIMEOUT = Duration.ofSeconds(10);

	private ClientTestUtil() {

	}

	public static void runOnClient(Consumer<Minecraft> task) {
		runOnClient(task, CLIENT_TASK_TIMEOUT);
	}

	public static void runOnClient(Consumer<Minecraft> task, Duration timeout) {
		computeOnClient(client -> {
			task.accept(client);
			return 0;
		}, timeout);
	}

	public static <T> T computeOnClient(Function<Minecraft, T> task) {
		return computeOnClient(task, CLIENT_TASK_TIMEOUT);
	}

	public static <T> T computeOnClient(Function<Minecraft, T> task, Duration timeout) {
		Minecraft client = Minecraft.getInstance();
		FutureTask<T> future = new FutureTask<>(() -> task.apply(client));
		client.execute(future);
		return await(future, timeout, () -> "Timed out waiting for Minecraft client task");
	}

	static void waitForTicks(Predicate<Minecraft> condition, int maxTicks, String message) {
		if (maxTicks < 1) {
			throw new IllegalArgumentException("Expected a positive client tick limit");
		}
		if (!await(sampleOnClientTicks(condition, maxTicks), null, () -> message)) {
			throw new AssertionError(message + " after " + maxTicks + " client ticks");
		}
	}

	static void waitForAsync(Predicate<Minecraft> condition, Duration timeout, Supplier<String> timeoutMessage) {
		await(sampleOnClientTicks(condition, NO_TICK_LIMIT), timeout, timeoutMessage);
	}

	private static CompletableFuture<Boolean> sampleOnClientTicks(Predicate<Minecraft> condition, int maxTicks) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread()) {
			throw new IllegalStateException("Wait for client ticks from the test worker so the client can advance.");
		}
		var result = new CompletableFuture<Boolean>();
		Consumer<ClientTickEvent.Post> listener = new Consumer<>() {
			private int ticksLeft = maxTicks;

			@Override
			public void accept(ClientTickEvent.Post event) {
				if (result.isDone()) {
					return;
				}
				try {
					if (condition.test(client)) {
						result.complete(true);
					} else if (ticksLeft > 0 && --ticksLeft == 0) {
						result.complete(false);
					}
				} catch (Throwable failure) {
					result.completeExceptionally(failure);
				}
			}
		};

		// Install the listener in the same client task as the first sample so no tick falls between them.
		client.execute(() -> {
			if (result.isDone()) {
				return;
			}
			try {
				if (condition.test(client)) {
					result.complete(true);
					return;
				}
				NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientTickEvent.Post.class, listener);
				var tickWait = new ClientTickWait();
				result.whenComplete((matched, failure) -> {
					tickWait.close();
					client.execute(() -> NeoForge.EVENT_BUS.unregister(listener));
				});
			} catch (Throwable failure) {
				result.completeExceptionally(failure);
			}
		});

		return result;
	}

	private static <T> T await(Future<T> future, @Nullable Duration timeout, Supplier<String> timeoutMessage) {
		try {
			if (timeout == null) {
				return future.get();
			}
			return future.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
		} catch (TimeoutException e) {
			// Cancel queued actions and tick listeners before collecting diagnostics for a failed wait.
			future.cancel(false);
			throw new AssertionError(timeoutMessage.get(), e);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof Error error) {
				throw error;
			}
			if (e.getCause() instanceof RuntimeException exception) {
				throw exception;
			}
			throw new AssertionError("Minecraft client task failed", e.getCause());
		} catch (InterruptedException e) {
			future.cancel(false);
			Thread.currentThread().interrupt();
			throw new AssertionError("Interrupted while waiting for Minecraft client task", e);
		}
	}
}
