package com.forzacode.a1016_02.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import com.forzacode.a1016_02.A1016_02;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The cost tests' budgets relative to the machine. The CPU budgets (VerifyScCostTests, VerifySc2CostTests,
 * VerifyV12DigTests) were written on the owner's Mac (Apple M5); a slower machine (GitHub's runners, about 3 to 4 times
 * slower for this work) spends more CPU time on the same code. So a fixed reference workload, made of the same kind of
 * work as the mod's per-tick code (allocation, hash maps and lists of positions, integer and double math, block state
 * checks), is timed once per JVM on the calling thread (the server thread) with {@link CpuClock}, and its ratio to the
 * Mac's time is the machine factor. A budget becomes {@code budget * max(1, factor)}: the same strictness everywhere, never
 * looser than the written budget on the Mac or anything faster.
 */
public final class CostBudget {
	/**
	 * The reference round's CPU time on the owner's Mac (Apple M5), in microseconds: in the cost shard's test server (fresh
	 * JVMs, other builds running, 2026-12-09) it measured 316 to 380. The constant is the top of that range, so the Mac's
	 * factor is at most 1.0 and its budgets are exactly the written ones; a slower machine gets proportionally more, a
	 * faster one never less than written. That makes CI a little stricter than the Mac, never looser.
	 */
	static final double MAC_REFERENCE_US = 380.0;
	/**
	 * Reference units in one timed round: about a third of a millisecond on the Mac, well above CpuClock's resolution, and
	 * short, so the low percentile of many rounds is the machine's speed for this thread, not a moment a busy machine slowed it.
	 */
	private static final int UNITS = 8;
	private static final int ROUNDS = 200;
	/**
	 * The warm-up (the JIT compiling the workload) runs at least {@link #WARM_MIN_NS}, then ends when the best round has not
	 * improved by 2% for {@link #PLATEAU} rounds, or after {@link #WARM_CAP_NS}.
	 */
	private static final long WARM_MIN_NS = 400_000_000L;
	private static final int PLATEAU = 40;
	private static final long WARM_CAP_NS = 1_500_000_000L;
	private static final BlockState[] STATES = {Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.AIR.defaultBlockState(),
			Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(),
			Blocks.TORCH.defaultBlockState()};

	private static double referenceUs = -1;
	/** Every round's result lands here, so the JIT cannot drop the work. */
	private static long sink;

	private CostBudget() {
	}

	/** The machine factor: this machine's reference time over the Mac's (measured on the first call, then cached). */
	public static synchronized double factor() {
		if (referenceUs < 0) {
			referenceUs = measure();
		}
		return referenceUs / MAC_REFERENCE_US;
	}

	/** A CPU-time budget on this machine: {@code budget * max(1, factor)}, in the budget's own unit. */
	public static double of(double budget) {
		return budget * Math.max(1.0, factor());
	}

	/** For a failure message: the machine factor and what it makes of the given budgets ({@code "machine factor 1.03, budgets 200 -> 206"}). */
	public static String note(double... budgets) {
		StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "machine factor %.2f (reference %.0f us, Mac %.0f us), budget%s ", factor(), referenceUs,
				MAC_REFERENCE_US, budgets.length == 1 ? "" : "s"));
		for (int i = 0; i < budgets.length; i++) {
			b.append(String.format(Locale.ROOT, "%s%s -> %s", i == 0 ? "" : ", ", num(budgets[i]), num(of(budgets[i]))));
		}
		return b.toString();
	}

	private static String num(double v) {
		return v == Math.rint(v) && Math.abs(v) < 1e9 ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.2f", v);
	}

	/** The reference: warmed up until it stops getting faster, then {@link #ROUNDS} rounds, their 5th percentile in us. */
	private static double measure() {
		long warmStart = CpuClock.nanos();
		long best = Long.MAX_VALUE;
		int since = 0;
		int warmRounds = 0;
		while ((since < PLATEAU || CpuClock.nanos() - warmStart < WARM_MIN_NS) && CpuClock.nanos() - warmStart < WARM_CAP_NS) {
			long t = round();
			warmRounds++;
			if (t < best * 0.98) {
				best = t;
				since = 0;
			} else {
				best = Math.min(best, t);
				since++;
			}
		}
		long warmNs = CpuClock.nanos() - warmStart;
		long[] rounds = new long[ROUNDS];
		for (int i = 0; i < ROUNDS; i++) {
			rounds[i] = round();
		}
		Arrays.sort(rounds);
		double us = rounds[ROUNDS / 20] / 1000.0;
		A1016_02.LOGGER.info(String.format(Locale.ROOT, "[verify] cost reference (%s, %s): %.1f us a round (min %.1f, median %.1f, max %.1f; warm-up %d rounds,"
				+ " %.0f ms); Mac %.1f us; machine factor %.3f", CpuClock.kind(), Thread.currentThread().getName(), us, rounds[0] / 1000.0,
				rounds[ROUNDS / 2] / 1000.0, rounds[ROUNDS - 1] / 1000.0, warmRounds, warmNs / 1e6, MAC_REFERENCE_US, us / MAC_REFERENCE_US));
		return us;
	}

	private static long round() {
		long t0 = CpuClock.nanos();
		long s = 0;
		for (int i = 0; i < UNITS; i++) {
			s += unit(i * 7919 + 17);
		}
		long t = CpuClock.nanos() - t0;
		sink += s;
		return t;
	}

	/** One unit of the reference: deterministic (fixed seeds; maps keyed on longs and positions, never on identity hashes). */
	private static long unit(int seed) {
		HashMap<Long, Integer> seen = new HashMap<>();
		List<BlockPos> list = new ArrayList<>();
		int x = seed;
		long sum = seed;
		for (int i = 0; i < 512; i++) {
			x = x * 1_103_515_245 + 12_345;
			BlockPos p = new BlockPos((x >> 8) & 63, (x >> 14) & 31, (x >> 20) & 63);
			list.add(p);
			seen.merge(p.asLong(), i, Integer::sum);
			BlockState state = STATES[(x >>> 29) & 7];
			if (state.isAir()) {
				sum += 1;
			} else if (state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)) {
				sum += 3;
			} else if (state.getFluidState().isEmpty()) {
				sum += 5;
			}
			BlockPos q = p.relative(Direction.from3DDataValue(i % 6));
			Integer near = seen.get(q.asLong());
			if (near != null) {
				sum += near;
			}
			double d = Math.sqrt(p.distSqr(q) + i) * Math.cos(i * 0.01) + Vec3.atCenterOf(p).distanceTo(Vec3.atCenterOf(q));
			sum += (long) (d * 1000.0);
		}
		list.sort((a, b) -> Long.compare(a.asLong(), b.asLong()));
		HashMap<BlockPos, Integer> counts = new HashMap<>();
		for (BlockPos p : list) {
			counts.merge(p.above(), 1, Integer::sum);
			sum = sum * 31 + p.hashCode();
		}
		return sum + counts.size();
	}
}
