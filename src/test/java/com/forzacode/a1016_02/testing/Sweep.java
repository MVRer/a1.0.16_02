package com.forzacode.a1016_02.testing;

import java.util.SplittableRandom;
import java.util.function.Consumer;

/**
 * Property checks for the unit layer, deterministic: the same inputs on every run and every machine (a fixed seed), so a
 * failure always reproduces. The failing case is named in the assertion error.
 */
public final class Sweep {
	private Sweep() {
	}

	/** Runs {@code check} on {@code tries} pseudo-random longs drawn from {@code seed}, plus the edge values. */
	public static void longs(long seed, int tries, Consumer<Long> check) {
		long[] edges = {0L, 1L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE};
		for (long e : edges) {
			run(e, check);
		}
		SplittableRandom r = new SplittableRandom(seed);
		for (int i = 0; i < tries; i++) {
			run(r.nextLong(), check);
		}
	}

	private static <T> void run(T value, Consumer<T> check) {
		try {
			check.accept(value);
		} catch (AssertionError e) {
			throw new AssertionError("case " + value + ": " + e.getMessage(), e);
		}
	}
}
