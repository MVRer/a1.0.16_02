package com.forzacode.a1016_02.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules;
import com.forzacode.a1016_02.world.sc2.arrive.Trail;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * F3's explorer model (docs/SELF_CREATED_2_R4.md, "Targets", F3): R3's T4 player (sessions of 60 played minutes from home,
 * 180 steps of 43 blocks, a heading that wanders 25 degrees a step and leans outward) in a world of recorded sites (every
 * site R4-0's rules decide within 3 800 of the spawn, each with its class and the hash its arrival hour spreads by), the
 * places built as the game would: by worldgen when the explorer's land reaches a site's start chunk with its hour come,
 * else deferred, and then by the arrivals' own rules ({@link ArrivalRules#choose} over a {@link Trail} of the explorer's
 * walk, every step), with the hours of any {@link Sc34Config} (so the hours' table can be tried without siting again).
 * Plain data, any thread.
 */
final class ArrivalModel {
	/** One step of the explorer: 20 seconds (blocks). */
	static final int STEP = 43;
	/** Steps a played hour. */
	static final int STEPS = 180;
	/** How far the land is generated round the explorer as far as starts go: a view of 12 chunks and the 9 its features need (chunks). */
	static final int GENERATED = 21;
	/** The explorer's view distance (blocks): 12 chunks. */
	static final int VIEW = 192;
	/** Met: within this of a place's box (F3). */
	static final int MET = 96;
	/** Inhabited time a chunk gets a step with the explorer within 128 (ticks: 20 seconds). */
	static final int INHABITED_STEP = 400;

	/** A recorded site: its kind, start chunk, box, class and the hash its arrival hour spreads by ({@code Sites.hash} of its seed). */
	record Site(String kind, ChunkPos chunk, BoundingBox box, SizeClass size, double r) {
		/** Its arrival hour under {@code c}, as {@code Sc2Structure.made} fixes it ({@link Sites#hour} with this hash). */
		double arrival(Sc34Config c, int spawnX, int spawnZ) {
			double n = Sites.nearness(c, size, Sites.distance(box, spawnX, spawnZ));
			return c.earliestHours(size) + c.spreadHours * (c.hashShare * r + c.nearShare * n);
		}
	}

	/** A recorded world: its seed, its spawn (home) and its sites. */
	record World(long seed, int spawnX, int spawnZ, List<Site> sites) {
	}

	/** The hash of a site's arrival hour recovered from the hour it was decided with under {@code c} (the record keeps it). */
	static double hashOf(Sc34Config c, SizeClass size, double arrival, double spawnDistance) {
		double n = Sites.nearness(c, size, spawnDistance);
		double r = ((arrival - c.earliestHours(size)) / c.spreadHours - c.nearShare * n) / c.hashShare;
		return Math.clamp(r, 0.0, 0.999_999);
	}

	static String header() {
		return "# F3's recorded sites (SelfCreated4ArrivalTests.theF3SitesRecordedWhenAsked): w <seed> <spawn x> <spawn z>; s <kind> <chunk x> <chunk z>"
				+ " <box minX minY minZ maxX maxY maxZ> <class> <hash>\n";
	}

	static String line(World w) {
		StringBuilder out = new StringBuilder();
		out.append("w ").append(w.seed()).append(' ').append(w.spawnX()).append(' ').append(w.spawnZ()).append('\n');
		for (Site s : w.sites()) {
			BoundingBox b = s.box();
			out.append(String.format(Locale.ROOT, "s %s %d %d %d %d %d %d %d %d %s %.9f%n", s.kind(), s.chunk().x(), s.chunk().z(), b.minX(), b.minY(), b.minZ(),
					b.maxX(), b.maxY(), b.maxZ(), s.size().name(), s.r()));
		}
		return out.toString();
	}

	static List<World> read(InputStream in) throws IOException {
		List<World> out = new ArrayList<>();
		long seed = 0;
		int sx = 0;
		int sz = 0;
		List<Site> sites = null;
		try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line = r.readLine(); line != null; line = r.readLine()) {
				String[] p = line.trim().split(" ");
				if (p[0].equals("w")) {
					if (sites != null) {
						out.add(new World(seed, sx, sz, sites));
					}
					seed = Long.parseLong(p[1]);
					sx = Integer.parseInt(p[2]);
					sz = Integer.parseInt(p[3]);
					sites = new ArrayList<>();
				} else if (p[0].equals("s") && sites != null) {
					sites.add(new Site(p[1], new ChunkPos(Integer.parseInt(p[2]), Integer.parseInt(p[3])), new BoundingBox(Integer.parseInt(p[4]),
							Integer.parseInt(p[5]), Integer.parseInt(p[6]), Integer.parseInt(p[7]), Integer.parseInt(p[8]), Integer.parseInt(p[9])),
							SizeClass.valueOf(p[10]), Double.parseDouble(p[11])));
				}
			}
		}
		if (sites != null) {
			out.add(new World(seed, sx, sz, sites));
		}
		return out;
	}

	/** A site's state in one run. */
	private enum State {
		PENDING, DEFERRED, BUILT, REFUSED
	}

	/**
	 * One run's story: the hour the explorer first met a place (NaN: never), the places built within 1 500 of home at each
	 * of {@code at}, how many arrived by each reason and how many worldgen built, and how many sites were refused for good.
	 */
	record Run(double met, int[] within, Map<ArrivalRules.Why, Integer> arrived, int worldgen, int refused, int[] nearEnd, String metBy,
			Map<ArrivalRules.Why, Integer> arrivedMet, int late, int built) {
	}

	/** What built a site: worldgen when its land generated with its hour come. */
	static final String WORLDGEN = "WORLDGEN";
	/** How far from home a site counts for the growth measure (blocks, to its box). */
	static final int GROWTH_REACH = 3000;
	/** The hour after which a site's arrival counts as late growth. */
	static final double GROWTH_HOUR = 15.0;

	/** The hours the places within 1 500 of home are counted at (F3: 5, 15, 30). */
	static final double[] AT = {5, 15, 30};
	/** How far from home a place counts for F3's second half (blocks, to its box). */
	static final int HOME = 1500;

	/** One run of {@code hours} played hours in {@code w} under {@code c}; {@code arrivals} false: worldgen alone (the "before"). */
	static Run run(Sc34Config c, World w, long runSeed, int hours, boolean arrivals) {
		Random rnd = new Random(runSeed);
		int n = w.sites().size();
		State[] state = new State[n];
		Arrays.fill(state, State.PENDING);
		double[] hour = new double[n];
		double[] advanced = new double[n];
		Arrays.fill(advanced, Double.NaN);
		double[] builtAt = new double[n];
		Arrays.fill(builtAt, Double.NaN);
		ArrivalRules.Why[] builtBy = new ArrivalRules.Why[n];
		boolean[] metOnce = new boolean[n];
		String metBy = "";
		Map<ArrivalRules.Why, Integer> arrivedMet = new EnumMap<>(ArrivalRules.Why.class);
		long[] inhabited = new long[n];
		List<Map<Long, Long>> chunkTicks = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			chunkTicks.add(new java.util.HashMap<>());
		}
		ArrivalRules.Site[] rule = new ArrivalRules.Site[n];
		for (int i = 0; i < n; i++) {
			Site s = w.sites().get(i);
			hour[i] = s.arrival(c, w.spawnX(), w.spawnZ());
			rule[i] = new ArrivalRules.Site(s.kind(), s.chunk(), s.box(), s.size(), hour[i], hour[i], Sites.distance(s.box(), new BlockPos(w.spawnX(), 64, w.spawnZ())));
		}
		Trail trail = new Trail();
		ArrivalRules.Ration ration = ArrivalRules.Ration.NONE;
		Map<ArrivalRules.Why, Integer> why = new EnumMap<>(ArrivalRules.Why.class);
		int worldgen = 0;
		int refused = 0;
		double met = Double.NaN;
		int[] within = new int[AT.length];
		int nextAt = 0;
		List<BlockPos> bases = List.of(new BlockPos(w.spawnX(), 64, w.spawnZ()));
		int sx = w.spawnX();
		int sz = w.spawnZ();
		for (int session = 0; session < hours; session++) {
			double x = sx;
			double z = sz;
			double heading = rnd.nextDouble() * Math.PI * 2;
			int lastX = sx;
			int lastZ = sz;
			for (int step = 0; step < STEPS; step++) {
				double h = session + step / (double) STEPS;
				while (nextAt < AT.length && h >= AT[nextAt]) {
					within[nextAt++] = count(w, state);
				}
				heading += Math.toRadians(rnd.nextGaussian() * 25);
				if (Math.hypot(x - sx, z - sz) > 1) {
					double outward = Math.atan2(z - sz, x - sx);
					heading += 0.2 * Math.atan2(Math.sin(outward - heading), Math.cos(outward - heading));
				}
				x += Math.cos(heading) * STEP;
				z += Math.sin(heading) * STEP;
				int px = (int) Math.round(x);
				int pz = (int) Math.round(z);
				trail.walk(lastX, lastZ, px, pz, h);
				lastX = px;
				lastZ = pz;
				if (step % 30 == 0) {
					trail.prune(h - c.pathHours);
				}
				int pcx = px >> 4;
				int pcz = pz >> 4;
				boolean open = h >= c.openHours;
				for (int i = 0; i < n; i++) {
					Site s = w.sites().get(i);
					if (state[i] == State.PENDING && Math.abs(s.chunk().x() - pcx) <= GENERATED && Math.abs(s.chunk().z() - pcz) <= GENERATED) {
						Sites.State now = Sites.atGeneration(c, s.size(), hour[i], open, h);
						state[i] = now == Sites.State.BUILT ? State.BUILT : now == Sites.State.DEFERRED ? State.DEFERRED : State.REFUSED;
						worldgen += state[i] == State.BUILT ? 1 : 0;
						builtAt[i] = state[i] == State.BUILT ? h : Double.NaN;
						refused += state[i] == State.REFUSED ? 1 : 0;
					}
					double d = Sites.distance(s.box(), px, pz);
					if (d <= 128 + 24) {
						// Vanilla: each chunk whose centre is within 128 of the player (the box's: what the rule reads since FIX-R4-III).
						BoundingBox b = s.box();
						for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++) {
							for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) {
								double dx = cx * 16 + 8 - px;
								double dz = cz * 16 + 8 - pz;
								if (dx * dx + dz * dz < 128 * 128) {
									long t = chunkTicks.get(i).merge(ChunkPos.pack(cx, cz), (long) INHABITED_STEP, Long::sum);
									inhabited[i] = Math.max(inhabited[i], t);
								}
							}
						}
					}
					if (state[i] == State.BUILT && d <= MET && !metOnce[i]) {
						metOnce[i] = true;
						if (builtBy[i] != null) {
							arrivedMet.merge(builtBy[i], 1, Integer::sum);
						}
						if (Double.isNaN(met)) {
							met = h;
							metBy = builtBy[i] == null ? WORLDGEN : builtBy[i].name();
						}
					}
				}
				if (!arrivals || !open || !ArrivalRules.rationAllows(c, ration, h)) {
					continue;
				}
				List<ArrivalRules.Site> deferred = new ArrayList<>();
				List<Integer> index = new ArrayList<>();
				for (int i = 0; i < n; i++) {
					if (state[i] != State.DEFERRED) {
						continue;
					}
					if (ArrivalRules.refusalForGood(c, rule[i].size(), false) != null || ArrivalRules.inhabited(c, inhabited[i])) {
						state[i] = State.REFUSED;
						refused++;
						continue;
					}
					double effective = Double.isNaN(advanced[i]) ? hour[i] : Math.min(hour[i], advanced[i]);
					ArrivalRules.Site r = rule[i];
					deferred.add(new ArrivalRules.Site(r.kind(), r.chunk(), r.box(), r.size(), hour[i], effective, r.home()));
					index.add(i);
				}
				List<ArrivalRules.Viewer> viewers = List.of(new ArrivalRules.Viewer(px, pz, VIEW));
				double since = h - c.pathHours;
				ArrivalRules.Choice choice = ArrivalRules.choose(c, h, ration, w.seed(), deferred, s -> trail.again(s.box(), c.pathRadius, since),
						s -> ArrivalRules.refusalNow(c, s.box(), viewers, bases) == null);
				if (choice != null) {
					int i = index.get(deferred.indexOf(choice.site()));
					state[i] = State.BUILT;
					builtAt[i] = h;
					builtBy[i] = choice.why();
					ration = ration.plus(h);
					why.merge(choice.why(), 1, Integer::sum);
				}
			}
		}
		while (nextAt < AT.length) {
			within[nextAt++] = count(w, state);
		}
		int[] near = new int[State.values().length];
		int late = 0;
		int built = 0;
		for (int i = 0; i < n; i++) {
			double home = Sites.distance(w.sites().get(i).box(), sx, sz);
			if (home <= HOME) {
				near[state[i].ordinal()]++;
			}
			if (home <= GROWTH_REACH && !Double.isNaN(builtAt[i])) {
				built++;
				late += builtAt[i] > GROWTH_HOUR ? 1 : 0;
			}
		}
		return new Run(met, within, why, worldgen, refused, near, metBy, arrivedMet, late, built);
	}

	private static int count(World w, State[] state) {
		int out = 0;
		for (int i = 0; i < state.length; i++) {
			if (state[i] == State.BUILT && Sites.distance(w.sites().get(i).box(), w.spawnX(), w.spawnZ()) <= HOME) {
				out++;
			}
		}
		return out;
	}

	/**
	 * The growth measure (F3, after wave 2): the share of every site within {@value #GROWTH_REACH} of the spawn (box
	 * distance) whose arrival hour as decided under {@code c} is after {@value #GROWTH_HOUR}, over all the worlds; and the
	 * share due by {@code by} (a proxy for F4's "standing at h 10").
	 */
	static double[] growth(Sc34Config c, List<World> worlds, double by) {
		int all = 0;
		int late = 0;
		int due = 0;
		for (World w : worlds) {
			for (Site s : w.sites()) {
				if (Sites.distance(s.box(), w.spawnX(), w.spawnZ()) <= GROWTH_REACH) {
					double a = s.arrival(c, w.spawnX(), w.spawnZ());
					all++;
					late += a > GROWTH_HOUR ? 1 : 0;
					due += a <= by ? 1 : 0;
				}
			}
		}
		return new double[] {late / (double) Math.max(1, all), due / (double) Math.max(1, all), all};
	}

	/**
	 * F4's box half over the recorded sites (the find run's geometry, {@code SelfCreated4FindTests.f4}: per world 200 straight
	 * 1 000-block runs from a random point 600 to 3 000 out, the same random draws): the share of runs passing within 96
	 * of a box whose hour as decided under {@code c} has come by hour 10. The recorded sites reach 3 800 out (the runs 4 000):
	 * a lower bound by the few sites past it. A proxy for F4 while the hours' table is tried; the find run holds F4.
	 */
	static double f4Box(Sc34Config c, List<World> worlds) {
		int runs = 0;
		int hits = 0;
		for (World w : worlds) {
			List<BoundingBox> early = new ArrayList<>();
			for (Site s : w.sites()) {
				if (s.arrival(c, w.spawnX(), w.spawnZ()) <= SelfCreated4FindTests.F4_HOUR) {
					early.add(s.box());
				}
			}
			Random r = new Random(w.seed() ^ 0xF45L);
			for (int run = 0; run < SelfCreated4FindTests.F4_RUNS; run++) {
				double a = r.nextDouble() * Math.PI * 2;
				double d = 600 + r.nextDouble() * 2_400;
				double x0 = w.spawnX() + Math.cos(a) * d;
				double z0 = w.spawnZ() + Math.sin(a) * d;
				double h = r.nextDouble() * Math.PI * 2;
				runs++;
				hits += SelfCreated4FindTests.passes(early, x0, z0, x0 + Math.cos(h) * 1_000, z0 + Math.sin(h) * 1_000, 96) ? 1 : 0;
			}
		}
		return hits / (double) Math.max(1, runs);
	}

	/** Sites whose box is within 1 500 of home, whatever their state (what F3's second half can reach at most). */
	static int sitesNearHome(World w) {
		int out = 0;
		for (Site s : w.sites()) {
			out += Sites.distance(s.box(), w.spawnX(), w.spawnZ()) <= HOME ? 1 : 0;
		}
		return out;
	}

	/** F3 over these worlds, {@code runs} runs each: the shares met by 2, 6 and 12 hours, the medians within 1 500 at 5, 15, 30. */
	record F3(double before2, double by6, double by12, double[] medians, double[] means, int sitesNearHomeMedian, Map<ArrivalRules.Why, Integer> arrived,
			int worldgen, int refused, int runs, int[] nearEnd, double growth, double dueBy10, double builtLate, Map<String, Integer> firstMetBy6,
			Map<ArrivalRules.Why, Integer> arrivedMet, Map<String, Integer> firstMetBy12) {
		@Override
		public String toString() {
			return String.format(Locale.ROOT, "met before 2 h %.3f, by 6 h %.3f, by 12 h %.3f; places within 1 500 of home at 5 / 15 / 30 h: median %.0f / %.0f / %.0f "
					+ "(mean %.2f / %.2f / %.2f; sites within 1 500 at all, median %d; at the end pending / deferred / built / refused %d / %d / %d / %d); "
					+ "growth: sites within 3 000 due after 15 h %.3f (due by 10 h %.3f), builds within 3 000 after 15 h of those by 30 h %.3f; over %d "
					+ "runs: arrived %s (met later %s), built by worldgen %d, refused %d; the first met by 6 h by %s (arrivals %.3f), by 12 h by %s (arrivals %.3f)",
					before2, by6, by12, medians[0], medians[1], medians[2], means[0], means[1], means[2], sitesNearHomeMedian, nearEnd[0], nearEnd[1], nearEnd[2],
					nearEnd[3], growth, dueBy10, builtLate, runs, arrived, arrivedMet, worldgen, refused, firstMetBy6, arrivalShare(firstMetBy6), firstMetBy12,
					arrivalShare(firstMetBy12));
		}

		/** The share of these first meetings that were arrivals (in land already generated, so walked near before), not worldgen's. */
		static double arrivalShare(Map<String, Integer> firstMet) {
			int all = firstMet.values().stream().mapToInt(Integer::intValue).sum();
			return (all - firstMet.getOrDefault(WORLDGEN, 0)) / (double) Math.max(1, all);
		}
	}

	/** F3 as re-targeted after wave 2 (few, growing with play, but met): met by hour 6 in at least this share of runs. */
	static final double BY_6 = 0.50;
	/** ... by hour 12. */
	static final double BY_12 = 0.90;
	/** ... the median places within 1 500 of home at 5, 15 and 30 h (within one either way). */
	static final double[] WITHIN = {1, 2, 4};
	/** ... and the growth lasts: at least this share of the sites within 3 000 of the spawn due after hour 15. */
	static final double GROWTH = 0.25;

	/** F3's targets (after wave 2) that {@code f3} misses (empty: all met). */
	static List<String> targets(F3 f3) {
		List<String> missed = new ArrayList<>();
		if (f3.before2() > 0) {
			missed.add("met before hour 2: " + f3.before2());
		}
		if (f3.by6() < BY_6) {
			missed.add("by hour 6: " + f3.by6() + " (at least " + BY_6 + ")");
		}
		if (f3.by12() < BY_12) {
			missed.add("by hour 12: " + f3.by12() + " (at least " + BY_12 + ")");
		}
		String[] names = {"within 1 500 at hour 5", "within 1 500 at hour 15", "within 1 500 at hour 30"};
		for (int k = 0; k < WITHIN.length; k++) {
			if (Math.abs(f3.medians()[k] - WITHIN[k]) > 1) {
				missed.add(names[k] + ": median " + f3.medians()[k] + " (" + WITHIN[k] + ", within one)");
			}
		}
		if (f3.growth() < GROWTH) {
			missed.add("sites within 3 000 due after hour 15: " + f3.growth() + " (at least " + GROWTH + ")");
		}
		return missed;
	}

	static F3 f3(Sc34Config c, List<World> worlds, int runs, int hours, boolean arrivals) {
		int total = 0;
		int before2 = 0;
		int by6 = 0;
		int by12 = 0;
		List<List<Integer>> counts = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		List<Integer> near = new ArrayList<>();
		Map<ArrivalRules.Why, Integer> arrived = new EnumMap<>(ArrivalRules.Why.class);
		int worldgen = 0;
		int refused = 0;
		int[] nearEnd = new int[State.values().length];
		int late = 0;
		int built = 0;
		Map<String, Integer> firstMetBy6 = new java.util.TreeMap<>();
		Map<String, Integer> firstMetBy12 = new java.util.TreeMap<>();
		Map<ArrivalRules.Why, Integer> arrivedMet = new EnumMap<>(ArrivalRules.Why.class);
		for (World w : worlds) {
			near.add(sitesNearHome(w));
			for (int i = 0; i < runs; i++) {
				Run r = run(c, w, w.seed() * 31 + i, hours, arrivals);
				total++;
				before2 += r.met() < 2.0 ? 1 : 0;
				by6 += r.met() <= 6.0 ? 1 : 0;
				by12 += r.met() <= 12.0 ? 1 : 0;
				for (int k = 0; k < AT.length; k++) {
					counts.get(k).add(r.within()[k]);
				}
				r.arrived().forEach((k, v) -> arrived.merge(k, v, Integer::sum));
				worldgen += r.worldgen();
				refused += r.refused();
				for (int k = 0; k < nearEnd.length; k++) {
					nearEnd[k] += r.nearEnd()[k];
				}
				late += r.late();
				built += r.built();
				if (r.met() <= 6.0) {
					firstMetBy6.merge(r.metBy(), 1, Integer::sum);
				}
				if (r.met() <= 12.0) {
					firstMetBy12.merge(r.metBy(), 1, Integer::sum);
				}
				r.arrivedMet().forEach((k, v) -> arrivedMet.merge(k, v, Integer::sum));
			}
		}
		double[] medians = new double[AT.length];
		double[] means = new double[AT.length];
		for (int k = 0; k < AT.length; k++) {
			List<Integer> list = new ArrayList<>(counts.get(k));
			list.sort(null);
			medians[k] = list.isEmpty() ? 0 : list.get(list.size() / 2);
			means[k] = list.stream().mapToInt(Integer::intValue).average().orElse(0);
		}
		near.sort(null);
		double[] growth = growth(c, worlds, 10.0);
		return new F3(before2 / (double) total, by6 / (double) total, by12 / (double) total, medians, means, near.isEmpty() ? 0 : near.get(near.size() / 2),
				arrived, worldgen, refused, total, nearEnd, growth[0], growth[1], late / (double) Math.max(1, built), firstMetBy6, arrivedMet, firstMetBy12);
	}
}
