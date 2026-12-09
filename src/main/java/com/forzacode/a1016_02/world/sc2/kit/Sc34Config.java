package com.forzacode.a1016_02.world.sc2.kit;

import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.annotations.SerializedName;

/**
 * {@code sections.sc34} (docs/SELF_CREATED_2_R4.md): round 4's numbers for when and where the places may stand, and (R4-1,
 * version 2) where and how fast an arrival may build. Keys opaque from the start (D-103). Read on the server thread into each {@link Snapshot} ({@link Snapshot#sites}); a
 * site keeps the class and the arrival hour it was decided with ({@link Decided.Decision}), whatever this says later. A
 * later default change adds a step to {@link #upgrade} with {@code ModConfig.Upgrades.keepOrNew} and raises
 * {@link #CURRENT}.
 * <p>
 * The tables are by {@link SizeClass}, in its order (small, medium, large, huge); a short or missing table reads as the
 * defaults ({@link #at}).
 */
public final class Sc34Config implements ModConfig.Versioned {
	public static final String SECTION = "sc34";
	public static final int CURRENT = 4;

	public int version = 0;
	/** The clock opens at this many played hours (and the stage at least Traces; D-126). */
	@SerializedName("a")
	public double openHours = 2.0;
	/** Each class's least distance from the world spawn and from the origin (blocks, to the nearest point of its box; D-128). */
	@SerializedName("b")
	public int[] minDistance = {600, 1000, 1800, 3000};
	/** Each class's earliest arrival hour (D-128). Medium 4 until version 3 (F3 after wave 2: 2.5). */
	@SerializedName("c")
	public double[] earliestHours = {2.0, 2.5, 8.0, 14.0};
	/** The far edge of each class's band (blocks from the spawn); its near edge is the class's least distance (D-129). */
	@SerializedName("d")
	public int[] bandFar = {1400, 2200, 3600, 5000};
	/**
	 * The arrival hour's spread over a site's hash and nearness (hours; {@link Sites#hour}). 26 in version 1 (the last
	 * sites at hour 28 to 40); 12 in version 2 (R4-1); 29 since version 3 (F3 after wave 2, with the shares below: far
	 * sites from the earliest hour to about 6 hours after it, the ones nearest home at 25 to 31 hours after it).
	 */
	@SerializedName("e")
	public double spreadHours = 29.0;
	/** The hash's share of the spread (0.65 until version 3). */
	@SerializedName("f")
	public double hashShare = 0.2;
	/** The nearness's share of the spread (1 at the band's near edge; 0.35 until version 3: D-129 weighs more since). */
	@SerializedName("g")
	public double nearShare = 0.8;
	/**
	 * True if a large site may wait for an arrival (the spike cleared them: ruling 9; true since version 2); false: one whose
	 * start chunk generates before its hour is refused for good. A huge one always is ({@link Sites#mayArrive}).
	 */
	@SerializedName("h")
	public boolean largeMayArrive = true;
	/** R4-1, D-130: at most one arrival per this many played hours ... */
	@SerializedName("i")
	public double rationHours = 2.0;
	/** ... and per this many in-game days. */
	@SerializedName("j")
	public double rationDays = 1.0;
	/** R4-1: a due site within this of a participant's travelled path first (blocks). */
	@SerializedName("k")
	public int pathRadius = 300;
	/** R4-1: the path of the last this many played hours. */
	@SerializedName("l")
	public double pathHours = 3.0;
	/**
	 * R4-1: with no arrival for this many played hours and none due near a path, a deferred one's hour is advanced (4 until
	 * version 3).
	 */
	@SerializedName("m")
	public double staleHours = 3.0;
	/** R4-1: the world's first arrival is forced between these two played hours (2.5 to 4 until version 3). */
	@SerializedName("n")
	public double[] firstArrival = {2.5, 3.5};
	/** R4-1 (version 2): no arrival with any player this near its box (blocks, across x and z). */
	@SerializedName("o")
	public int keepAway = 320;
	/** R4-1: nor with its box inside a player's view distance plus this (blocks). */
	@SerializedName("p")
	public int viewMargin = 32;
	/** R4-1: nor with a base this near its box (blocks). */
	@SerializedName("q")
	public int baseClear = 256;
	/** R4-1: refused for good if a player placed or dug a block in its box or this near it (blocks). */
	@SerializedName("r")
	public int playerBlockClear = 8;
	/**
	 * R4-1: refused for good if a chunk of its box has a vanilla inhabited time over this (ticks). 6 000 over the box and
	 * the ring round it until version 4 (FIX-R4-III, the review's item 12: 36 000, the box only).
	 */
	@SerializedName("s")
	public long inhabitedMax = 36_000;
	/**
	 * R4-1: once writing, a player this near its box gets the rest written as fast as {@code v} lets (blocks); or nearer
	 * than his view distance plus {@code p}, if that is farther (FIX-R4-III).
	 */
	@SerializedName("t")
	public int rushDistance = 192;
	/** R4-1: a chunk is written only in a tick whose previous tick ran under this (milliseconds, wall). */
	@SerializedName("u")
	public double writeTickMs = 30.0;
	/**
	 * After wave 2 (version 3): a rushed build (a player within {@code t}) writes chunks for this long a tick (milliseconds,
	 * wall; at least one chunk), so no tick of it passes about 50 ms of the server thread (R4-1 wrote every chunk left in
	 * one tick).
	 */
	@SerializedName("v")
	public double rushTickMs = 25.0;

	public static Sc34Config get() {
		return ModConfig.section(SECTION, Sc34Config.class, Sc34Config::new);
	}

	/** The value of a table for a class: the table's own, or the default's if the table is short or missing. */
	static int at(int[] table, int[] defaults, SizeClass size) {
		int i = size.ordinal();
		return table != null && i < table.length ? table[i] : defaults[i];
	}

	static double at(double[] table, double[] defaults, SizeClass size) {
		int i = size.ordinal();
		return table != null && i < table.length ? table[i] : defaults[i];
	}

	private static final Sc34Config DEFAULTS = new Sc34Config();

	/** The least distance from the spawn and the origin for this class (blocks). */
	public int minDistance(SizeClass size) {
		return at(minDistance, DEFAULTS.minDistance, size);
	}

	/** The earliest arrival hour of this class. */
	public double earliestHours(SizeClass size) {
		return at(earliestHours, DEFAULTS.earliestHours, size);
	}

	/** The far edge of this class's band (blocks from the spawn). */
	public int bandFar(SizeClass size) {
		return Math.max(minDistance(size) + 1, at(bandFar, DEFAULTS.bandFar, size));
	}

	@Override
	public boolean upgrade() {
		if (version >= CURRENT) {
			return false;
		}
		if (version >= 1 && version < 2) {
			// 1 to 2 (R4-1): large sites may arrive at runtime (ruling 9); the hours' spread to hold F3 (ruling 3).
			largeMayArrive = ModConfig.Upgrades.keepOrNew(largeMayArrive, false, true);
			spreadHours = ModConfig.Upgrades.keepOrNew(spreadHours, 26.0, 12.0);
		}
		if (version >= 1 && version < 3) {
			// 2 to 3 (FIX-R4-II): the hours' table re-tuned for F3 as re-targeted after wave 2 (met by hour 6 in half the
			// runs, the growth lasting past hour 15) and F4 at h 10.
			earliestHours = ModConfig.Upgrades.keepOrNew(earliestHours, new double[] {2.0, 4.0, 8.0, 14.0}, new double[] {2.0, 2.5, 8.0, 14.0});
			spreadHours = ModConfig.Upgrades.keepOrNew(spreadHours, 12.0, 29.0);
			hashShare = ModConfig.Upgrades.keepOrNew(hashShare, 0.65, 0.2);
			nearShare = ModConfig.Upgrades.keepOrNew(nearShare, 0.35, 0.8);
			staleHours = ModConfig.Upgrades.keepOrNew(staleHours, 4.0, 3.0);
			firstArrival = ModConfig.Upgrades.keepOrNew(firstArrival, new double[] {2.5, 4.0}, new double[] {2.5, 3.5});
		}
		if (version >= 1 && version < 4) {
			// 3 to 4 (FIX-R4-III, the review's item 12): the inhabited bound read over the box only, and higher.
			inhabitedMax = ModConfig.Upgrades.keepOrNew(inhabitedMax, 6_000L, 36_000L);
		}
		version = CURRENT;
		return true;
	}
}
