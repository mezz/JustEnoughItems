package mezz.jei.test.client;

import java.util.concurrent.atomic.AtomicInteger;

/** Requests a client tick on each frame for the duration of a GameTest tick wait. */
public final class ClientTickWait implements AutoCloseable {
	private static final AtomicInteger WAITERS = new AtomicInteger();

	public ClientTickWait() {
		WAITERS.incrementAndGet();
	}

	public static boolean isWaiting() {
		return WAITERS.get() > 0;
	}

	@Override
	public void close() {
		WAITERS.decrementAndGet();
	}
}
