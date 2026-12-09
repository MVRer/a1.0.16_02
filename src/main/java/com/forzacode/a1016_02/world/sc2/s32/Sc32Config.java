package com.forzacode.a1016_02.world.sc2.s32;

import com.forzacode.a1016_02.core.ModConfig;
import com.google.gson.annotations.SerializedName;

/**
 * {@code sections.sc32} (docs/SELF_CREATED_2_R3.md, 32; docs/SELF_CREATED_2_R4.md, "Crumbs v2"): how the lines of
 * feature 32 are laid and what its two runtime rules do. Keys opaque from the start (D-103). Read on the server thread;
 * worldgen reads the copy {@link S32} publishes. A line keeps the numbers it was fixed with ({@link CrumbLines}),
 * whatever this says later, so a line begun under version 1 is finished with version 1's numbers.
 * <p>
 * Version 2 (R4-C, D-131): one line a place at most ({@code a}), for a share of the places ({@code o}), from
 * {@code r} out to {@code c} from the sign; its crumbs {@code d} to {@code f} apart (most often {@code e}), up to
 * {@code p} across the line, a light on at most one in {@code q}. {@code g} and {@code h} are kept but unused (version
 * 1's tiers). A later default change adds a step to {@link #upgrade} with {@code ModConfig.Upgrades.keepOrNew} and
 * raises {@link #CURRENT}.
 */
public final class Sc32Config implements ModConfig.Versioned {
	public static final String SECTION = "sc32";
	public static final int CURRENT = 2;

	public int version = 0;
	/** Lines from each place (version 2: 0 or 1, toward the world spawn). */
	@SerializedName("a")
	public int linesPerPlace = 1;
	/** No crumb within this of the world spawn (blocks). */
	@SerializedName("b")
	public int spawnClear = 256;
	/** A line's last crumb is at most this far from its sign (blocks). */
	@SerializedName("c")
	public int lineMax = 480;
	/** The least spacing of two crumbs along the line (blocks; version 1: the near tier's spacing). */
	@SerializedName("d")
	public int minSpacing = 96;
	/** The spacing most often met (blocks; version 1: the mid tier's spacing). */
	@SerializedName("e")
	public int midSpacing = 120;
	/** The greatest spacing of two crumbs along the line (blocks; version 1: the far tier's spacing). */
	@SerializedName("f")
	public int maxSpacing = 144;
	/** Unused since version 2 (version 1: where the near tier ended). */
	@SerializedName("g")
	public int nearTo = 192;
	/** Unused since version 2 (version 1: where the mid tier ended). */
	@SerializedName("h")
	public int midTo = 384;
	/** 32b: everyone who has seen the crumb is at least this far from it (blocks). */
	@SerializedName("i")
	public int goneSeerAway = 96;
	/** 32b: a participant who has not seen it comes within this of it (blocks). */
	@SerializedName("j")
	public int goneNewcomerNear = 64;
	/** 32c: a far crumb is moved to at least this from the player's base (blocks) ... */
	@SerializedName("k")
	public int pullMin = 96;
	/** ... and at most this (blocks). */
	@SerializedName("l")
	public int pullMax = 160;
	/** 32c: at most this many crumbs moved from one line. */
	@SerializedName("m")
	public int pullPerLine = 4;
	/** 32c: never within this of any base (blocks). */
	@SerializedName("n")
	public int pullBaseClear = 64;
	/** The share of the places that have a line (0 to 1, a hash of the place). */
	@SerializedName("o")
	public double lineShare = 0.5;
	/** How far to either side of its line a crumb may stand (blocks). */
	@SerializedName("p")
	public int across = 12;
	/** A light on at most one crumb in this many, never on two running (2 or more). */
	@SerializedName("q")
	public int torchEvery = 3;
	/** No crumb nearer its sign than this (blocks). */
	@SerializedName("r")
	public int startAt = 96;

	public static Sc32Config get() {
		return ModConfig.section(SECTION, Sc32Config.class, Sc32Config::new);
	}

	/** A copy (worldgen keeps the one published, never the live section). */
	public Sc32Config copy() {
		Sc32Config c = new Sc32Config();
		c.version = version;
		c.linesPerPlace = linesPerPlace;
		c.spawnClear = spawnClear;
		c.lineMax = lineMax;
		c.minSpacing = minSpacing;
		c.midSpacing = midSpacing;
		c.maxSpacing = maxSpacing;
		c.nearTo = nearTo;
		c.midTo = midTo;
		c.goneSeerAway = goneSeerAway;
		c.goneNewcomerNear = goneNewcomerNear;
		c.pullMin = pullMin;
		c.pullMax = pullMax;
		c.pullPerLine = pullPerLine;
		c.pullBaseClear = pullBaseClear;
		c.lineShare = lineShare;
		c.across = across;
		c.torchEvery = torchEvery;
		c.startAt = startAt;
		return c;
	}

	@Override
	public boolean upgrade() {
		if (version >= CURRENT) {
			return false;
		}
		if (version >= 1 && version < 2) {
			// 1 to 2 (R4-C, D-131): one quiet line a place; d, e and f become the spacing's least, most often and greatest.
			Sc32Config d = new Sc32Config();
			linesPerPlace = ModConfig.Upgrades.keepOrNew(linesPerPlace, 3, d.linesPerPlace);
			lineMax = ModConfig.Upgrades.keepOrNew(lineMax, 640, d.lineMax);
			minSpacing = ModConfig.Upgrades.keepOrNew(minSpacing, 16, d.minSpacing);
			midSpacing = ModConfig.Upgrades.keepOrNew(midSpacing, 24, d.midSpacing);
			maxSpacing = ModConfig.Upgrades.keepOrNew(maxSpacing, 32, d.maxSpacing);
		}
		version = CURRENT;
		return true;
	}
}
