package com.forzacode.a1016_02.core;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;

/**
 * The clock of the cost tests' budgets: the calling thread's CPU time. It counts what the measured code itself spends on
 * the server thread, the same work the budgets were written for, without the time a busy machine (several builds and
 * test servers at once) keeps the thread waiting for a core, which wall time also counts. The budgets stay as they are.
 * Where the JVM cannot read a thread's CPU time it falls back to wall time. Its resolution can be as coarse as 1 us, so
 * a test reads it around a whole loop or tick, never around one sub-microsecond call.
 */
public final class CpuClock {
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	private static final boolean CPU = enable();

	private CpuClock() {
	}

	private static boolean enable() {
		try {
			if (!THREADS.isCurrentThreadCpuTimeSupported()) {
				return false;
			}
			if (!THREADS.isThreadCpuTimeEnabled()) {
				THREADS.setThreadCpuTimeEnabled(true);
			}
			return THREADS.getCurrentThreadCpuTime() >= 0;
		} catch (UnsupportedOperationException | SecurityException e) {
			return false;
		}
	}

	/** Nanoseconds of the calling thread's CPU time (wall time where that cannot be read); only differences mean anything. */
	public static long nanos() {
		return CPU ? THREADS.getCurrentThreadCpuTime() : System.nanoTime();
	}

	/** What {@link #nanos()} measures, for the tests' log lines. */
	public static String kind() {
		return CPU ? "thread CPU time" : "wall time";
	}
}
