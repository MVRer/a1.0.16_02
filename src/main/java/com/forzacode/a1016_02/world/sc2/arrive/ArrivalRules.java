package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

import com.forzacode.a1016_02.core.GameClock;
import com.forzacode.a1016_02.world.gen.Hash;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * The arrivals' rules (docs/SELF_CREATED_2_R4.md, D-130, "Arrivals (R4-1)") as plain functions of their inputs: the
 * ration, which deferred site comes next (near a travelled path first, then by hour), the advance when nothing due is
 * near a path for long, the world's forced first arrival, and where a place may not be built now or ever. The live
 * scheduler ({@link Arrivals}) and the F3 model ({@code SelfCreated4ArrivalTests}) call the same functions.
 */
public final class ArrivalRules {
	private ArrivalRules() {
	}

	/**
	 * A deferred site as the scheduler reads it.
	 *
	 * @param kind    its kind's id
	 * @param chunk   its candidate (start) chunk
	 * @param box     its box
	 * @param size    its class
	 * @param arrival the hour it was decided with ({@code Decision.arrival})
	 * @param hour    the hour it may be built from now (its advanced one if earlier: {@code Decided.hour})
	 * @param home    its box's distance from the world spawn (and the origin, the nearer), as D-129 reads it
	 */
	public record Site(String kind, ChunkPos chunk, BoundingBox box, SizeClass size, double arrival, double hour, double home) {
		/** True if its hour has come at {@code hours}. */
		public boolean due(double hours) {
			return hours >= hour;
		}
	}

	/**
	 * The world's arrivals so far, for the ration.
	 *
	 * @param arrivals  how many places arrived (0: none yet)
	 * @param lastHour  the played hour of the last one (NaN if none)
	 */
	public record Ration(int arrivals, double lastHour) {
		public static final Ration NONE = new Ration(0, Double.NaN);

		/** One more, now. */
		public Ration plus(double hour) {
			return new Ration(arrivals + 1, hour);
		}
	}

	/**
	 * An in-game day on the played clock the hours use (FIX-R4-III, the review's item 13): 24 000 ticks of a played hour's
	 * 72 000, so {@code /time set} and sleeping, which move the overworld's time of day, never move the ration.
	 */
	public static final double DAY_HOURS = GameClock.TICKS_PER_DAY / 72_000.0;

	/** Why a site was chosen. */
	public enum Why {
		/** Due, within the path radius of a participant's trail. */
		DUE_NEAR_PATH,
		/** The world's first arrival, forced (its hour advanced to now). */
		FIRST,
		/** Nothing due near a path for long: its hour advanced to now. */
		ADVANCED,
		/** Due, away from every trail. */
		DUE
	}

	/** The site the scheduler builds next, why, and the hour to advance it to first (NaN: none). */
	public record Choice(Site site, Why why, double advanceTo) {
	}

	/**
	 * True if the ration allows an arrival now: none yet, or the last {@code i} played hours and {@code j} days ago, a day
	 * counted on the same played clock ({@link #DAY_HOURS}; R4-1 read the overworld's time of day, which {@code /time set}
	 * and sleeping move).
	 */
	public static boolean rationAllows(Sc34Config c, Ration r, double hours) {
		if (r.arrivals() == 0 || Double.isNaN(r.lastHour())) {
			return true;
		}
		return hours - r.lastHour() >= Math.max(c.rationHours, c.rationDays * DAY_HOURS);
	}

	/**
	 * True if the arrivals are stale (D-130's advance may happen): the last arrival over {@code m} played hours ago; with
	 * none yet, once the first arrival's window ({@code n}) is over.
	 */
	public static boolean stale(Sc34Config c, Ration r, double hours) {
		if (r.arrivals() == 0 || Double.isNaN(r.lastHour())) {
			return hours >= firstEnd(c);
		}
		return hours - r.lastHour() > c.staleHours;
	}

	/** The first arrival's window's start in this world: in the first half of {@code n}, by a hash of the world's seed. */
	public static double firstFrom(Sc34Config c, long worldSeed) {
		double a = c.firstArrival != null && c.firstArrival.length > 0 ? c.firstArrival[0] : 2.5;
		double b = firstEnd(c);
		return a + Math.max(0, b - a) * 0.5 * Hash.unit(Hash.of(worldSeed, 0xA221F1L));
	}

	/** The first arrival's window's end. */
	public static double firstEnd(Sc34Config c) {
		return c.firstArrival != null && c.firstArrival.length > 1 ? c.firstArrival[1] : 4.0;
	}

	/** Sites in their hour's order (then by chunk and kind: stable). */
	static final Comparator<Site> BY_HOUR = Comparator.comparingDouble(Site::hour).thenComparingLong(s -> s.chunk().pack()).thenComparing(Site::kind);

	/**
	 * The aim among sites near a participant's path (after wave 2, F3: where the participants walk again an arrival is met):
	 * the most walked first ({@link Trail#again}: a cell crossed again), then the nearest home, then by hour.
	 */
	static Comparator<Site> aim(ToIntFunction<Site> walked) {
		return Comparator.<Site>comparingInt(s -> -walked.applyAsInt(s)).thenComparingDouble(Site::home).thenComparing(BY_HOUR);
	}

	/** Due sites in the scheduler's order: those near a path first ({@link #aim}), then the rest by hour (stable). */
	public static List<Site> ordered(List<Site> sites, ToIntFunction<Site> walked) {
		List<Site> near = new ArrayList<>();
		List<Site> far = new ArrayList<>();
		for (Site s : sites) {
			(walked.applyAsInt(s) > 0 ? near : far).add(s);
		}
		near.sort(aim(walked));
		far.sort(BY_HOUR);
		near.addAll(far);
		return near;
	}


	/**
	 * Which deferred site arrives now, or null (D-130, aimed after wave 2):
	 * <ol>
	 *   <li>nothing unless the ration allows;</li>
	 *   <li>a due site near a participant's path of the last {@code l} hours, aimed ({@link #aim}: the most walked again,
	 *       then the nearest home, then the earliest hour);</li>
	 *   <li>before the world's first arrival and within its window ({@link #firstFrom} to {@code n}'s end): among small and
	 *       medium sites near a path, the aimed one, its hour advanced to now;</li>
	 *   <li>if stale ({@link #stale}): among sites near a path whose class's earliest hour has passed, the aimed one,
	 *       advanced to now;</li>
	 *   <li>a due site away from every path, earliest hour first; but before the first arrival's window is over only a site
	 *       near a path may be the first.</li>
	 * </ol>
	 * Only sites {@code buildable} now (out of everyone's view, no base near) are chosen; a site that may never arrive
	 * ({@link Sites#mayArrive}) never is (the caller refuses it for good). The aim was "the farthest from home" for the
	 * first and the advanced ones (D-129's order) until F3's explorer showed those are rarely walked again.
	 *
	 * @param deferred  every deferred site
	 * @param walked    how often a participant walks near a site: 0 if no cell crossed in the last {@code l} hours is
	 *                  within {@code k} of it, else the most separate crossings of such a cell ({@link Trail#again})
	 * @param buildable true if a site may be built now ({@link #refusalNow} null)
	 */
	public static @Nullable Choice choose(Sc34Config c, double hours, Ration ration, long worldSeed, List<Site> deferred, ToIntFunction<Site> walked,
			Predicate<Site> buildable) {
		if (!rationAllows(c, ration, hours)) {
			return null;
		}
		java.util.Map<Site, Integer> walks = new java.util.IdentityHashMap<>();
		ToIntFunction<Site> walk = s -> walks.computeIfAbsent(s, walked::applyAsInt);
		Comparator<Site> aim = aim(walk);
		List<Site> may = new ArrayList<>();
		List<Site> dueFar = new ArrayList<>();
		Site best = null;
		for (Site s : deferred) {
			if (!Sites.mayArrive(c, s.size())) {
				continue;
			}
			may.add(s);
			if (!s.due(hours)) {
				continue;
			}
			if (walk.applyAsInt(s) == 0) {
				dueFar.add(s);
			} else if ((best == null || aim.compare(s, best) < 0) && buildable.test(s)) {
				best = s;
			}
		}
		if (best != null) {
			return new Choice(best, Why.DUE_NEAR_PATH, Double.NaN);
		}
		boolean none = ration.arrivals() == 0;
		if (none && hours >= firstFrom(c, worldSeed) && hours < firstEnd(c)) {
			for (Site s : may) {
				if (!s.size().big() && !s.due(hours) && walk.applyAsInt(s) > 0 && (best == null || aim.compare(s, best) < 0) && buildable.test(s)) {
					best = s;
				}
			}
			if (best != null) {
				return new Choice(best, Why.FIRST, hours);
			}
		}
		if (stale(c, ration, hours)) {
			for (Site s : may) {
				if (s.due(hours) || c.earliestHours(s.size()) > hours || walk.applyAsInt(s) == 0) {
					continue;
				}
				if ((best == null || aim.compare(s, best) < 0) && buildable.test(s)) {
					best = s;
				}
			}
			if (best != null) {
				return new Choice(best, Why.ADVANCED, hours);
			}
		}
		if (none && hours < firstEnd(c)) {
			return null;
		}
		dueFar.sort(BY_HOUR);
		for (Site s : dueFar) {
			if (buildable.test(s)) {
				return new Choice(s, Why.DUE, Double.NaN);
			}
		}
		return null;
	}

	/**
	 * A player as the where-rules read one.
	 *
	 * @param x          where they stand
	 * @param z          where they stand
	 * @param viewBlocks how far they may see chunks (the server's view distance in blocks)
	 */
	public record Viewer(int x, int z, int viewBlocks) {
	}

	/**
	 * A player as an arrival counts him (FIX-R4-III, the review's item 2): one online in the overworld where he stands, or
	 * one offline or in another dimension where he was last seen in the overworld (he comes back there).
	 *
	 * @param x          where he stands (or was last seen)
	 * @param y          his feet's height
	 * @param z          where he stands
	 * @param viewBlocks how far he may see chunks (the server's view distance in blocks)
	 * @param online     true if he is in the overworld now
	 * @param player     who he is (null where a test does not say)
	 */
	public record Presence(int x, int y, int z, int viewBlocks, boolean online, @Nullable UUID player) {
		public Presence(int x, int y, int z, int viewBlocks, boolean online) {
			this(x, y, z, viewBlocks, online, null);
		}

		public Viewer viewer() {
			return new Viewer(x, z, viewBlocks);
		}
	}

	/** Every player the where-rules count: online, offline and elsewhere alike. */
	public static List<Viewer> viewers(List<Presence> present) {
		List<Viewer> out = new ArrayList<>(present.size());
		for (Presence p : present) {
			out.add(p.viewer());
		}
		return out;
	}

	/** The players in the overworld now (the rush: a build is only watched by someone there). */
	public static List<Viewer> online(List<Presence> present) {
		List<Viewer> out = new ArrayList<>(present.size());
		for (Presence p : present) {
			if (p.online()) {
				out.add(p.viewer());
			}
		}
		return out;
	}

	/** How far round a chunk's part of the box a player keeps it from being written (blocks, every way). */
	public static final int OCCUPIED = 2;

	/**
	 * True if a player (any of {@code present}, where he stands or was last seen) is inside this part of a box or within
	 * {@value #OCCUPIED} of it: the chunk waits until he leaves (the review's item 2: a build never writes a chunk a player
	 * stands in; no timeout).
	 */
	public static boolean occupied(BoundingBox part, List<Presence> present) {
		BoundingBox around = part.inflatedBy(OCCUPIED);
		for (Presence p : present) {
			if (around.isInside(p.x(), p.y(), p.z()) || around.isInside(p.x(), p.y() + 1, p.z())) {
				return true;
			}
		}
		return false;
	}

	/** How many played hours a build parked for an offline player's saved position waits for him before it is written anyway. */
	public static final double PARK_HOURS = 3.0;

	/** True if any of {@code present} that is online (in the overworld now) takes this part. */
	private static boolean heldOnline(BoundingBox part, List<Presence> present) {
		for (Presence p : present) {
			if (p.online() && occupied(part, List.of(p))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * FIX-R4-IV: true if a begun build should be parked: chunks are left to write, every one of them is held, and none of
	 * them by a player online in the overworld (who leaves by himself): only saved positions of players who are not there
	 * keep it from going on. A chunk that is free means it is not stuck yet.
	 *
	 * @param left the box's parts in the chunks not written yet
	 */
	public static boolean parkable(List<BoundingBox> left, List<Presence> present) {
		if (left.isEmpty()) {
			return false;
		}
		for (BoundingBox part : left) {
			if (!occupied(part, present) || heldOnline(part, present)) {
				return false;
			}
		}
		return true;
	}

	/** FIX-R4-IV: true if a parked build may go on: no chunk it has left is held by anyone, online or not. */
	public static boolean resumable(List<BoundingBox> left, List<Presence> present) {
		for (BoundingBox part : left) {
			if (occupied(part, present)) {
				return false;
			}
		}
		return true;
	}

	/** FIX-R4-IV: true once a build parked at played hour {@code since} has waited {@value #PARK_HOURS} played hours. */
	public static boolean parkExpired(double since, double hours) {
		return !Double.isNaN(since) && !Double.isNaN(hours) && hours - since >= PARK_HOURS;
	}

	/**
	 * FIX-R4-IV: true if a parked build is written through its held chunks: it has waited out {@link #PARK_HOURS} and no
	 * chunk it has left is held by a player online in the overworld (a player there is never written over).
	 */
	public static boolean writeThrough(List<BoundingBox> left, List<Presence> present, double since, double hours) {
		if (!parkExpired(since, hours)) {
			return false;
		}
		for (BoundingBox part : left) {
			if (heldOnline(part, present)) {
				return false;
			}
		}
		return true;
	}

	/** FIX-R4-IV: the players (offline or elsewhere) whose saved position holds any of these parts. */
	public static List<UUID> holders(List<BoundingBox> left, List<Presence> present) {
		List<UUID> out = new ArrayList<>();
		for (Presence p : present) {
			if (p.player() != null && !p.online() && !out.contains(p.player())) {
				for (BoundingBox part : left) {
					if (occupied(part, List.of(p))) {
						out.add(p.player());
						break;
					}
				}
			}
		}
		return out;
	}

	/** FIX-R4-IV: true if a player at ({@code x}, {@code y}, {@code z}) is where the box now stands (it, or within {@value #OCCUPIED}). */
	public static boolean insideBox(BoundingBox box, int x, int y, int z) {
		BoundingBox around = box.inflatedBy(OCCUPIED);
		return around.isInside(x, y, z) || around.isInside(x, y + 1, z);
	}

	/**
	 * Why a site may not be built now, or null ("Arrivals: Where it may"): a player within {@code o} of its box, or its box
	 * inside a player's view distance plus {@code p}, or a base within {@code q}. Waits; asked again later.
	 */
	public static @Nullable String refusalNow(Sc34Config c, BoundingBox box, List<Viewer> players, List<BlockPos> bases) {
		for (Viewer v : players) {
			double d = Sites.distance(box, v.x(), v.z());
			if (d < c.keepAway) {
				return "a player within " + c.keepAway;
			}
			if (d < v.viewBlocks() + c.viewMargin) {
				return "in a player's view";
			}
		}
		for (BlockPos b : bases) {
			if (Sites.distance(box, b.getX(), b.getZ()) < c.baseClear) {
				return "a base within " + c.baseClear;
			}
		}
		return null;
	}

	/**
	 * Why a site may never be built at runtime, or null: its class may not arrive (huge: ruling 9), or a player placed or
	 * dug a block in its box or within {@code r} of it ({@code playerBlocks}: the footprint's answer over {@link #clearOf}).
	 */
	public static @Nullable String refusalForGood(Sc34Config c, SizeClass size, boolean playerBlocks) {
		if (!Sites.mayArrive(c, size)) {
			return "never at runtime";
		}
		if (playerBlocks) {
			return "a player's blocks";
		}
		return null;
	}

	/** The box a player's block refuses a site in: its box and {@code r} round it, every way. */
	public static BoundingBox clearOf(Sc34Config c, BoundingBox box) {
		return box.inflatedBy(c.playerBlockClear);
	}

	/**
	 * True if this inhabited time (ticks) of a chunk of the box refuses the site for good: over {@code s}, 36 000 since
	 * FIX-R4-III (the review's item 12: the box's chunks only, no longer its ring; R4-1's 6 000 over the box and its ring
	 * refused the land near routes walked again, where arrivals are aimed).
	 */
	public static boolean inhabited(Sc34Config c, long inhabitedTime) {
		return inhabitedTime > c.inhabitedMax;
	}

	/**
	 * True if a player this near (any of {@code players}) means the rest is written as fast as {@code v} lets: within the
	 * larger of {@code t} and the player's view distance plus {@code p} (FIX-R4-III, the review's item 3: at a view of 16
	 * chunks a build at 192 was watched appearing chunk by chunk).
	 */
	public static boolean rush(Sc34Config c, BoundingBox box, List<Viewer> players) {
		for (Viewer v : players) {
			if (Sites.distance(box, v.x(), v.z()) < rushDistance(c, v)) {
				return true;
			}
		}
		return false;
	}

	/** How near {@code v} starts the rush: the larger of {@code t} and its view distance plus {@code p} (blocks). */
	public static double rushDistance(Sc34Config c, Viewer v) {
		return Math.max(c.rushDistance, v.viewBlocks() + c.viewMargin);
	}

	/** True if a chunk may be written in this tick: the previous one ran under {@code u} (wall milliseconds). */
	public static boolean mayWrite(Sc34Config c, long previousTickNanos) {
		return previousTickNanos < c.writeTickMs * 1_000_000.0;
	}
}
