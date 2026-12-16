package io.github.jose76tron.obsessedknocker.util;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Tiny server-tick scheduler, the equivalent of system.run / system.runTimeout from the Bedrock script.
 * Time base is the server tick counter (transient tasks do not need to survive restarts).
 */
public final class KnockerScheduler {
	private record Task(long executeAt, Runnable action) {
	}

	private static final List<Task> TASKS = new ArrayList<>();
	private static long currentTick = 0L;

	private KnockerScheduler() {
	}

	public static void run(long serverTick, int delayTicks, Runnable action) {
		currentTick = serverTick;
		long at = serverTick + Math.max(1, delayTicks);
		TASKS.add(new Task(at, action));
	}

	public static void runNext(long serverTick, Runnable action) {
		run(serverTick, 1, action);
	}

	public static void tick(long serverTick) {
		currentTick = serverTick;
		if (TASKS.isEmpty()) {
			return;
		}
		Iterator<Task> it = TASKS.iterator();
		List<Runnable> due = new ArrayList<>();
		while (it.hasNext()) {
			Task task = it.next();
			if (task.executeAt() <= currentTick) {
				due.add(task.action());
				it.remove();
			}
		}
		for (Runnable r : due) {
			try {
				r.run();
			} catch (Exception ignored) {
			}
		}
	}

	public static long now() {
		return currentTick;
	}

	public static void clear() {
		TASKS.clear();
	}
}
