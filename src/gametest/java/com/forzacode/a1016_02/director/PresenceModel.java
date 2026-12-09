package com.forzacode.a1016_02.director;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules;
import com.forzacode.a1016_02.world.sc2.arrive.Trail;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * R4-P (docs/SELF_CREATED_2_R4.md, "Pacing (R4-P)"): how present round 4's places are, by the world's played hours, for
 * the director's dry runs. F3's explorer model over F3's recorded sites ({@code world/sc4f3_sites.txt}): the walk, the
 * places built by worldgen when the explorer's land reaches them with their hour come, else deferred and then built by the
 * arrivals' own rules ({@link ArrivalRules#choose} over a {@link Trail}). The walk, the worldgen and the arrivals are
 * {@code world.ArrivalModel.run}'s step for step (that class is the world package's and package-private), so this copy is
 * held to FIX-R4-II's numbers of it ({@link Hours#f3}: met by 6 and 12 h, places within 1 500 of home at 5, 15, 30 h).
 * What it adds, per played hour (a session of the model):
 * <ul>
 *   <li>{@link Hours#met}: the share of runs whose explorer came within 96 of a standing place's box in that hour (a
 *   visit's chance that hour: round 3's explorer met one in every session, R3-0's T4);</li>
 *   <li>the share of the explorer's steps with a standing place (not the line) within 22's reach (1 500) of it;</li>
 *   <li>the arrivals in that hour, and which kinds the places met were.</li>
 * </ul>
 * The recorded sites reach {@value #FIXTURE} from the spawn and the explorer walks farther: a step is counted for a
 * measure only where every site that measure could reach is recorded ({@link #FIXTURE} less the reach), and the share
 * of steps left out is reported. Plain data, any thread.
 */
final class PresenceModel {
	/** F3's recorded sites (the world tests' resource). */
	static final String SITES = "/com/forzacode/a1016_02/world/sc4f3_sites.txt";
	/** ArrivalModel's numbers: a step of 20 s (blocks), steps a played hour, the land generated round the explorer (chunks), its view, met. */
	static final int STEP = 43;
	static final int STEPS = 180;
	static final int GENERATED = 21;
	static final int VIEW = 192;
	static final int MET = 96;
	static final int INHABITED_STEP = 400;
	static final long DAY_TICKS_AN_HOUR = 72_000L;
	static final int HOME = 1500;
	static final double[] AT = {5, 15, 30};
	/** The recorded sites are every site within this of the spawn. */
	static final int FIXTURE = 3800;
	/** 22's reach: a known place within this of the player ({@code Sc22Config.destinationRadius}). */
	static final int REACH_22 = 1500;
	/** The kinds a place may be (their ids in the fixture), in this order in {@link Hours#metKind}. */
	static final List<String> KINDS = List.of("s16", "s16d", "s17", "s18", "s19", "s20");

	record Site(String kind, ChunkPos chunk, BoundingBox box, SizeClass size, double r) {
		double arrival(Sc34Config c, int spawnX, int spawnZ) {
			double n = Sites.nearness(c, size, Sites.distance(box, spawnX, spawnZ));
			return c.earliestHours(size) + c.spreadHours * (c.hashShare * r + c.nearShare * n);
		}
	}

	record World(long seed, int spawnX, int spawnZ, List<Site> sites) {
	}

	/**
	 * The recorded worlds: the unit layer's resource, or (a game test server, whose classpath has no test resources) the
	 * file under {@code src/test/resources} of the project the working directory is in.
	 */
	static List<World> read() throws IOException {
		InputStream in = PresenceModel.class.getResourceAsStream(SITES);
		for (java.nio.file.Path at = java.nio.file.Paths.get("").toAbsolutePath(); in == null && at != null; at = at.getParent()) {
			java.nio.file.Path file = at.resolve("src/test/resources" + SITES);
			if (java.nio.file.Files.isRegularFile(file)) {
				in = java.nio.file.Files.newInputStream(file);
			}
		}
		if (in == null) {
			throw new IOException("no recorded sites at " + SITES);
		}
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

	private enum State {
		PENDING, DEFERRED, BUILT, REFUSED
	}

	/** What a set of runs measured, per played hour (index h: from h to h + 1). */
	static final class Hours {
		final int hours;
		int runs;
		/** Runs whose explorer came within {@link #MET} of a standing place's box in the hour (anywhere). */
		final long[] met;
		/** Runs that did so at a step where the record is whole for it (within {@link #FIXTURE} less 128 of the spawn). */
		final long[] metIn;
		/** Steps within {@link #FIXTURE} less 128, and the meetings there (a place's first step within 96 in a session). */
		final long[] stepsIn;
		final long[] meetsIn;
		/** Steps within {@link #FIXTURE} less 22's reach, and those with a standing place but the line within 22's reach. */
		final long[] steps22;
		final long[] near22;
		final long[] steps;
		/** Arrivals in the hour. */
		final long[] arrivals;
		/** Meetings (anywhere) by kind ({@link #KINDS}), every hour together. */
		final long[] metKind = new long[KINDS.size()];
		/** F3's own numbers, for the check against ArrivalModel: the first meeting's hour per run, the counts within 1 500 at {@link #AT}. */
		final List<Double> firstMet = new ArrayList<>();
		final List<List<Integer>> within = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		/** Each run's first arrival's hour (NaN: none), and every wait between two arrivals (hours). */
		final List<Double> firstArrival = new ArrayList<>();
		final List<Double> arrivalWaits = new ArrayList<>();

		Hours(int hours) {
			this.hours = hours;
			met = new long[hours];
			metIn = new long[hours];
			stepsIn = new long[hours];
			meetsIn = new long[hours];
			steps22 = new long[hours];
			near22 = new long[hours];
			steps = new long[hours];
			arrivals = new long[hours];
		}

		/** The share of runs that met a standing place in hour {@code h} (anywhere). */
		double met(int h) {
			return met[h] / (double) Math.max(1, runs);
		}

		/** Met in hour {@code h} as if the whole hour were walked where the record is whole: 1 - exp(-meetings a step x steps an hour). */
		double metWhole(int h) {
			return stepsIn[h] == 0 ? 0 : 1 - Math.exp(-meetsIn[h] / (double) stepsIn[h] * STEPS);
		}

		double near22(int h) {
			return steps22[h] == 0 ? 0 : near22[h] / (double) steps22[h];
		}

		double arrivals(int h) {
			return arrivals[h] / (double) Math.max(1, runs);
		}

		/** The share of steps of hour {@code h} where the record is whole for a meeting, and for 22's reach. */
		double[] whole(int h) {
			return new double[] {stepsIn[h] / (double) Math.max(1, steps[h]), steps22[h] / (double) Math.max(1, steps[h])};
		}

		/** F3 as ArrivalModel.f3 reads it: met before 2, by 6, by 12 h; medians and means within 1 500 at 5, 15, 30 h. */
		String f3() {
			int before2 = 0;
			int by6 = 0;
			int by12 = 0;
			for (double m : firstMet) {
				before2 += m < 2.0 ? 1 : 0;
				by6 += m <= 6.0 ? 1 : 0;
				by12 += m <= 12.0 ? 1 : 0;
			}
			StringBuilder out = new StringBuilder(String.format(Locale.ROOT, "met before 2 h %.3f, by 6 h %.3f, by 12 h %.3f; within 1 500 at 5 / 15 / 30 h:",
					before2 / (double) runs, by6 / (double) runs, by12 / (double) runs));
			for (List<Integer> counts : within) {
				List<Integer> sorted = new ArrayList<>(counts);
				sorted.sort(null);
				out.append(String.format(Locale.ROOT, " median %d mean %.2f;", sorted.isEmpty() ? 0 : sorted.get(sorted.size() / 2),
						sorted.stream().mapToInt(Integer::intValue).average().orElse(0)));
			}
			return out.toString();
		}

		/** The share of runs whose explorer had met a standing place by {@code hours} (F3's "met by"). */
		double metBy(double hours) {
			return firstMet.stream().filter(m -> m <= hours).count() / (double) Math.max(1, runs);
		}

		/** The kinds of the places met, as shares. */
		Map<String, Double> kinds() {
			long all = Arrays.stream(metKind).sum();
			Map<String, Double> out = new TreeMap<>();
			for (int k = 0; k < KINDS.size(); k++) {
				out.put(KINDS.get(k), metKind[k] / (double) Math.max(1, all));
			}
			return out;
		}

		String table() {
			StringBuilder out = new StringBuilder("hour | met (anywhere) | met (whole record) | 22's reach | arrivals | met by its end | steps whole for met / 22\n");
			for (int h = 0; h < hours; h++) {
				double[] whole = whole(h);
				out.append(String.format(Locale.ROOT, "%d | %.3f | %.3f | %.3f | %.3f | %.3f | %.2f / %.2f%n", h, met(h), metWhole(h), near22(h), arrivals(h),
						metBy(h + 1), whole[0], whole[1]));
			}
			return out.toString();
		}
	}

	/**
	 * {@code runs} runs a world of {@code hours} played hours under {@code c} ({@code arrivals} false: worldgen alone; {@code
	 * standing} true: every site stands from hour 0, the presence once everything has come).
	 */
	static Hours measure(Sc34Config c, List<World> worlds, int runs, int hours, boolean arrivals, boolean standing) {
		Hours out = new Hours(hours);
		for (World w : worlds) {
			for (int i = 0; i < runs; i++) {
				run(c, w, w.seed() * 31 + i, hours, arrivals, standing, out);
			}
		}
		return out;
	}

	/** One run: ArrivalModel.run's walk, worldgen and arrivals step for step, with this class's measures into {@code out}. */
	static void run(Sc34Config c, World w, long runSeed, int hours, boolean arrivals, boolean standing, Hours out) {
		Random rnd = new Random(runSeed);
		int n = w.sites().size();
		State[] state = new State[n];
		Arrays.fill(state, standing ? State.BUILT : State.PENDING);
		double[] hour = new double[n];
		double[] advanced = new double[n];
		Arrays.fill(advanced, Double.NaN);
		long[] inhabited = new long[n];
		List<Map<Long, Long>> chunkTicks = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			chunkTicks.add(new HashMap<>());
		}
		ArrivalRules.Site[] rule = new ArrivalRules.Site[n];
		int[] kind = new int[n];
		for (int i = 0; i < n; i++) {
			Site s = w.sites().get(i);
			hour[i] = s.arrival(c, w.spawnX(), w.spawnZ());
			rule[i] = new ArrivalRules.Site(s.kind(), s.chunk(), s.box(), s.size(), hour[i], hour[i], Sites.distance(s.box(), new BlockPos(w.spawnX(), 64, w.spawnZ())));
			kind[i] = KINDS.indexOf(s.kind());
		}
		Trail trail = new Trail();
		ArrivalRules.Ration ration = ArrivalRules.Ration.NONE;
		double met = Double.NaN;
		int[] within = new int[AT.length];
		int nextAt = 0;
		List<BlockPos> bases = List.of(new BlockPos(w.spawnX(), 64, w.spawnZ()));
		int sx = w.spawnX();
		int sz = w.spawnZ();
		boolean[] metThisSession = new boolean[n];
		double lastArrival = Double.NaN;
		out.runs++;
		for (int session = 0; session < hours; session++) {
			double x = sx;
			double z = sz;
			double heading = rnd.nextDouble() * Math.PI * 2;
			int lastX = sx;
			int lastZ = sz;
			Arrays.fill(metThisSession, false);
			boolean metAny = false;
			boolean metWhole = false;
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
				double home = Math.hypot(px - sx, pz - sz);
				boolean wholeMet = home <= FIXTURE - 128;
				boolean whole22 = home <= FIXTURE - REACH_22;
				boolean near22 = false;
				for (int i = 0; i < n; i++) {
					Site s = w.sites().get(i);
					if (state[i] == State.PENDING && Math.abs(s.chunk().x() - pcx) <= GENERATED && Math.abs(s.chunk().z() - pcz) <= GENERATED) {
						Sites.State now = Sites.atGeneration(c, s.size(), hour[i], open, h);
						state[i] = now == Sites.State.BUILT ? State.BUILT : now == Sites.State.DEFERRED ? State.DEFERRED : State.REFUSED;
					}
					double d = Sites.distance(s.box(), px, pz);
					if (d <= 128 + 24) {
						BoundingBox b = s.box();
						for (int cx = (b.minX() >> 4) - 1; cx <= (b.maxX() >> 4) + 1; cx++) {
							for (int cz = (b.minZ() >> 4) - 1; cz <= (b.maxZ() >> 4) + 1; cz++) {
								double dx = cx * 16 + 8 - px;
								double dz = cz * 16 + 8 - pz;
								if (dx * dx + dz * dz < 128 * 128) {
									long t = chunkTicks.get(i).merge(ChunkPos.pack(cx, cz), (long) INHABITED_STEP, Long::sum);
									inhabited[i] = Math.max(inhabited[i], t);
								}
							}
						}
					}
					if (state[i] == State.BUILT && d <= MET) {
						if (Double.isNaN(met)) {
							met = h;
						}
						metAny = true;
						metWhole |= wholeMet;
						if (!metThisSession[i]) {
							metThisSession[i] = true;
							if (kind[i] >= 0) {
								out.metKind[kind[i]]++;
							}
							if (wholeMet) {
								out.meetsIn[session]++;
							}
						}
					}
					if (state[i] == State.BUILT && kind[i] != KINDS.indexOf("s19") && d <= REACH_22) {
						near22 = true;
					}
				}
				out.steps[session]++;
				if (wholeMet) {
					out.stepsIn[session]++;
				}
				if (whole22) {
					out.steps22[session]++;
					out.near22[session] += near22 ? 1 : 0;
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
						continue;
					}
					double effective = Double.isNaN(advanced[i]) ? hour[i] : Math.min(hour[i], advanced[i]);
					ArrivalRules.Site r = rule[i];
					deferred.add(new ArrivalRules.Site(r.kind(), r.chunk(), r.box(), r.size(), hour[i], effective, r.home()));
					index.add(i);
				}
				List<ArrivalRules.Viewer> viewers = List.of(new ArrivalRules.Viewer(px, pz, VIEW));
				double since = h - c.pathHours;
				ArrivalRules.Choice choice = ArrivalRules.choose(c, h, ration, w.seed(), deferred,
						s -> trail.again(s.box(), c.pathRadius, since), s -> ArrivalRules.refusalNow(c, s.box(), viewers, bases) == null);
				if (choice != null) {
					int i = index.get(deferred.indexOf(choice.site()));
					state[i] = State.BUILT;
					ration = ration.plus(h);
					out.arrivals[session]++;
					if (Double.isNaN(lastArrival)) {
						out.firstArrival.add(h);
					} else {
						out.arrivalWaits.add(h - lastArrival);
					}
					lastArrival = h;
				}
			}
			out.met[session] += metAny ? 1 : 0;
			out.metIn[session] += metWhole ? 1 : 0;
		}
		while (nextAt < AT.length) {
			within[nextAt++] = count(w, state);
		}
		out.firstMet.add(met);
		for (int k = 0; k < AT.length; k++) {
			out.within.get(k).add(within[k]);
		}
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
}
