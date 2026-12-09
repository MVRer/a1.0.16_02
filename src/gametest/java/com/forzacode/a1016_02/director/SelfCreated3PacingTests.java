package com.forzacode.a1016_02.director;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.director.sc.Sc01Config;
import com.forzacode.a1016_02.director.sc.ScPacing;
import com.forzacode.a1016_02.director.sc.SimFits;
import com.forzacode.a1016_02.world.sc2.kit.Answers;
import com.forzacode.a1016_02.world.sc2.kit.RemainsImpl;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.s16.deep.DepthsAnswers;
import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * R3-P's game tests (docs/SELF_CREATED_2_R3.md, "Pacing (D-119, R3-P)"): the director's pacing with round 3's places (from
 * the world's creation, asleep until Traces, denser and found from far), their answers, the crumbs' runtime moments and
 * the depths. The dry runs are {@link SelfCreated2PacingTests}' (192 seeds of 20 h per tempo, the registered deck, the
 * second wave's moments as {@code SimFits} has them); this class adds round 3's bounds, its rows of "what a player meets"
 * and a dense world, and the live hooks (01+ asleep, the wave's moments that are no card). R4-P
 * (docs/SELF_CREATED_2_R4.md, "Pacing (R4-P)"): round 4's places by the world's played hours ({@code SimFits.ROUND_4},
 * measured by {@link PresenceModel}), the rows by played hour, and the when-asked survey behind them. FIX-R4-P: a place
 * that arrives is no moment of the wave (built out of everyone's view, nobody goes through it then); meeting or entering
 * it later is, as the visits already pace it.
 */
public class SelfCreated3PacingTests {
	/** A world much denser than the dry runs' (every hour of play there a third: visits three times as often). */
	static final double DENSE_SHARE = 0.3;
	/** The sessions the rows are read at. */
	static final List<Integer> SESSIONS = List.of(1, 3, 5);
	/** R4-P: the played hours round 4's rows are read at (F3's 6 and 12 for a place met; 12 and 20 for an answer felt). */
	static final List<Integer> HOURS = List.of(6, 12, 20);

	/**
	 * One run per tuning seed of this tempo over this deck: the rules with {@code pacing}'s wave (its {@code s}, {@code t}
	 * and the rest), {@code places}' shares of play (null: none, the visits at the section's default), the moments as
	 * given (null: the dry runs' own), then {@code tweak}.
	 */
	static List<DirectorSim.Result> runs(Tempo tempo, List<CardInfo> deck, Sc01Config pacing, @Nullable Sc01Config places,
			@Nullable Predicate<CardInfo> never, @Nullable ToDoubleFunction<CardInfo> chance, @Nullable Consumer<DirectorSim.Params> tweak) {
		return runs(tempo, deck, pacing, places, never, chance, tweak, DirectorApi.tuningSeeds());
	}

	/** {@link #runs} over these seeds. */
	static List<DirectorSim.Result> runs(Tempo tempo, List<CardInfo> deck, Sc01Config pacing, @Nullable Sc01Config places,
			@Nullable Predicate<CardInfo> never, @Nullable ToDoubleFunction<CardInfo> chance, @Nullable Consumer<DirectorSim.Params> tweak,
			List<Long> seeds) {
		List<DirectorSim.Result> out = new ArrayList<>();
		Pacing timing = new Pacing();
		for (long seed : seeds) {
			DirectorConfig config = new DirectorConfig();
			DirectorRules rules = DirectorRules.from(timing, config, com.forzacode.a1016_02.debug.Playthrough.profile(seed, tempo));
			ScPacing.apply(rules, pacing, timing.paceFactor(tempo));
			DirectorSim.Params params = DirectorSim.Params.from(config, rules);
			if (places != null) {
				params.places(places);
			}
			params.hours = DirectorTestSupport.HOURS;
			params.seed = seed;
			params.attention = config.attentionNeutral;
			params.neverFits = never;
			if (chance != null) {
				params.fitChanceOf = chance;
			}
			if (tweak != null) {
				tweak.accept(params);
			}
			out.add(DirectorSim.run(rules, deck, Math.max(config.historySize, 1), new DirectorMemory(), Stage.ALONE, 0, new DirectorBrain.Clock(0, 0), params));
		}
		return out;
	}

	/**
	 * His places in a set of runs (R3-P; R4-P): visits a played hour from Traces; answers a visit, a played hour from
	 * Traces, the most in one in-game day and in one visit; answers that came in a quiet but a player's first (the kit
	 * refuses them); the most of the wave's moments in an hour the director paces (its cards and the crumbs, 33 left out)
	 * and with the depths; per session (1, 3, 5): the runs that lasted that many, a place entered awake, an answer felt;
	 * and per played hour of the run (6, 12, 20:
	 * {@link #HOURS}): a place met (F3 folded in: each run's first meeting drawn from {@link SimFits#MET_BY} on dice of the
	 * run's own), a place entered awake, an answer felt.
	 */
	record PlaceRows(double visitsPerHour, double answersPerVisit, double answersPerHour, int mostADay, int mostAVisit, int inQuiet,
			int mostDirectorAnHour, int mostAnHour, int clustered, Map<Integer, Integer> runs, Map<Integer, Integer> entered,
			Map<Integer, Integer> answered, int hourRuns, Map<Integer, Integer> metBy, Map<Integer, Integer> enteredBy,
			Map<Integer, Integer> answeredBy) {
		static PlaceRows of(List<DirectorSim.Result> results) {
			double awakeHours = 0;
			int visits = 0;
			int answers = 0;
			int mostADay = 0;
			int mostAVisit = 0;
			int inQuiet = 0;
			int mostDirector = 0;
			int mostAll = 0;
			int clustered = 0;
			Map<Integer, Integer> runs = new HashMap<>();
			Map<Integer, Integer> entered = new HashMap<>();
			Map<Integer, Integer> answered = new HashMap<>();
			Map<Integer, Integer> metBy = new HashMap<>();
			Map<Integer, Integer> enteredBy = new HashMap<>();
			Map<Integer, Integer> answeredBy = new HashMap<>();
			for (DirectorSim.Result r : results) {
				long hour = r.rules.hourTicks;
				awakeHours += (r.stageTicks(Stage.TRACES) + r.stageTicks(Stage.PROXIMITY) + r.stageTicks(Stage.TELLING)) / (double) hour;
				Map<Long, Integer> byDay = new HashMap<>();
				boolean answeredBefore = false;
				int thisVisit = 0;
				List<Long> director = new ArrayList<>();
				List<Long> all = new ArrayList<>();
				for (DirectorSim.Event e : r.events) {
					switch (e.kind()) {
						case VISIT -> {
							visits++;
							answeredBefore |= thisVisit > 0;
							thisVisit = 0;
						}
						case ANSWER -> {
							// A player's first answers (their first visit's) come even in a quiet, as each one's first time does.
							answers++;
							mostAVisit = Math.max(mostAVisit, ++thisVisit);
							mostADay = Math.max(mostADay, byDay.merge(e.day(), 1, Integer::sum));
							inQuiet += e.flag() && answeredBefore ? 1 : 0;
						}
						case MOMENT -> {
							all.add(e.play());
							if (!e.cardId().equals("33")) {
								director.add(e.play());
							}
						}
						case FIRE, FELT -> {
							if (SelfCreated2PacingTests.feature(e.cardId()) != null) {
								all.add(e.play());
								director.add(e.play());
							}
						}
						default -> {
						}
					}
				}
				mostDirector = Math.max(mostDirector, mostInAnHour(director, hour));
				int most = mostInAnHour(all, hour);
				mostAll = Math.max(mostAll, most);
				clustered += most > 2 ? 1 : 0;
				List<Long> ends = r.events.stream().filter(e -> e.kind() == DirectorSim.Kind.SESSION_END).map(DirectorSim.Event::play).toList();
				for (int n : SESSIONS) {
					if (ends.size() < n) {
						continue;
					}
					long end = ends.get(n - 1);
					runs.merge(n, 1, Integer::sum);
					entered.merge(n, r.events.stream().anyMatch(e -> e.kind() == DirectorSim.Kind.VISIT && e.play() <= end) ? 1 : 0, Integer::sum);
					answered.merge(n, r.events.stream().anyMatch(e -> e.kind() == DirectorSim.Kind.ANSWER && e.play() <= end) ? 1 : 0, Integer::sum);
				}
				// R4-P: F3 folded in. SplittableRandom: a fresh java.util.Random's first doubles for neighbouring seeds lie together.
				double metAt = metHour(new java.util.SplittableRandom(r.params.seed ^ 0x5C4_7404L).nextDouble());
				for (int h : HOURS) {
					long by = r.startPlay + h * hour;
					metBy.merge(h, metAt <= h ? 1 : 0, Integer::sum);
					enteredBy.merge(h, r.events.stream().anyMatch(e -> e.kind() == DirectorSim.Kind.VISIT && e.play() <= by) ? 1 : 0, Integer::sum);
					answeredBy.merge(h, r.events.stream().anyMatch(e -> e.kind() == DirectorSim.Kind.ANSWER && e.play() <= by) ? 1 : 0, Integer::sum);
				}
			}
			return new PlaceRows(awakeHours <= 0 ? 0 : visits / awakeHours, visits == 0 ? 0 : answers / (double) visits,
					awakeHours <= 0 ? 0 : answers / awakeHours, mostADay, mostAVisit, inQuiet, mostDirector, mostAll, clustered, runs, entered, answered,
					results.size(), metBy, enteredBy, answeredBy);
		}

		/** The played hour a run first meets one of his places, for a uniform draw {@code u}: {@link SimFits#MET_BY} read backwards. */
		static double metHour(double u) {
			double[][] cdf = SimFits.MET_BY;
			for (int i = 1; i < cdf.length; i++) {
				if (u < cdf[i][1]) {
					double[] a = cdf[i - 1];
					double[] b = cdf[i];
					return a[0] + (b[0] - a[0]) * (u - a[1]) / Math.max(1e-9, b[1] - a[1]);
				}
			}
			return cdf[cdf.length - 1][0];
		}

		/** The share of the runs that met, entered or felt an answer by played hour {@code h} ({@link #HOURS}). */
		double byHour(Map<Integer, Integer> counts, int h) {
			return hourRuns == 0 ? 0 : counts.getOrDefault(h, 0) / (double) hourRuns;
		}

		static int mostInAnHour(List<Long> times, long hour) {
			List<Long> sorted = new ArrayList<>(times);
			sorted.sort(null);
			int most = 0;
			for (int i = 0; i < sorted.size(); i++) {
				int n = 0;
				for (int j = i; j < sorted.size() && sorted.get(j) - sorted.get(i) < hour; j++) {
					n++;
				}
				most = Math.max(most, n);
			}
			return most;
		}

		double share(Map<Integer, Integer> counts, int n) {
			int all = runs.getOrDefault(n, 0);
			return all == 0 ? 0 : counts.getOrDefault(n, 0) / (double) all;
		}

		String summary() {
			StringBuilder out = new StringBuilder(String.format(Locale.ROOT,
					"his places: %.2f visits/h awake, %.2f answers a visit, %.2f answers/h awake, at most %d an in-game day and %d a visit, %d in a"
							+ " quiet; the wave's moments at most %d in an hour from the director, %d with the depths (%d of %d runs had an hour of 3+) |",
					visitsPerHour, answersPerVisit, answersPerHour, mostADay, mostAVisit, inQuiet, mostDirectorAnHour, mostAnHour, clustered,
					runs.getOrDefault(1, 0)));
			for (int n : SESSIONS) {
				out.append(String.format(Locale.ROOT, " by session %d (%d runs): entered awake %.0f%%, an answer %.0f%%;", n, runs.getOrDefault(n, 0),
						100 * share(entered, n), 100 * share(answered, n)));
			}
			for (int h : HOURS) {
				out.append(String.format(Locale.ROOT, " by hour %d (%d runs): a place met %.0f%%, entered awake %.0f%%, an answer %.0f%%;", h, hourRuns,
						100 * byHour(metBy, h), 100 * byHour(enteredBy, h), 100 * byHour(answeredBy, h)));
			}
			return out.toString();
		}
	}

	/**
	 * The live kit in a dense world (R3-P): six places a few blocks apart, a player going from one to the next on one
	 * in-game day: an answer comes once a player a day whichever place they are in (33b and 33c's own rules, and the
	 * common rule), a place's day cap holds for a second player, the next day it may come again; a player in their quiet
	 * has only their first.
	 */
	@GameTest
	public void aDenseWorldsAnswersKeepThePerPlayerAndPerPlaceDayCaps(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Sc2Data data = new Sc2Data();
		List<Remains.Place> places = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			BlockPos anchor = new BlockPos(-6_200_000 + i * 40, 70, 6_200_000);
			Remains.Place place = new Remains.Place(Remains.Kind.FLOOR, level.dimension(), new BoundingBox(anchor.getX(), 64, anchor.getZ(),
					anchor.getX() + 20, 80, anchor.getZ() + 20), anchor, anchor.south(), Direction.SOUTH, Optional.empty(), 7L + i, 0);
			data.add(Sc2Data.Known.of(place, "s20", new Start(anchor, Direction.SOUTH, 0, 7L + i), new CompoundTag()));
			places.add(place);
		}
		TestPlayer ana = new TestPlayer(level, "ana");
		TestPlayer ben = new TestPlayer(level, "ben");
		Map<Remains.Place, List<ServerPlayer>> inside = new HashMap<>();
		java.util.Set<UUID> quiet = new java.util.HashSet<>();
		long[] day = {50};
		List<String> answered = new ArrayList<>();
		Answers answers = Answers.over(new Answers.Env(s -> data, Services.traces().forced(), (l, cells) -> true,
				(s, place) -> List.copyOf(inside.getOrDefault(place, List.of())), quiet::contains, uuid -> 400_000L, s -> null, () -> day[0],
				() -> 10_000L, (l, place, answer, player) -> answered.add(answer + ":" + player.getName().getString() + "@" + places.indexOf(place))));
		Answers.Planner nothing = (lvl, place, in) -> Answers.Edit.of(List.of(), traces -> true);
		List<Answers.Rules> rules = List.of(DepthsAnswers.lureRules(), DepthsAnswers.roomsRules(true), Answers.Rules.of("t3p", "world:t3p"));
		for (Answers.Rules rule : rules) {
			for (Remains.Place place : places) {
				inside.clear();
				inside.put(place, List.of(ana));
				answers.submit(level, place, rule, nothing);
			}
			long got = answered.stream().filter(a -> a.startsWith(rule.answer() + ":ana")).count();
			helper.assertTrue(got == 1, rule.answer() + ": ana had it " + got + " times on one day in six places: " + answered);
		}
		// A place's day cap (the common rule: once a place a day): ben in ana's place has none; in the next one he has his.
		inside.clear();
		inside.put(places.getFirst(), List.of(ben));
		answers.submit(level, places.getFirst(), rules.get(2), nothing);
		inside.clear();
		inside.put(places.get(1), List.of(ben));
		answers.submit(level, places.get(1), rules.get(2), nothing);
		helper.assertTrue(answered.contains("t3p:ben@1") && !answered.contains("t3p:ben@0"), "the place's day cap: " + answered);
		// The next day: once more, in any of them.
		day[0]++;
		inside.clear();
		inside.put(places.get(3), List.of(ana));
		answers.submit(level, places.get(3), rules.getFirst(), nothing);
		helper.assertTrue(answered.contains(rules.getFirst().answer() + ":ana@3"), "the next day: " + answered);
		// In their quiet a player has their first of an answer only.
		quiet.add(ana.getUUID());
		Answers.Rules fresh = Answers.Rules.of("t3q", "world:t3q").perPlaceDay(Integer.MAX_VALUE);
		inside.clear();
		inside.put(places.get(4), List.of(ana));
		helper.assertTrue(answers.submit(level, places.get(4), fresh, nothing).status() == Answers.Status.DONE, "the first in a quiet");
		day[0]++;
		helper.assertTrue(answers.submit(level, places.get(4), fresh, nothing).status() == Answers.Status.REFUSED, "a second in a quiet");
		helper.succeed();
	}

	/** 01+ while his places sleep (D-108, R3-P): no factor at a place while they are asleep, the factor while awake. */
	@GameTest
	public void hisPlacesGiveNoFactorWhileAsleep(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Sc2Data data = new Sc2Data();
		BlockPos mouth = new BlockPos(-6_300_000, 70, 6_300_200);
		Remains.Place place = new Remains.Place(Remains.Kind.LINE, level.dimension(), new BoundingBox(-6_300_000, 64, 6_300_000, -6_300_000, 200, 6_300_400),
				new BlockPos(-6_300_000, 65, 6_300_100), mouth, Direction.SOUTH, Optional.empty(), 1L, 0);
		data.add(Sc2Data.Known.of(place, "s19", new Start(place.anchor(), Direction.SOUTH, 0, 1L), new CompoundTag()));
		RemainsImpl remains = RemainsImpl.over(data);
		int reach = new Sc01Config().radius;
		helper.assertTrue(DirectorImpl.remainsFactorHere(null, remains, level, mouth, reach), "awake, at the way in");
		helper.assertFalse(DirectorImpl.remainsFactorHere("asleep", remains, level, mouth, reach), "asleep, at the way in");
		helper.assertFalse(DirectorImpl.remainsFactorHere(null, remains, level, mouth.offset(40, 0, 0), reach), "awake, 40 off");
		MinecraftServer server = level.getServer();
		if (!com.forzacode.a1016_02.core.HerobrineState.get(server).stage().atLeast(Stage.TRACES)) {
			helper.assertTrue(remains.asleep(server) != null && !Remains.awake(server), "the test world is under Traces: asleep");
		}
		helper.succeed();
	}

	/**
	 * The wave's moments that are no card (R3-P), through the live director: a player it keeps no pacing for may have
	 * one. The rules themselves (the gap, below the pit, the first hour) and the dry runs where the crumbs' moments never
	 * come inside a gap while 33's start one are checked without a world in
	 * {@code SelfCreated3PacingTestsUnit.theCrumbsAndTheDepthsStartTheWaveGap}.
	 */
	@GameTest(maxTicks = 2000)
	public void theCrumbsAndTheDepthsStartTheWaveGap(GameTestHelper helper) {
		helper.assertTrue(Services.director().waveMomentMay(helper.getLevel().getServer(), UUID.randomUUID()), "a stranger may");
		helper.succeed();
	}

	/**
	 * R4-P's survey (when asked: {@code -Pask=sc4pace}): the presence of round 4's places by the world's played hours in
	 * F3's explorer model ({@link PresenceModel}: F3's own numbers first, as the check that the copy of its walk is
	 * exact; then each hour's measures, the kinds met, with every site standing), and the dry runs around the shipped
	 * {@code sc01} (FIX-R4-P): the presence at a half and twice, the depths' share at a half and twice; round 3's {@code s}
	 * and {@code s} {0.3, 1.0}; the hunts' own knobs tried (the nights out after a visit 0.8 and 1.0, every night out 0.35,
	 * {@code y} 1.5 with {@code z} 120); round 3's inputs as they were (the tables' "before"); and 960 other seeds than the
	 * tuning's for the shipped, round 3's and {0.3, 1.0}'s {@code s} (the sampling spread of the hunts' median). Every tempo,
	 * logged for the docs.
	 */
	@GameTest(maxTicks = 20000)
	public void thePresenceByHourAndTheSweepWhenAsked(GameTestHelper helper) throws java.io.IOException {
		if (!Boolean.getBoolean("a1016_02.sc4pace")) {
			helper.succeed();
			return;
		}
		com.forzacode.a1016_02.world.sc2.kit.Sc34Config c = new com.forzacode.a1016_02.world.sc2.kit.Sc34Config();
		List<PresenceModel.World> worlds = PresenceModel.read();
		PresenceModel.Hours live = PresenceModel.measure(c, worlds, 100, 40, true, false);
		A1016_02.LOGGER.info("[a1016] sc4 presence: F3 {}; kinds met {}; first arrival median {} h, waits median {} h\n{}", live.f3(), live.kinds(),
				median(live.firstArrival), median(live.arrivalWaits), live.table());
		PresenceModel.Hours standing = PresenceModel.measure(c, worlds, 25, 20, true, true);
		A1016_02.LOGGER.info("[a1016] sc4 presence, every site standing: kinds met {}\n{}", standing.kinds(), standing.table());
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Sc01Config shipped = new Sc01Config();
		Sc01Config r3s = new Sc01Config();
		r3s.laterShares = new double[] {0.3, 0.4};
		Sc01Config full = new Sc01Config();
		full.laterShares = new double[] {0.3, 1.0};
		Sc01Config r3 = new Sc01Config();
		r3.laterShares = new double[] {0.3, 0.4};
		r3.simRemainsShare = 0.10;
		Sc01Config huntGaps = new Sc01Config();
		huntGaps.huntGapHours = 1.5;
		huntGaps.huntPullMinutes = 120;
		// R3-P's dry-run inputs as they were (the "before"): no presence by the hour, round 3's chances and shares.
		Map<String, Double> r3Chances = new java.util.HashMap<>(SimFits.CHANCES);
		r3Chances.put("sc_31", 0.08);
		r3Chances.put("sc_31c", 0.04);
		double usual = new DirectorConfig().simFitChance;
		Consumer<DirectorSim.Params> r3Presence = p -> {
			p.presence = null;
			p.fitChanceOf = card -> r3Chances.getOrDefault(card.id(), usual);
			p.depthsShare = 0.25;
			p.crumbsPerHour = 0.15;
			p.crumbsSharedPerHour = 0.1;
		};
		Consumer<DirectorSim.Params> asMeasured = p -> {
		};
		Consumer<DirectorSim.Params> half = p -> p.presence = SimFits.ROUND_4.scaled(0.5);
		List<Long> tuning = DirectorApi.tuningSeeds();
		List<Long> other = new ArrayList<>();
		for (long seed = 5000; seed < 5960; seed++) {
			other.add(seed);
		}
		record Row(String name, Sc01Config cfg, Consumer<DirectorSim.Params> tweak, List<Long> seeds) {
		}
		List<Row> rows = List.of(new Row("shipped, as measured", shipped, asMeasured, tuning), new Row("shipped, half the presence", shipped, half, tuning),
				new Row("shipped, twice the presence", shipped, p -> p.presence = SimFits.ROUND_4.scaled(2), tuning),
				new Row("shipped, half the depths' share", shipped, p -> p.depthsShare = SimFits.DEPTHS_SHARE / 2, tuning),
				new Row("shipped, twice the depths' share", shipped, p -> p.depthsShare = SimFits.DEPTHS_SHARE * 2, tuning),
				new Row("round 3's s, as measured", r3s, asMeasured, tuning), new Row("s 0.3 1.0, as measured", full, asMeasured, tuning),
				new Row("s 0.3 1.0, half the presence", full, half, tuning), new Row("round 3's inputs, round 3's presence", r3, r3Presence, tuning),
				new Row("shipped, nights out after a visit 0.8", shipped, p -> p.calledNightOut = 0.8, tuning),
				new Row("shipped, nights out after a visit 1.0", shipped, p -> p.calledNightOut = 1.0, tuning),
				new Row("s 0.3 1.0, nights out after a visit 0.8", full, p -> p.calledNightOut = 0.8, tuning),
				new Row("s 0.3 1.0, nights out after a visit 1.0", full, p -> p.calledNightOut = 1.0, tuning),
				new Row("shipped, nights out 0.35", shipped, p -> p.nightOut = 0.35, tuning), new Row("shipped, y 1.5 and z 120", huntGaps, asMeasured, tuning),
				new Row("shipped, 960 other seeds", shipped, asMeasured, other), new Row("round 3's s, 960 other seeds", r3s, asMeasured, other),
				new Row("s 0.3 1.0, 960 other seeds", full, asMeasured, other));
		for (Row row : rows) {
			for (Tempo tempo : Tempo.values()) {
				List<DirectorSim.Result> runs = runs(tempo, all, row.cfg(), row.cfg(), null, null, row.tweak(), row.seeds());
				SelfCreated2PacingTests.Experience wave = SelfCreated2PacingTests.Experience.of(runs, byId);
				A1016_02.LOGGER.info(String.format(Locale.ROOT,
						"[a1016] sc4 sweep %s, %s: %s; %s; real from Proximity %.3f a played hour, a hunt by five sessions %.1f%%, the first hunt's median %.2f h; %s",
						row.name(), tempo, DirectorTestSupport.FirstHour.of(runs).summary(), wave.summary(), wave.proximityRealPerHour(), 100 * wave.hunt(5),
						wave.firstHuntMedian(), PlaceRows.of(runs).summary()));
			}
		}
		helper.succeed();
	}

	private static double median(List<Double> values) {
		List<Double> sorted = new ArrayList<>(values);
		sorted.sort(null);
		return sorted.isEmpty() ? Double.NaN : sorted.get(sorted.size() / 2);
	}

	/**
	 * The tuning's sweep (when asked: {@code -Da1016_02.sc3pace=true}): the wave's share {@code s} and the share of play
	 * at his places {@code p} around the defaults, every tempo, logged for the docs.
	 */
	@GameTest(maxTicks = 20000)
	public void theSweepOfTheWavesShareAndThePlacesShareWhenAsked(GameTestHelper helper) {
		if (!Boolean.getBoolean("a1016_02.sc3pace")) {
			helper.succeed();
			return;
		}
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Map<String, Consumer<DirectorSim.Params>> tweaks = new LinkedHashMap<>();
		tweaks.put("as is", p -> {
		});
		tweaks.put("no depths moment", p -> p.depthsShare = 0);
		tweaks.put("no crumbs", p -> {
			p.crumbsPerHour = 0;
			p.crumbsSharedPerHour = 0;
		});
		tweaks.put("no answer tension", p -> p.answerTension = 0);
		String only = System.getProperty("a1016_02.sc3pace.only", "");
		for (double[] variant : new double[][] {{0.3, 0.4, 0.10}, {0.3, 0.5, 0.10}, {0.2, 0.4, 0.10}, {0.25, 0.45, 0.10}}) {
			Sc01Config cfg = new Sc01Config();
			cfg.laterShares = new double[] {variant[0], variant[1]};
			cfg.simRemainsShare = variant[2];
			for (Map.Entry<String, Consumer<DirectorSim.Params>> tweak : tweaks.entrySet()) {
				if (!only.isEmpty() && !only.contains(tweak.getKey())) {
					continue;
				}
				for (Tempo tempo : Tempo.values()) {
					List<DirectorSim.Result> runs = runs(tempo, all, cfg, cfg, null, null, tweak.getValue());
					A1016_02.LOGGER.info("[a1016] sc3 sweep s {} {} p {} {} {}: {}; {}; {}", variant[0], variant[1], variant[2], tweak.getKey(), tempo,
							DirectorTestSupport.FourB.of(runs, all).summary(), SelfCreated2PacingTests.Experience.of(runs, byId).summary(),
							PlaceRows.of(runs).summary());
				}
			}
		}
		helper.succeed();
	}

	static final class TestPlayer extends ServerPlayer {
		TestPlayer(ServerLevel level, String name) {
			super(level.getServer(), level, new GameProfile(UUID.nameUUIDFromBytes(("sc3p " + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)), name),
					ClientInformation.createDefault());
			GameType.SURVIVAL.updatePlayerAbilities(getAbilities());
			setHealth(20.0F);
		}

		@Override
		public GameType gameMode() {
			return GameType.SURVIVAL;
		}

		@Override
		public boolean isClientAuthoritative() {
			return false;
		}
	}
}
