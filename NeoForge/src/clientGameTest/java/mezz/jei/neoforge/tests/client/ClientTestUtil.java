package mezz.jei.neoforge.tests.client;

import mezz.jei.test.client.ClientTickWait;
import net.minecraft.client.Minecraft;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Phaser;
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
	private static final Duration CLIENT_TASK_TIMEOUT = Duration.ofSeconds(10);
	// Register only the client so signaling a tick never waits for the test worker.
	private static final Phaser CLIENT_TICKS = new Phaser(1);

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
		try {
			return awaitClientTask(task, timeout.toNanos());
		} catch (TimeoutException e) {
			throw new AssertionError("Timed out waiting for Minecraft client task", e);
		}
	}

	static void onClientTick() {
		CLIENT_TICKS.arrive();
	}

	public static void waitUntil(Predicate<Minecraft> condition, Duration timeout, Supplier<String> timeoutMessage) {
		if (Minecraft.getInstance().isSameThread()) {
			throw new IllegalStateException("Wait for client ticks from the test worker so the client can advance.");
		}
		long deadline = System.nanoTime() + timeout.toNanos();
		try {
			for (long remaining = timeout.toNanos(); remaining > 0; remaining = deadline - System.nanoTime()) {
				// Observe the phase first so a tick between sampling the condition and waiting can wake us.
				int phase = CLIENT_TICKS.getPhase();
				if (awaitClientTask(condition::test, remaining)) {
					return;
				}
				try (var ignored = new ClientTickWait()) {
					CLIENT_TICKS.awaitAdvanceInterruptibly(phase, deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
				}
			}
		} catch (TimeoutException e) {
			throw new AssertionError(timeoutMessage.get(), e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("Interrupted while waiting for client test condition", e);
		}
		throw new AssertionError(timeoutMessage.get());
	}

	private static <T> T awaitClientTask(Function<Minecraft, T> task, long timeoutNanos) throws TimeoutException {
		Minecraft minecraft = Minecraft.getInstance();
		FutureTask<T> future = new FutureTask<>(() -> task.apply(minecraft));
		minecraft.execute(future);
		try {
			return future.get(timeoutNanos, TimeUnit.NANOSECONDS);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof Error error) {
				throw error;
			}
			if (e.getCause() instanceof RuntimeException exception) {
				throw exception;
			}
			throw new AssertionError("Minecraft client task failed", e.getCause());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new AssertionError("Interrupted while waiting for Minecraft client task", e);
		} finally {
			// Cancel queued work so a timed-out action cannot change the next test's state.
			future.cancel(false);
		}
	}
}
