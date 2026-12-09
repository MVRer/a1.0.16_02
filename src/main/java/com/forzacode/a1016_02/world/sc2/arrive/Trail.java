package com.forzacode.a1016_02.world.sc2.arrive;

import com.forzacode.a1016_02.world.sc2.kit.Sites;

import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Where the participants have walked (docs/SELF_CREATED_2_R4.md, D-130, "Arrivals: Which"): a coarse trail of
 * {@value #CELL}-block cells of the overworld, each with the played hour it was last crossed and how many separate times
 * it was crossed (again only {@value #AGAIN} played hours or more after the last: where a participant walks again, an
 * arrival is met). Fed from the participants' positions every check ({@link #walk}: the cells between two samples too,
 * so a sprint or a ride leaves no gaps), cut to the last hours the scheduler reads ({@link #prune}) and kept small (at
 * most {@value #MAX_CELLS} cells, about 16 bytes each when saved). Plain data: the scheduler's rules and the F3 model read
 * it the same way. Not thread-safe (the server thread's).
 */
public final class Trail {
	/** A cell's side (blocks). */
	public static final int CELL = 64;
	/** The most cells kept; past it the oldest go first. */
	public static final int MAX_CELLS = 8_192;
	/** A jump longer than this between two samples is a teleport: only its ends are walked (blocks). */
	public static final int JUMP = 2_048;

	/** A cell crossed again this many played hours or more after its last crossing counts once more ({@link #again}). */
	public static final double AGAIN = 0.5;

	private final Long2DoubleOpenHashMap cells = new Long2DoubleOpenHashMap();
	/** How many separate times each cell was crossed (1 or more; a cell not here was crossed once). */
	private final Long2IntOpenHashMap crossings = new Long2IntOpenHashMap();

	public Trail() {
		cells.defaultReturnValue(Double.NaN);
		crossings.defaultReturnValue(1);
	}

	private static long key(int cx, int cz) {
		return (long) cx & 0xFFFFFFFFL | ((long) cz & 0xFFFFFFFFL) << 32;
	}

	private static int cx(long key) {
		return (int) key;
	}

	private static int cz(long key) {
		return (int) (key >>> 32);
	}

	/**
	 * Marks the cell of ({@code x}, {@code z}) crossed at {@code hour}: once more if its last crossing was {@value #AGAIN}
	 * played hours or more before.
	 */
	public void visit(int x, int z, double hour) {
		long k = key(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
		double before = cells.get(k);
		if (Double.isNaN(before)) {
			cells.put(k, hour);
			crossings.remove(k);
		} else if (before < hour) {
			if (hour - before >= AGAIN) {
				crossings.put(k, Math.min(1 << 20, crossings.get(k) + 1));
			}
			cells.put(k, hour);
		}
	}

	/**
	 * Marks the cells from ({@code x0}, {@code z0}) to ({@code x1}, {@code z1}) crossed at {@code hour} (a step of half a
	 * cell along the way); a jump longer than {@value #JUMP} marks only its end.
	 */
	public void walk(int x0, int z0, int x1, int z1, double hour) {
		double length = Math.hypot(x1 - x0, z1 - z0);
		if (length > JUMP) {
			visit(x1, z1, hour);
			return;
		}
		int steps = (int) Math.ceil(length / (CELL / 2.0));
		for (int i = 0; i <= steps; i++) {
			double t = steps == 0 ? 1 : i / (double) steps;
			visit((int) Math.round(x0 + (x1 - x0) * t), (int) Math.round(z0 + (z1 - z0) * t), hour);
		}
	}

	/** Forgets every cell last crossed before {@code since}, then the oldest past {@value #MAX_CELLS}. */
	public void prune(double since) {
		cells.long2DoubleEntrySet().removeIf(e -> e.getDoubleValue() < since);
		crossings.keySet().removeIf(k -> !cells.containsKey(k));
		while (cells.size() > MAX_CELLS) {
			long oldest = 0;
			double hour = Double.MAX_VALUE;
			for (Long2DoubleMap.Entry e : cells.long2DoubleEntrySet()) {
				if (e.getDoubleValue() < hour) {
					hour = e.getDoubleValue();
					oldest = e.getLongKey();
				}
			}
			cells.remove(oldest);
		}
	}

	/** The distance from the box to the nearest cell's centre crossed at {@code since} or later (MAX_VALUE if none). */
	public double distance(BoundingBox box, double since) {
		double best = Double.MAX_VALUE;
		for (Long2DoubleMap.Entry e : cells.long2DoubleEntrySet()) {
			if (e.getDoubleValue() < since) {
				continue;
			}
			long k = e.getLongKey();
			double d = Sites.distance(box, cx(k) * CELL + CELL / 2, cz(k) * CELL + CELL / 2);
			if (d < best) {
				best = d;
			}
		}
		return best;
	}

	/**
	 * True if a cell crossed at {@code since} or later has its centre within {@code radius} of the box (the same answer as
	 * {@code distance(box, since) <= radius}, reading only the cells that could be that near).
	 */
	public boolean near(BoundingBox box, double radius, double since) {
		return again(box, radius, since) > 0;
	}

	/**
	 * How often the participants walk near the box: the most separate crossings of a cell crossed at {@code since} or later
	 * whose centre is within {@code radius} of the box; 0 if none is ({@link #near} false). 1: walked once; 2 or more:
	 * walked again.
	 */
	public int again(BoundingBox box, double radius, double since) {
		if (cells.isEmpty()) {
			return 0;
		}
		int r = (int) Math.ceil(radius);
		int c0x = Math.floorDiv(box.minX() - r, CELL);
		int c1x = Math.floorDiv(box.maxX() + r, CELL);
		int c0z = Math.floorDiv(box.minZ() - r, CELL);
		int c1z = Math.floorDiv(box.maxZ() + r, CELL);
		int most = 0;
		if ((long) (c1x - c0x + 1) * (c1z - c0z + 1) > cells.size()) {
			for (Long2DoubleMap.Entry e : cells.long2DoubleEntrySet()) {
				long k = e.getLongKey();
				if (e.getDoubleValue() >= since && Sites.distance(box, cx(k) * CELL + CELL / 2, cz(k) * CELL + CELL / 2) <= radius) {
					most = Math.max(most, crossings.get(k));
				}
			}
			return most;
		}
		for (int cx = c0x; cx <= c1x; cx++) {
			for (int cz = c0z; cz <= c1z; cz++) {
				long k = key(cx, cz);
				double hour = cells.get(k);
				if (!Double.isNaN(hour) && hour >= since && Sites.distance(box, cx * CELL + CELL / 2, cz * CELL + CELL / 2) <= radius) {
					most = Math.max(most, crossings.get(k));
				}
			}
		}
		return most;
	}

	public int size() {
		return cells.size();
	}

	public boolean isEmpty() {
		return cells.isEmpty();
	}

	/** Forgets everything. */
	public void clear() {
		cells.clear();
		crossings.clear();
	}

	/**
	 * Saved: the cells' keys and, in the same order, their hours (as floats' bits in the low half of a long each) with
	 * their separate crossings in the high half (0, as R4-1 saved them: once).
	 */
	public long[][] save() {
		long[] keys = new long[cells.size()];
		long[] hours = new long[cells.size()];
		int i = 0;
		for (Long2DoubleMap.Entry e : cells.long2DoubleEntrySet()) {
			keys[i] = e.getLongKey();
			hours[i] = Float.floatToIntBits((float) e.getDoubleValue()) & 0xFFFFFFFFL | (long) crossings.get(e.getLongKey()) << 32;
			i++;
		}
		return new long[][] {keys, hours};
	}

	/** Loads what {@link #save} gave (a pair of arrays of one length; anything else is left out). */
	public static Trail load(long[] keys, long[] hours) {
		Trail t = new Trail();
		for (int i = 0; i < Math.min(keys.length, hours.length); i++) {
			t.cells.put(keys[i], Float.intBitsToFloat((int) hours[i]));
			int crossed = (int) (hours[i] >>> 32);
			if (crossed > 1) {
				t.crossings.put(keys[i], crossed);
			}
		}
		return t;
	}
}
