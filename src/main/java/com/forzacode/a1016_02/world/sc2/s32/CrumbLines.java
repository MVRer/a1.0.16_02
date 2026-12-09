package com.forzacode.a1016_02.world.sc2.s32;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * Feature 32's lines: where they run and where each crumb stands before its footing is looked for. Pure geometry, any
 * thread.
 * <p>
 * <b>New lines</b> (layout version {@value #SPARSE}: docs/SELF_CREATED_2_R4.md, "Crumbs v2", D-131): at most one a
 * place, for a share of the places (a hash of the place's seed, config {@code o}), from the place's sign point toward the
 * world spawn; 19 gets none. It stops {@value #STOP_MARGIN} short of another place's box and where it first comes within
 * {@code b} of the world spawn, at {@code c} from the sign at most, is cut where its crumbs could no longer be followed
 * over the land (the {@link Model}), and is dropped with fewer than {@value #MIN_CRUMBS} crumbs. Its crumbs are the far
 * tier's things only: the first past {@code r} (plus the footing's room), the next ones {@code d} to {@code f} apart
 * along the line (most often {@code e}, a hash; the footing's room kept inside those bounds), each up to {@code p} to
 * one side of it; a light on at most one in {@code q} (never two running).
 * <p>
 * <b>Round 3's lines</b> (versions 1 and 2, docs/SELF_CREATED_2_R3.md, "32", "Lines") are no longer laid out, but a line
 * fixed in a world with one of them is finished as begun (D-117): near crumbs every {@code d} from {@value #FIRST} to
 * {@code g}, mid every {@code e} to {@code h} (both dead straight), then far ones every {@code f} give or take
 * {@value #FAR_WOBBLE}, up to {@value #FAR_ACROSS} to either side, all by the numbers fixed with the line. A crumb inside
 * its own place's box is left out (the place stands there).
 */
public final class CrumbLines {
	/**
	 * The layout's and the shapes' version new lines take (R12-2): a fixed line keeps the one it was fixed with. 2 (FIX-R3-C,
	 * R3A-7): each crumb takes the highest footing among its shifts ({@link CrumbFooting#RISES_FROM}), a far one along up to
	 * {@value CrumbFooting#FAR_SHIFT}, and every second mid crumb is crowned. 3 ({@link #SPARSE}): round 4's quiet line.
	 */
	public static final int VERSION = 3;
	/**
	 * From this version (R4-C; what docs/SELF_CREATED_2_R4.md calls "line version 2", round 3's two being 1 and 2 here):
	 * one line, the far things alone, {@code d} to {@code f} apart, no glowstone, no dead ground, no canopy cut, no pillar
	 * in water, the first footing that holds within {@value CrumbFooting#SHIFT} along.
	 */
	public static final int SPARSE = 3;
	/** Version 3: the first crumb stands up to this much past {@code r} plus the footing's room (a hash). */
	public static final int FIRST_JITTER = 16;
	/** Version 3: a line with fewer crumbs than this is dropped (one odd block leads nowhere). */
	public static final int MIN_CRUMBS = 2;
	/** Round 3: the first crumb's distance from the sign (under it the place's own sign shows). */
	public static final int FIRST = 64;
	/** Round 3: a line shorter than this was dropped. */
	public static final int MIN_LENGTH = 128;
	/** A far crumb's spacing varies this much either way. */
	public static final int FAR_WOBBLE = 8;
	/** Version 2: the far tier closer (FIX-R3-C, the sight on real land), its wobble halved so two far crumbs do not bunch. */
	public static final int FAR_WOBBLE_V2 = 4;
	/** A far crumb stands up to this far to either side of the line. */
	public static final int FAR_ACROSS = 6;
	/** A line stops this short of another place's box. */
	public static final int STOP_MARGIN = 16;
	/** A crumb this near its own place's box is left out. */
	public static final int OWN_MARGIN = 4;
	/** The step a line is walked in for its stops. */
	static final int STEP = 4;
	/** 19's lines are this long. */
	public static final int WALL_LINE = 512;

	private CrumbLines() {
	}

	/** Round 3's tiers as it shipped them (near to, mid to, near, mid and far spacing): its exhibits and tests. */
	public static int[] round3Tiers() {
		return new int[] {192, 384, 16, 24, 32};
	}

	public enum Tier {
		NEAR, MID, FAR
	}

	/**
	 * Where lines start.
	 *
	 * @param kind  the place's kind id ({@code s16}, {@code s16d}, {@code s17}, {@code s18}, {@code s19}, {@code s20})
	 * @param id    the place's own key (its kind and candidate chunk, or 19's arm)
	 * @param x     the sign point
	 * @param z     the sign point
	 * @param own   the place's box (its crumbs stay out of it)
	 * @param seed  the place's seed
	 * @param fixed for 19: the one bearing of each of its two lines, else null (A toward the spawn, B and C turned)
	 */
	public record From(String kind, String id, int x, int z, BoundingBox own, long seed, double @Nullable [] fixed) {
	}

	/**
	 * One line, outward from its place.
	 *
	 * @param key     its key in the world (fixed under it, R12-2)
	 * @param kind    its place's kind id
	 * @param x       where it starts (the sign point)
	 * @param z       where it starts
	 * @param angle   its bearing outward (radians, {@code atan2(dz, dx)})
	 * @param length  how far out its last crumb may stand
	 * @param version the layout's version it was laid out with
	 * @param seed    its own seed (far crumbs' wobble, the lights)
	 * @param own     its place's box, flat (min x, min z, max x, max z)
	 * @param tiers   versions 1 and 2: near to, mid to, near spacing, mid spacing, far spacing; version 3: start at, least,
	 *                most often and greatest spacing, across, a light in so many ({@link #sparseTiers})
	 */
	public record Line(String key, String kind, int x, int z, double angle, int length, int version, long seed, int[] own, int[] tiers) {
		public double ux() {
			return Math.cos(angle);
		}

		public double uz() {
			return Math.sin(angle);
		}

		/** The way back toward its place, as a horizontal direction. */
		public Direction toPlace() {
			return Direction.getApproximateNearest(-ux(), 0, -uz());
		}

		/** True for a line of the quiet layout (version {@value #SPARSE} on). */
		public boolean sparse() {
			return version >= SPARSE;
		}

		public int nearTo() {
			return tiers[0];
		}

		public int midTo() {
			return tiers[1];
		}

		/** The spacing of a tier (version 3: the spacing most often met, whatever the tier). */
		public int spacing(Tier tier) {
			if (sparse()) {
				return tiers[2];
			}
			return switch (tier) {
				case NEAR -> tiers[2];
				case MID -> tiers[3];
				case FAR -> tiers[4];
			};
		}

		/** The longest gap one may meet following it in this tier (twice the spacing plus 16: T5; version 3: twice its greatest planned gap plus 16). */
		public int maxGap(Tier tier) {
			return sparse() ? 2 * gapHi() + 16 : 2 * spacing(tier) + 16;
		}

		/** Version 3: the nearest the sign its first crumb is planned (its start plus the footing's room). */
		public int firstFrom() {
			return tiers[0] + CrumbFooting.SHIFT;
		}

		/** Version 3: the least planned gap (the least spacing plus the footing's room either side). */
		public int gapLo() {
			return tiers[1] + 2 * CrumbFooting.SHIFT;
		}

		/** Version 3: the greatest planned gap (the greatest spacing less the footing's room either side). */
		public int gapHi() {
			return Math.max(gapLo(), tiers[3] - 2 * CrumbFooting.SHIFT);
		}

		/** Version 3: how far to either side a crumb is planned (versions 1 and 2: the far tier's). */
		public int across() {
			return sparse() ? tiers[4] : FAR_ACROSS;
		}

		/** Version 3: the gap after its crumb {@code k}, in {@link #gapLo} to {@link #gapHi}, most often the mid spacing (a hash). */
		public int gap(long salt) {
			return triangular(gapLo(), tiers[2], gapHi(), mix(seed, salt));
		}

		/** True if (x, z) lies within {@code margin} of its place's box, flat. */
		public boolean inOwn(int px, int pz, int margin) {
			return px >= own[0] - margin && px <= own[2] + margin && pz >= own[1] - margin && pz <= own[3] + margin;
		}

		/** Its crumbs before footing, nearest the place first (those in its own box left out). */
		public List<Spot> spots() {
			return sparse() ? sparseSpots() : tieredSpots();
		}

		/** Version 3: from {@link #firstFrom} (and a hash), a {@link #gap} at a time, up to {@link #across} aside; the lights. */
		private List<Spot> sparseSpots() {
			double ux = ux();
			double uz = uz();
			int aside = across();
			int every = Math.max(2, tiers[5]);
			List<int[]> planned = new ArrayList<>();
			int d = firstFrom() + (int) Math.floorMod(mix(seed, 0xF125L), FIRST_JITTER + 1);
			for (int k = 0; d <= length; k++) {
				long h = mix(seed, 31L * k + 7);
				int across = (int) Math.floorMod(h >>> 20, 2 * aside + 1) - aside;
				int px = (int) Math.floor(x + 0.5 + ux * d - uz * across);
				int pz = (int) Math.floor(z + 0.5 + uz * d + ux * across);
				if (!inOwn(px, pz, OWN_MARGIN)) {
					planned.add(new int[] {k, d, across, px, pz});
				}
				d += gap(0x6A90L + k);
			}
			// A light on one in {@code every} of them, never two running: floor(n / every), {@code every} apart from a hashed start.
			int n = planned.size();
			int lights = n / every;
			int phase = lights == 0 ? 0 : (int) Math.floorMod(mix(seed, 0x7A3L), n - (lights - 1) * every);
			List<Spot> out = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				int[] p = planned.get(i);
				boolean lamp = lights > 0 && i >= phase && (i - phase) % every == 0 && (i - phase) / every < lights;
				out.add(new Spot(this, p[0], Tier.FAR, i, p[1], p[2], p[3], p[4], lamp));
			}
			return out;
		}

		/** Versions 1 and 2: the near, mid and far tiers. */
		private List<Spot> tieredSpots() {
			List<Spot> out = new ArrayList<>();
			double ux = ux();
			double uz = uz();
			int index = 0;
			int k = 0;
			int d = FIRST;
			for (; d < nearTo() && d <= length; d += spacing(Tier.NEAR)) {
				add(out, index++, Tier.NEAR, k++, d, 0, ux, uz);
			}
			k = 0;
			for (; d < midTo() && d <= length; d += spacing(Tier.MID)) {
				add(out, index++, Tier.MID, k++, d, 0, ux, uz);
			}
			k = 0;
			while (true) {
				long h = mix(seed, 31L * k + 7);
				int wob = version >= CrumbFooting.RISES_FROM ? FAR_WOBBLE_V2 : FAR_WOBBLE;
				int wobble = k == 0 ? (int) Math.floorMod(h, wob + 1) : (int) Math.floorMod(h, 2 * wob + 1) - wob;
				int across = (int) Math.floorMod(h >>> 20, 2 * FAR_ACROSS + 1) - FAR_ACROSS;
				int fd = Math.max(d, midTo()) + k * spacing(Tier.FAR) + wobble;
				if (fd > length) {
					break;
				}
				add(out, index++, Tier.FAR, k++, fd, across, ux, uz);
			}
			return out;
		}

		private void add(List<Spot> out, int index, Tier tier, int k, int d, int across, double ux, double uz) {
			int px = (int) Math.floor(x + 0.5 + ux * d - uz * across);
			int pz = (int) Math.floor(z + 0.5 + uz * d + ux * across);
			if (!inOwn(px, pz, OWN_MARGIN)) {
				out.add(new Spot(this, index, tier, k, d, across, px, pz, false));
			}
		}

		/** True if its crumbs could stand in this chunk (its span, with the wobble, the shifts and a crumb's reach). */
		public boolean reaches(ChunkPos chunk, int margin) {
			double ux = ux();
			double uz = uz();
			int first = sparse() ? tiers[0] : FIRST;
			int past = sparse() ? CrumbFooting.SHIFT : FAR_WOBBLE;
			double x0 = x + ux * first;
			double z0 = z + uz * first;
			double x1 = x + ux * (length + past);
			double z1 = z + uz * (length + past);
			double cx = chunk.getMinBlockX() + 7.5;
			double cz = chunk.getMinBlockZ() + 7.5;
			double dx = x1 - x0;
			double dz = z1 - z0;
			double len2 = dx * dx + dz * dz;
			double t = len2 == 0 ? 0 : Math.clamp(((cx - x0) * dx + (cz - z0) * dz) / len2, 0, 1);
			double ex = x0 + t * dx - cx;
			double ez = z0 + t * dz - cz;
			// A quiet line's crumbs stand farther aside than round 3's far ones (and the footing's fit one more).
			double r = 11.4 + margin + Math.max(0, across() + 2 - FAR_ACROSS);
			return ex * ex + ez * ez <= r * r;
		}

		public CompoundTag toTag() {
			CompoundTag tag = new CompoundTag();
			tag.putString("k", kind);
			tag.putInt("x", x);
			tag.putInt("z", z);
			tag.putDouble("a", angle);
			tag.putInt("l", length);
			tag.putInt("v", version);
			tag.putLong("s", seed);
			tag.putIntArray("o", own.clone());
			tag.putIntArray("t", tiers.clone());
			return tag;
		}

		public static @Nullable Line fromTag(String key, CompoundTag tag) {
			int[] own = tag.getIntArray("o").orElse(new int[0]);
			int[] tiers = tag.getIntArray("t").orElse(new int[0]);
			int version = tag.getIntOr("v", 1);
			boolean ok = version >= SPARSE ? tiers.length == 6 && tiers[1] > 0 && tiers[3] >= tiers[1] && tiers[4] >= 0 && tiers[5] >= 2
					: tiers.length == 5 && tiers[2] > 0 && tiers[3] > 0 && tiers[4] > 0;
			if (own.length != 4 || !ok) {
				return null;
			}
			return new Line(key, tag.getStringOr("k", ""), tag.getIntOr("x", 0), tag.getIntOr("z", 0), tag.getDoubleOr("a", 0), tag.getIntOr("l", 0),
					version, tag.getLongOr("s", 0L), own, tiers);
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof Line l && l.key.equals(key) && l.kind.equals(kind) && l.x == x && l.z == z && l.angle == angle && l.length == length
					&& l.version == version && l.seed == seed && java.util.Arrays.equals(l.own, own) && java.util.Arrays.equals(l.tiers, tiers);
		}

		@Override
		public int hashCode() {
			return key.hashCode() * 31 + length;
		}
	}

	/**
	 * One crumb before its footing.
	 *
	 * @param index  its number along its line (0 nearest the place)
	 * @param k      its number within its tier (version 3: among the line's crumbs)
	 * @param d      its distance from the sign along the line
	 * @param across how far to one side it stands (far only)
	 * @param x      where it would stand
	 * @param z      where it would stand
	 * @param lamp   version 3: the one in so many with a light
	 */
	public record Spot(Line line, int index, Tier tier, int k, int d, int across, int x, int z, boolean lamp) {
		/** A far crumb with its light at night (every other one; version 3: {@link #lamp}). */
		public boolean lit() {
			return line.sparse() ? lamp : tier == Tier.FAR && k % 2 == 0;
		}

		/** A mid crumb crowned with glowstone (every third one, the first included; version 2: every second one). */
		public boolean crowned() {
			return tier == Tier.MID && k % (line.version() >= CrumbFooting.RISES_FROM ? 2 : 3) == 0;
		}
	}

	/** What a line's crumbs are tested against before it is fixed: whether a crumb finds footing over the land. */
	@FunctionalInterface
	public interface Model {
		boolean allows(Spot spot);
	}

	// --- laying out ---

	/** A place's box or another obstacle a line stops at (flat). */
	public record Box(int minX, int minZ, int maxX, int maxZ) {
		public static Box of(BoundingBox b) {
			return new Box(b.minX(), b.minZ(), b.maxX(), b.maxZ());
		}

		boolean contains(double x, double z, int margin) {
			return x >= minX - margin && x <= maxX + margin && z >= minZ - margin && z <= maxZ + margin;
		}
	}

	/** The key a line is fixed under in a world. */
	public static String key(long worldSeed, long salt, String placeId, char letter) {
		return prefix(worldSeed, salt) + placeId + "/" + letter;
	}

	/** Every line's key in a world starts with this. */
	public static String prefix(long worldSeed, long salt) {
		return "s32/" + Long.toString(worldSeed, 36) + "/" + Long.toString(salt, 36) + "/";
	}

	/**
	 * The line of one place (version {@value #SPARSE}): none for 19 ({@code From#fixed}), with {@code a} at 0, or for a
	 * place the share {@code o} leaves out; else line A toward the world spawn, stopped and cut as the class says, dropped
	 * with fewer than {@value #MIN_CRUMBS} crumbs. {@code others} are every other place's box near it (its own is left out
	 * by the caller), {@code model} null to skip the cut over the land.
	 */
	public static List<Line> plan(From from, List<Box> others, int spawnX, int spawnZ, Sc32Config c, long worldSeed, long salt,
			@Nullable Model model) {
		if (from.fixed() != null || c.linesPerPlace <= 0 || !chosen(from.seed(), c.lineShare)) {
			return List.of();
		}
		double angle = Math.atan2(spawnZ - from.z(), spawnX - from.x());
		int[] own = {from.own().minX(), from.own().minZ(), from.own().maxX(), from.own().maxZ()};
		int[] tiers = sparseTiers(c);
		int length = stop(from, angle, Math.max(0, c.lineMax), others, spawnX, spawnZ, c.spawnClear, CrumbFooting.SHIFT, CrumbFooting.SHIFT + tiers[4]);
		Line line = new Line(key(worldSeed, salt, from.id(), 'A'), from.kind(), from.x(), from.z(), angle, length, VERSION, mix(from.seed(), 0x5EED),
				own, tiers);
		if (model != null) {
			line = cut(line, model);
		}
		return line.spots().size() >= MIN_CRUMBS ? List.of(line) : List.of();
	}

	/** True if the place with this seed is among the share {@code share} (0 to 1) that have a line. */
	public static boolean chosen(long placeSeed, double share) {
		return Math.floorMod(mix(placeSeed, 0x0517L), 1_000_000L) < Math.round(Math.clamp(share, 0.0, 1.0) * 1_000_000L);
	}

	/** Version 3's numbers from the config, made sound: start at, least, most often, greatest spacing, across, a light in so many. */
	public static int[] sparseTiers(Sc32Config c) {
		int lo = Math.max(16, c.minSpacing);
		int hi = Math.max(lo, c.maxSpacing);
		return new int[] {Math.max(16, c.startAt), lo, Math.clamp(c.midSpacing, lo, hi), hi, Math.clamp(c.across, 0, 48), Math.max(2, c.torchEvery)};
	}

	/**
	 * An integer from {@code lo} to {@code hi}, most often {@code mode} (a triangular share of a hash): spacings vary
	 * without bunching at the ends.
	 */
	static int triangular(int lo, int mode, int hi, long hash) {
		if (hi <= lo) {
			return lo;
		}
		int m = Math.clamp(mode, lo, hi);
		double u = ((hash >>> 11) & ((1L << 53) - 1)) / (double) (1L << 53);
		double span = hi - lo;
		double f = (m - lo) / span;
		double v = u < f ? lo + Math.sqrt(u * span * (m - lo)) : hi - Math.sqrt((1 - u) * span * (hi - m));
		return Math.clamp((int) Math.round(v), lo, hi);
	}

	/**
	 * How far a line runs before it meets another place's box or comes near the spawn (blocks, at most {@code max}):
	 * walked {@code past} beyond its end, stopped {@code aside} short of what it meets (its crumbs' room along and across).
	 */
	static int stop(From from, double angle, int max, List<Box> others, int spawnX, int spawnZ, int spawnClear, int past, int aside) {
		double ux = Math.cos(angle);
		double uz = Math.sin(angle);
		double clear2 = (double) spawnClear * spawnClear;
		for (int d = 0; d <= max + past; d += STEP) {
			double px = from.x() + 0.5 + ux * d;
			double pz = from.z() + 0.5 + uz * d;
			double sx = px - spawnX;
			double sz = pz - spawnZ;
			boolean stop = sx * sx + sz * sz < clear2;
			for (int i = 0; !stop && i < others.size(); i++) {
				stop = others.get(i).contains(px, pz, STOP_MARGIN);
			}
			if (stop) {
				return Math.max(0, Math.min(max, d - STEP - aside));
			}
		}
		return max;
	}

	/**
	 * The line cut where it could no longer be followed over the land: walking out from the sign (its own box counting as
	 * the place), at the first crumb that finds footing more than its longest gap past the last one that did (the first
	 * may be its first crumb's farthest plan plus that gap from the sign), the line ends at the last one.
	 */
	public static Line cut(Line line, Model model) {
		int first = line.sparse() ? line.firstFrom() + FIRST_JITTER : FIRST;
		int last = 0;
		boolean any = false;
		for (Spot s : line.spots()) {
			if (!model.allows(s)) {
				continue;
			}
			int allowed = any ? line.maxGap(s.tier()) : first + line.maxGap(Tier.NEAR);
			if (s.d() - (any ? last : lastOwn(line, s, first)) > allowed) {
				return withLength(line, any ? last : 0);
			}
			last = s.d();
			any = true;
		}
		return withLength(line, any ? last : 0);
	}

	/** Where the line last leaves its own box before this spot, less {@code first} (0 if it starts out of it). */
	private static int lastOwn(Line line, Spot before, int first) {
		int out = 0;
		for (int d = 0; d < before.d(); d += STEP) {
			int px = (int) Math.floor(line.x() + 0.5 + line.ux() * d);
			int pz = (int) Math.floor(line.z() + 0.5 + line.uz() * d);
			if (line.inOwn(px, pz, OWN_MARGIN)) {
				out = Math.max(0, d - first);
			}
		}
		return out;
	}

	private static Line withLength(Line l, int length) {
		return length == l.length() ? l : new Line(l.key(), l.kind(), l.x(), l.z(), l.angle(), length, l.version(), l.seed(), l.own(), l.tiers());
	}

	/** SplitMix64 of a seed and a salt. */
	public static long mix(long seed, long salt) {
		long z = seed + salt * 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}
}
