package com.forzacode.a1016_02.director;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import com.forzacode.a1016_02.accident.sc2.s26.CallTrap;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.director.sc.PlaceMemory;
import com.forzacode.a1016_02.director.sc.Places;
import com.forzacode.a1016_02.director.sc.Sc01Config;
import com.forzacode.a1016_02.director.sc.ScPacing;
import com.forzacode.a1016_02.director.sc.SimFits;
import com.forzacode.a1016_02.world.WorldData;
import com.forzacode.a1016_02.world.sc2.kit.RemainsImpl;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Start;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * SC2-9 and FIX-SC2-PACE, the second wave's pacing (docs/SELF_CREATED_2.md, "Pacing and director integration") and 01+.
 * <ul>
 *   <li>Every card of the second wave is registered with its row of the design's table (the hunts are the accident
 *   planner's own cards: MAJOR, Proximity, ACCIDENT, never fake), the director paces it as the layer's pacing says
 *   ({@link ScPacing}: the group, the first beat, the hunts' own clock), and each has its own dry-run moment
 *   ({@link SimFits}).</li>
 *   <li>The guardrails (192 seeds, 20 h, every tempo, the first wave's four cases): D-070's first hour, every hard limit
 *   (the group's gap and the hunts' own clock included), DESIGN 4b's rates within 15% of the deck without the layer, the
 *   traps on the accident clock never earlier and not much later, the second wave never before its stage nor in Alone,
 *   never more than two of its moments in an hour, never a fifth of everything that fires.</li>
 *   <li>The experience (R10-1, R10-2, R10-4: the wave must be met, rarity is no goal): from Proximity about one of its
 *   moments every 1.5 to 2.5 hours of play; the first beat by an hour and a half into Proximity in four runs of five; a
 *   player of five sessions has met the held breath, at least two of its features and, if they go out at night, a hunt
 *   about one time in two; two players together share the first beat and never a hunt.</li>
 *   <li>The brain's rules on cards of the tests' own: the beat at its first fitting look (dusk first, never a fake, never
 *   held), the group's share only for moments that are there (its gap, its repeat), the own clock (never drawn, from its
 *   time, its gap, the slot, a call); the trespass's call in 26's gate.</li>
 *   <li>01+: his places raise the place factor to at least {@code remainsFactor}, never past {@code maxFactor}; an
 *   answer of his places is remembered as a place of the player's; the dry runs model the share of play there; the
 *   section's steps from 3 on only add keys.</li>
 * </ul>
 */
public class SelfCreated2PacingTests {
	/** One row of the design's table: tier, earliest stage, tags, habits, fake. */
	record Row(Tier tier, Stage stage, Set<CardTag> tags, Set<Habit> habits, boolean fake) {
	}

	/** docs/SELF_CREATED_2.md, "Pacing and director integration", and the hunts' planner cards (SC2-4). */
	static final Map<String, Row> DESIGN = Map.ofEntries(
			Map.entry("sc_21", new Row(Tier.MINOR, Stage.TRACES, EnumSet.of(CardTag.MOB), EnumSet.of(Habit.WATCHER, Habit.VISITOR), true)),
			Map.entry("sc_22", new Row(Tier.MINOR, Stage.TRACES, EnumSet.of(CardTag.MOB), EnumSet.of(Habit.WATCHER, Habit.MOURNER), false)),
			Map.entry("sc_23", new Row(Tier.MINOR, Stage.PROXIMITY, EnumSet.of(CardTag.MOB), EnumSet.of(Habit.WATCHER), true)),
			Map.entry("sc_24", new Row(Tier.AMBIENT, Stage.TRACES, EnumSet.of(CardTag.MOB, CardTag.UNSHARED), EnumSet.of(Habit.WATCHER, Habit.VISITOR), false)),
			Map.entry("sc_27", new Row(Tier.MINOR, Stage.TRACES, EnumSet.of(CardTag.FOG, CardTag.UNSHARED), EnumSet.of(Habit.WATCHER), false)),
			Map.entry("sc_28", new Row(Tier.MINOR, Stage.TRACES, EnumSet.of(CardTag.ITEM), EnumSet.of(Habit.COLLECTOR, Habit.VISITOR), true)),
			Map.entry("sc_29", new Row(Tier.AMBIENT, Stage.TRACES, EnumSet.of(CardTag.SOUND, CardTag.PERSONAL), EnumSet.of(Habit.WATCHER), false)),
			Map.entry("sc_30", new Row(Tier.MINOR, Stage.PROXIMITY, EnumSet.of(CardTag.ITEM, CardTag.UNSHARED), EnumSet.of(Habit.STRIPPER, Habit.COLLECTOR), false)),
			Map.entry("sc_31", new Row(Tier.MINOR, Stage.TRACES, EnumSet.of(CardTag.SIGHTING), EnumSet.of(Habit.WATCHER), true)),
			Map.entry("sc_31c", new Row(Tier.MINOR, Stage.PROXIMITY, EnumSet.of(CardTag.SIGHTING), EnumSet.of(Habit.STRIPPER), false)),
			Map.entry("accident_sc25", new Row(Tier.MAJOR, Stage.PROXIMITY, EnumSet.of(CardTag.ACCIDENT), Set.of(), false)),
			Map.entry("accident_sc26", new Row(Tier.MAJOR, Stage.PROXIMITY, EnumSet.of(CardTag.ACCIDENT), Set.of(), false)));

	/** The second wave's cards. */
	static final Predicate<CardInfo> WAVE2 = card -> DESIGN.containsKey(card.id());
	/** Every card of the layer, both waves. */
	static final Predicate<CardInfo> LAYER = card -> card.id().startsWith("sc_") || WAVE2.test(card);
	/**
	 * The features the second wave's cards are (31 and 31c are one), and its moments that are no card (32b and 32c, a visit
	 * below a pyramid's pit: R3-P), for the per-feature shares.
	 */
	static final List<String> FEATURES = List.of("21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31", "32", "33");
	/**
	 * R4-P: the features whose moment needs one of his places (22 one known within its reach, 31 and 31c one at hand, the
	 * crumbs' 32 a place's line, 33 a pyramid's pit); the rest need none.
	 */
	static final Set<String> NEEDS_A_PLACE = Set.of("22", "31", "32", "33");

	/** The feature a second-wave card or moment ({@code DirectorSim.Kind.MOMENT}: 32b, 32c, 33) is, or null. */
	static String feature(String cardId) {
		if (cardId.startsWith("32") || cardId.equals("33")) {
			return cardId.substring(0, 2);
		}
		if (cardId.startsWith("accident_sc")) {
			return cardId.substring("accident_sc".length());
		}
		return DESIGN.containsKey(cardId) ? cardId.substring(3, 5) : null;
	}

	/** One run per tuning seed of this tempo over this deck, the places' dread share or none, the moments as given (null: the section's own). */
	static List<DirectorSim.Result> runs(Tempo tempo, List<CardInfo> deck, Sc01Config places, Predicate<CardInfo> never, ToDoubleFunction<CardInfo> chance) {
		List<DirectorSim.Result> out = new ArrayList<>();
		for (long seed : DirectorApi.tuningSeeds()) {
			DirectorConfig config = new DirectorConfig();
			DirectorRules rules = DirectorRules.from(new Pacing(), config, com.forzacode.a1016_02.debug.Playthrough.profile(seed, tempo));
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
			out.add(DirectorSim.run(rules, deck, Math.max(config.historySize, 1), new DirectorMemory(), Stage.ALONE, 0, new DirectorBrain.Clock(0, 0), params));
		}
		return out;
	}

	/**
	 * What the second wave was for the players of a set of runs (their own fires and what they felt): its moments per
	 * played hour in Traces and from Proximity, every moment and the real ones (no fake), its share of every fire, the
	 * most in an hour of a run, how many came before their stage or in Alone; how many runs had their first real moment
	 * of the wave by 1.5 h into Proximity (of those that reached it); the first hunt's median hour; and per number of
	 * sessions (3 and 5): the runs that lasted that many, each feature's share of them that met it for real, a hunt's
	 * share, the features met on average. R4-P: the real ones from Proximity that need one of his places
	 * ({@link #NEEDS_A_PLACE}) a played hour.
	 */
	record Experience(double tracesPerHour, double proximityPerHour, double proximityRealPerHour, double share, int mostInAnHour, int beforeStage,
			int beatRuns, int beatBy, double firstHuntMedian, Map<Integer, Integer> sessionRuns, Map<Integer, Map<String, Integer>> met,
			Map<Integer, Integer> hunt, Map<Integer, Double> distinct, double proximityPlaceRealPerHour) {
		static Experience of(List<DirectorSim.Result> runs, Map<String, CardInfo> byId) {
			long hour = runs.isEmpty() ? 1 : runs.getFirst().rules.hourTicks;
			double tracesH = 0;
			double proximityH = 0;
			int traces = 0;
			int proximity = 0;
			int proximityReal = 0;
			int proximityPlace = 0;
			int all = 0;
			int wave = 0;
			int most = 0;
			int early = 0;
			int beatRuns = 0;
			int beatBy = 0;
			List<Double> hunts = new ArrayList<>();
			Map<Integer, Integer> sessionRuns = new HashMap<>();
			Map<Integer, Map<String, Integer>> met = new HashMap<>();
			Map<Integer, Integer> hunt = new HashMap<>();
			Map<Integer, Double> distinct = new HashMap<>();
			for (DirectorSim.Result r : runs) {
				tracesH += r.stageTicks(Stage.TRACES) / (double) hour;
				proximityH += (r.stageTicks(Stage.PROXIMITY) + r.stageTicks(Stage.TELLING)) / (double) hour;
				long proximityAt = r.stageAt(Stage.PROXIMITY);
				beatRuns += proximityAt >= 0 ? 1 : 0;
				boolean beat = false;
				boolean hunted = false;
				List<Long> times = new ArrayList<>();
				for (DirectorSim.Event e : r.met()) {
					// The wave's moments that are no card (R3-P) count as its fires.
					boolean moment = e.kind() == DirectorSim.Kind.MOMENT;
					all += e.kind() == DirectorSim.Kind.FIRE || moment ? 1 : 0;
					CardInfo card = byId.get(e.cardId());
					String f = feature(e.cardId());
					if (card == null && !moment || f == null) {
						continue;
					}
					wave += e.kind() == DirectorSim.Kind.FIRE || moment ? 1 : 0;
					if (!"33".equals(e.cardId())) {
						// The most in an hour is the director's (its cards and the crumbs): 33 comes when the player goes down.
						times.add(e.play());
					}
					if (moment ? !e.stage().atLeast(Stage.TRACES) : !e.stage().atLeast(card.earliestStage()) || e.stage() == Stage.ALONE) {
						early++;
					}
					if (e.stage() == Stage.TRACES) {
						traces++;
					} else if (e.stage().atLeast(Stage.PROXIMITY)) {
						proximity++;
						proximityReal += e.fake() ? 0 : 1;
						proximityPlace += !e.fake() && NEEDS_A_PLACE.contains(f) ? 1 : 0;
					}
					if (!beat && !e.fake() && proximityAt >= 0 && e.play() >= proximityAt) {
						beat = true;
						beatBy += e.play() - proximityAt <= hour * 3 / 2 ? 1 : 0;
					}
					if (!hunted && ScPacing.HUNTS.contains(e.cardId())) {
						hunted = true;
						hunts.add((e.play() - r.startPlay) / (double) hour);
					}
				}
				for (int i = 0; i < times.size(); i++) {
					int n = 0;
					for (int j = i; j < times.size() && times.get(j) - times.get(i) < hour; j++) {
						n++;
					}
					most = Math.max(most, n);
				}
				List<Long> ends = r.events.stream().filter(e -> e.kind() == DirectorSim.Kind.SESSION_END).map(DirectorSim.Event::play).toList();
				for (int n : List.of(3, 5)) {
					if (ends.size() < n) {
						continue;
					}
					long end = ends.get(n - 1);
					sessionRuns.merge(n, 1, Integer::sum);
					Set<String> features = new HashSet<>();
					for (DirectorSim.Event e : r.met()) {
						String f = feature(e.cardId());
						if (f != null && !e.fake() && e.play() <= end) {
							features.add(f);
						}
					}
					for (String f : features) {
						met.computeIfAbsent(n, k -> new HashMap<>()).merge(f, 1, Integer::sum);
					}
					hunt.merge(n, features.contains("25") || features.contains("26") ? 1 : 0, Integer::sum);
					distinct.merge(n, (double) features.size(), Double::sum);
				}
			}
			hunts.sort(null);
			return new Experience(tracesH <= 0 ? 0 : traces / tracesH, proximityH <= 0 ? 0 : proximity / proximityH,
					proximityH <= 0 ? 0 : proximityReal / proximityH, all == 0 ? 0 : wave / (double) all, most, early, beatRuns, beatBy,
					hunts.size() * 2 <= runs.size() ? Double.POSITIVE_INFINITY : hunts.get(runs.size() / 2), sessionRuns, met, hunt, distinct,
					proximityH <= 0 ? 0 : proximityPlace / proximityH);
		}

		/** The share of the runs of {@code n} sessions that met this feature for real. */
		double met(int n, String feature) {
			int runs = sessionRuns.getOrDefault(n, 0);
			return runs == 0 ? 0 : met.getOrDefault(n, Map.of()).getOrDefault(feature, 0) / (double) runs;
		}

		double hunt(int n) {
			int runs = sessionRuns.getOrDefault(n, 0);
			return runs == 0 ? 0 : hunt.getOrDefault(n, 0) / (double) runs;
		}

		double distinct(int n) {
			int runs = sessionRuns.getOrDefault(n, 0);
			return runs == 0 ? 0 : distinct.getOrDefault(n, 0.0) / runs;
		}

		double beatShare() {
			return beatRuns == 0 ? 0 : beatBy / (double) beatRuns;
		}

		String summary() {
			StringBuilder out = new StringBuilder(String.format(Locale.ROOT,
					"the second wave: Traces %.2f/h, from Proximity %.2f/h (%.2f real: %.2f needing a place, %.2f not), %.1f%% of"
							+ " every fire, at most %d in an hour; the first real one by Proximity + 1.5 h in %.0f%%; the first hunt's median %.1f h",
					tracesPerHour, proximityPerHour, proximityRealPerHour, proximityPlaceRealPerHour, proximityRealPerHour - proximityPlaceRealPerHour,
					100 * share, mostInAnHour, 100 * beatShare(), firstHuntMedian));
			for (int n : List.of(3, 5)) {
				out.append(String.format(Locale.ROOT, "; %d sessions (%d runs): %.2f features, a hunt %.0f%% |", n, sessionRuns.getOrDefault(n, 0), distinct(n),
						100 * hunt(n)));
				for (String f : FEATURES) {
					out.append(String.format(Locale.ROOT, " %s %.0f%%", f, 100 * met(n, f)));
				}
			}
			return out.toString();
		}
	}

	/** The first accident of any kind, the hunts' included: its median hour over these runs (infinity if half had none). */
	static double firstAccidentOfAnyKind(List<DirectorSim.Result> runs, Map<String, CardInfo> byId) {
		List<Double> firsts = new ArrayList<>();
		for (DirectorSim.Result r : runs) {
			for (DirectorSim.Event e : r.fires()) {
				CardInfo card = byId.get(e.cardId());
				if (card != null && card.has(CardTag.ACCIDENT)) {
					firsts.add((e.play() - r.startPlay) / (double) r.rules.hourTicks);
					break;
				}
			}
		}
		firsts.sort(null);
		return firsts.size() * 2 <= runs.size() ? Double.POSITIVE_INFINITY : firsts.get(runs.size() / 2);
	}
	static final CardInfo MAJOR = DirectorTestSupport.card("t_major", Tier.MAJOR, Stage.PROXIMITY, false, CardTag.SCAR);
	static final CardInfo AMBIENT = DirectorTestSupport.card("t_ambient", Tier.AMBIENT, Stage.ALONE, false, CardTag.SOUND);

	/** A hand-driven env: what fits, what is called, what fired and whether as a fake. */
	static final class PaceEnv implements DirectorBrain.Env {
		Stage stage = Stage.PROXIMITY;
		double tension;
		Predicate<CardInfo> fits = card -> true;
		Predicate<CardInfo> called = card -> false;
		List<DirectorBrain.Sharer> sharers = List.of();
		final List<String> fired = new ArrayList<>();
		final List<Boolean> fakes = new ArrayList<>();
		final List<Long> at = new ArrayList<>();
		long now;

		@Override
		public Stage stage() {
			return stage;
		}

		@Override
		public void setStage(Stage stage) {
			this.stage = stage;
		}

		@Override
		public double attention() {
			return 10;
		}

		@Override
		public double tension() {
			return tension;
		}

		@Override
		public void addTension(double delta, String reason) {
			tension = Math.max(0, Math.min(100, tension + delta));
		}

		@Override
		public boolean contextFits(CardInfo card) {
			return fits.test(card);
		}

		@Override
		public FireResult fire(CardInfo card, boolean fake) {
			fired.add(card.id());
			fakes.add(fake);
			at.add(now);
			return FireResult.FIRED;
		}

		@Override
		public List<DirectorBrain.Sharer> sharers() {
			return sharers;
		}

		@Override
		public Optional<FogSpell> fogSpell() {
			return Optional.empty();
		}

		@Override
		public boolean called(CardInfo card) {
			return called.test(card);
		}
	}

	/** Steps one player for {@code ticks} director ticks from {@code clock}, the env's {@code now} following. */
	static DirectorBrain.Clock run(DirectorBrain brain, DirectorTestSupport.Solo solo, PaceEnv env, DirectorBrain.Clock clock, int ticks, RandomSource random) {
		for (int i = 0; i < ticks; i++) {
			clock = clock.plus(brain.rules().tickInterval);
			env.now = clock.playTicks();
			env.tension = 0;
			solo.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		}
		return clock;
	}

	/**
	 * The trespass's call (R10-4): a trespass in one of his places within one in-game day calls a hunt ({@link ScPacing#calls})
	 * and makes 26's night one with no fog spell ({@code CallTrap.dark}); a day and a bit later, nothing; never without a
	 * trespass.
	 */
	@GameTest
	public void aTrespassCallsAHuntThatNightAndItsCallNeedsNoFog(GameTestHelper helper) {
		helper.assertTrue(ScPacing.calls(1000, 1000 + 23_999) && ScPacing.calls(1000, 1000 + ScPacing.CALL_TICKS), "within the day");
		helper.assertFalse(ScPacing.calls(1000, 1000 + ScPacing.CALL_TICKS + 1) || ScPacing.calls(-1, 5000) || ScPacing.calls(5000, 4000), "outside it");
		helper.assertTrue(CallTrap.CALL_TICKS == ScPacing.CALL_TICKS && CallTrap.calls(1000, 1000 + CallTrap.CALL_TICKS)
				&& !CallTrap.calls(1000, 1001 + CallTrap.CALL_TICKS) && !CallTrap.calls(-1, 10) && !CallTrap.calls(5000, 4000), "26's own window");
		helper.assertTrue(ScPacing.called("accident_sc26", 1000, 2000) && !ScPacing.called("sc_23", 1000, 2000), "only the hunts are called");
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ServerLevel level = helper.getLevel();
		long now = level.getServer().overworld().getGameTime();
		boolean[] night = {true};
		boolean[] fog = {false};
		CallTrap.Env env = new CallTrap.Env(new com.forzacode.a1016_02.accident.sc2.s26.Sc26Config(), new com.forzacode.a1016_02.accident.sc2.HuntData(),
				l -> List.of(), () -> night[0], () -> fog[0], () -> 7, () -> true, () -> null, false);
		helper.assertFalse(CallTrap.dark(player, env), "a clear night with no trespass");
		Sc2Data data = WorldData.get(level.getServer()).sc2();
		data.trespass(player.getUUID(), now);
		helper.assertTrue(CallTrap.dark(player, env), "a clear night after a trespass");
		night[0] = false;
		helper.assertFalse(CallTrap.dark(player, env), "a day after a trespass");
		night[0] = true;
		data.trespass(player.getUUID(), now + 1000);
		helper.assertFalse(CallTrap.dark(player, env), "a trespass in the future (a clock that went back) calls nothing");
		fog[0] = true;
		helper.assertTrue(CallTrap.dark(player, env), "a fog night");
		helper.succeed();
	}

	/**
	 * 01+: inside a place's interior, or within the places' radius (32) of its way in, is "at his places"; 33 off, another
	 * level or no place known is not. Over a place of the test's own (a line's plane, whose inside is its box).
	 */
	@GameTest
	public void atHisPlacesIsInsideOrWithinThirtyTwoOfTheWayIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Sc2Data data = new Sc2Data();
		BlockPos mouth = new BlockPos(-6_100_000, 70, 6_100_200);
		Remains.Place place = new Remains.Place(Remains.Kind.LINE, level.dimension(), new BoundingBox(-6_100_000, 64, 6_100_000, -6_100_000, 200, 6_100_400),
				new BlockPos(-6_100_000, 65, 6_100_100), mouth, Direction.SOUTH, Optional.empty(), 1L, 0);
		data.add(Sc2Data.Known.of(place, "s19", new Start(place.anchor(), Direction.SOUTH, 0, 1L), new CompoundTag()));
		RemainsImpl remains = RemainsImpl.over(data);
		int reach = new Sc01Config().radius;
		helper.assertTrue(DirectorImpl.atRemains(remains, level, new BlockPos(-6_100_000, 120, 6_100_300), reach), "inside the plane");
		helper.assertTrue(DirectorImpl.atRemains(remains, level, mouth.offset(31, 0, 0), reach), "31 from the way in");
		helper.assertTrue(DirectorImpl.atRemains(remains, level, mouth.offset(20, 20, 10), reach), "within 32 (3D) of the way in");
		helper.assertFalse(DirectorImpl.atRemains(remains, level, mouth.offset(33, 0, 0), reach), "33 from the way in");
		helper.assertFalse(DirectorImpl.atRemains(remains, level, mouth.offset(20, 30, 0), reach), "36 (3D) from the way in");
		helper.assertFalse(DirectorImpl.atRemains(new Remains.Stub(), level, mouth, reach), "no place known");
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);
		helper.assertFalse(nether != null && DirectorImpl.atRemains(remains, nether, mouth, reach), "another level");
		helper.succeed();
	}

	/**
	 * 01+: an answer of his places ({@code REMAINS_ANSWERED}) is remembered for that player, into their pacing, at the way
	 * in when they are not here; nothing for a player the director keeps no pacing for.
	 */
	@GameTest
	public void anAnswerOfHisPlacesIsRememberedAsAPlaceOfThePlayers(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		DirectorMemory memory = new DirectorMemory();
		UUID ana = new UUID(0x5C29L, 1L);
		UUID nobody = new UUID(0x5C29L, 2L);
		PacingMemory pacing = memory.pacing(ana, 0);
		BlockPos mouth = new BlockPos(-6_200_000, 70, 6_200_000);
		Remains.Place place = new Remains.Place(Remains.Kind.PYRAMID, level.dimension(), new BoundingBox(-6_200_100, 64, 6_200_000, -6_200_000, 160, 6_200_100),
				new BlockPos(-6_200_050, 60, 6_200_050), mouth, Direction.EAST, Optional.of(new BlockPos(-6_200_050, 160, 6_200_050)), 2L, 0);
		boolean on = com.forzacode.a1016_02.core.SelfCreated.enabled();
		boolean remembered = DirectorImpl.rememberAnswer(level, memory, place, ana);
		helper.assertTrue(remembered == on, "remembered " + remembered + " with the layer " + (on ? "on" : "off"));
		if (on) {
			List<PlaceMemory.Place> places = pacing.places().places();
			helper.assertTrue(places.size() == 1 && places.getFirst().pos().equals(mouth) && places.getFirst().tier() == Places.ANSWER_TIER
					&& places.getFirst().dimension().equals(level.dimension()), "the place: " + places);
		}
		helper.assertFalse(DirectorImpl.rememberAnswer(level, memory, place, nobody) || memory.find(nobody).isPresent(), "a player without a pacing got one");
		helper.succeed();
	}

	static boolean within(double now, double was) {
		return was <= 0 ? now <= 0 : Math.abs(now / was - 1) <= 0.15;
	}
}
