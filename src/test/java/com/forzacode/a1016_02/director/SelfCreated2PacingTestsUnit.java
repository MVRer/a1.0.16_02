package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.AMBIENT;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.DESIGN;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.Experience;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.LAYER;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.MAJOR;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.PaceEnv;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.Row;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.firstAccidentOfAnyKind;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.run;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.runs;
import static com.forzacode.a1016_02.director.SelfCreated2PacingTests.within;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.accident.sc2.s25.Sc25Config;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.director.sc.PlaceMemory;
import com.forzacode.a1016_02.director.sc.Places;
import com.forzacode.a1016_02.director.sc.Sc01Config;
import com.forzacode.a1016_02.director.sc.ScPacing;
import com.forzacode.a1016_02.director.sc.SimFits;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2PacingTests} (no world needed). */
class SelfCreated2PacingTestsUnit {
	@BeforeAll
	static void mod() {
		Mc.mod();
	}

	/** A second-wave card id by its shape (sc_16 to sc_39, a letter or none after it), or one of the hunts' planner cards. */
	private static final String WAVE2_ID = "sc_(1[6-9]|[23]\\d)\\D*|accident_sc2\\d";

	/**
	 * Every second-wave card is in the registered deck with its row of the design's table, and no other card has a
	 * second-wave id; the layer's pacing names exactly them (the group: every one; the beats: 23 then 21; the own clock:
	 * the hunts); each has a dry-run moment of its own: a chance a look below the usual dice, or a night's for a dark one.
	 */
	@Test
	void everySecondWaveCardIsInTheDeckWithTheDesignsRow() {
		List<CardInfo> deck = DirectorTestSupport.registryDeck();
		List<String> wave2 = deck.stream().map(CardInfo::id).filter(id -> id.matches(WAVE2_ID)).sorted().toList();
		assertTrue(wave2.size() == DESIGN.size() && DESIGN.keySet().containsAll(wave2), "the second wave's cards: " + wave2 + ", the design: "
				+ DESIGN.keySet());
		double usual = new DirectorConfig().simFitChance;
		for (CardInfo card : deck) {
			Row row = DESIGN.get(card.id());
			if (row == null) {
				assertFalse(ScPacing.WAVE.contains(card.id()), card.id() + " is paced as the second wave");
				continue;
			}
			Row now = new Row(card.tier(), card.earliestStage(), card.tags(), card.habits(), card.hasFake());
			assertTrue(row.equals(now), card.id() + ": " + now + ", the design says " + row);
			assertTrue(!card.earliestStage().atLeast(Stage.TELLING) && card.earliestStage().atLeast(Stage.TRACES), card.id() + " is not from Traces");
			Double chance = SimFits.CHANCES.get(card.id());
			boolean dark = SimFits.DARK.contains(card.id());
			assertTrue(chance != null && chance > 0 && (dark ? chance <= 1 : chance < usual), card.id() + "'s dry-run chance " + chance);
		}
		assertTrue(ScPacing.WAVE.equals(DESIGN.keySet()), "the group: " + ScPacing.WAVE);
		assertTrue(ScPacing.BEATS.equals(List.of("sc_23", "sc_21")) && ScPacing.HUNTS.equals(Set.of("accident_sc25", "accident_sc26")),
				"the beats " + ScPacing.BEATS + ", the hunts " + ScPacing.HUNTS);
		for (Set<String> named : List.of(SimFits.ALONE, SimFits.COMPANY, SimFits.DARK, SimFits.FOG, SimFits.CAPS.keySet(), SimFits.CALLED.keySet())) {
			assertTrue(DESIGN.keySet().containsAll(named), "a dry-run rule names a card outside the wave: " + named);
		}
		assertTrue(SimFits.DARK.containsAll(ScPacing.HUNTS) && SimFits.ALONE.containsAll(ScPacing.HUNTS), "the hunts are dark and alone");
	}

	/**
	 * The guardrails with both waves (see the class), in the first wave's four cases (every card at its own dice, with
	 * {@code sc01}'s dread share and 01+'s share at his places, with every card of the layer never fitting, with every one
	 * fitting 2% a look) and every tempo: D-070's first hour, every hard limit, DESIGN 4b's rates within 15% of the deck
	 * without the layer; the traps on the accident clock: never earlier, and their first one's median within a quarter (the
	 * hunts' own quiets and major gap hold them back a little; the first accident of any kind comes earlier); the second
	 * wave never before its stage nor in Alone, never more than two of its moments in an hour, never a fifth of all fires.
	 */
	@Test
	void theDryRunsWithBothWavesKeepTheFirstHourTheLimitsAndTheRates() {
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		List<CardInfo> before = all.stream().filter(LAYER.negate()).toList();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Sc01Config places = new Sc01Config();
		double usual = new DirectorConfig().simFitChance;
		ToDoubleFunction<CardInfo> rare = card -> LAYER.test(card) ? SelfCreatedPacingTests.RARE_FIT : usual;
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> plain = runs(tempo, before, null, null, null);
			DirectorTestSupport.FourB was = DirectorTestSupport.FourB.of(plain, before);
			A1016_02.LOGGER.info("[a1016] sc2 pacing {} without the layer: {}; {}", tempo, was.summary(), DirectorTestSupport.FirstHour.of(plain).summary());
			Map<String, List<DirectorSim.Result>> cases = new LinkedHashMap<>();
			cases.put("every card", runs(tempo, all, null, null, null));
			cases.put("every card, dread share", runs(tempo, all, places, null, null));
			cases.put("the layer never fits, dread share", runs(tempo, all, places, LAYER, null));
			cases.put("the layer fits rarely, dread share", runs(tempo, all, places, null, rare));
			for (Map.Entry<String, List<DirectorSim.Result>> c : cases.entrySet()) {
				List<DirectorSim.Result> runs = c.getValue();
				DirectorTestSupport.FirstHour first = DirectorTestSupport.FirstHour.of(runs);
				DirectorTestSupport.FourB now = DirectorTestSupport.FourB.of(runs, all);
				Experience wave = Experience.of(runs, byId);
				double anyKind = firstAccidentOfAnyKind(runs, byId);
				A1016_02.LOGGER.info("[a1016] sc2 pacing {} {}: {}; {}; the first accident of any kind {} h; {}", tempo, c.getKey(), now.summary(), first.summary(),
						String.format(Locale.ROOT, "%.2f", anyKind), wave.summary());
				String at = tempo + ", " + c.getKey() + ", " + now.summary() + " against " + was.summary() + ": ";
				assertTrue(first.by30() * 4 >= first.runs() * 3 && first.by45() * 10 >= first.runs() * 9 && first.twoOrMore() * 10 >= first.runs() * 7
						&& first.most() <= 5, at + "the first hour: " + first.summary());
				for (DirectorSim.Result run : runs) {
					assertTrue(run.violations.isEmpty(), at + "seed " + run.params.seed + ": " + run.violations);
					List<String> hard = DirectorTestSupport.feltHardLimits(run, all);
					assertTrue(hard.isEmpty(), at + "seed " + run.params.seed + ": " + hard);
				}
				assertTrue(within(now.tracesAmbientsPerHour(), was.tracesAmbientsPerHour()), at + "Traces' ambients moved more than 15%");
				assertTrue(within(now.tracesMinorsPerHour(), was.tracesMinorsPerHour()), at + "Traces' minors moved more than 15%");
				assertTrue(within(now.proximityAmbientsPerHour(), was.proximityAmbientsPerHour()), at + "Proximity's ambients moved more than 15%");
				assertTrue(within(now.proximityMinorsPerHour(), was.proximityMinorsPerHour()), at + "Proximity's minors moved more than 15%");
				assertTrue(within(now.hoursPerMajor(), was.hoursPerMajor()), at + "Proximity's majors moved more than 15%");
				assertTrue(now.firstAccidentMinHours() >= 0.95 * was.firstAccidentMinHours() && now.firstAccidentMedianHours() <= 1.25 * was.firstAccidentMedianHours()
						&& now.firstAccidentMedianHours() >= 0.85 * was.firstAccidentMedianHours(), at + "the traps on the accident clock moved");
				assertTrue(anyKind <= 1.15 * was.firstAccidentMedianHours(), at + "the first accident of any kind came later: " + anyKind);
				assertTrue(wave.beforeStage() == 0, at + wave.beforeStage() + " second-wave fires before their stage or in Alone");
				assertTrue(wave.mostInAnHour() <= 2 && wave.share() <= 0.2, at + "the second wave clusters or crowds: " + wave.summary());
			}
		}
	}

	/**
	 * The experience (R10-1, R10-2, R10-4; FIX-SC2-PACE), every card at its own dice with the dread share, a player out
	 * far from home on three nights of ten ({@link SimFits#NIGHT_OUT}), every tempo: from Proximity one of the wave's
	 * moments every 1.5 to 2.5 h of play (0.38 to 0.67 an hour), Traces at least one in seven hours; the first real one by
	 * 1.5 h into Proximity in four runs of five (the first beat); a player of three sessions has met the held breath four
	 * times in five, of five sessions nine in ten, at least 2.3 features of the wave on average and a hunt in at least 40%
	 * (45% until round 4); the first hunt's median (over every player, a run with none counting as never) by 11 h of play
	 * (10 h until round 4). The per-feature shares are logged for the docs.
	 */
	@Test
	void theSecondWaveIsMetInAPlayersFirstSessions() {
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		for (Tempo tempo : Tempo.values()) {
			Experience wave = Experience.of(runs(tempo, all, new Sc01Config(), null, null), byId);
			A1016_02.LOGGER.info("[a1016] sc2 experience {}: {}", tempo, wave.summary());
			String at = tempo + ": " + wave.summary() + ": ";
			assertTrue(wave.proximityPerHour() >= 0.38 && wave.proximityPerHour() <= 0.67, at + "not one every 1.5 to 2.5 h from Proximity");
			assertTrue(wave.tracesPerHour() >= 0.15, at + "Traces holds almost none");
			assertTrue(wave.beatShare() >= 0.8, at + "the first beat comes late");
			assertTrue(wave.met(3, "23") >= 0.8 && wave.met(5, "23") >= 0.9, at + "the held breath is not met");
			assertTrue(wave.distinct(5) >= 2.3, at + "too few of the wave's features in five sessions");
			// Re-read in round 4 (FIX-R4-P, docs/SELF_CREATED_2_R4.md "Fixed (FIX-R4-P)"; was 45 % and 10 h): his places are
			// about a quarter as dense and arrive over tens of played hours, so the wave is met more through its moments that
			// need no place (sc01 s {0.3, 0.85}) and a hunt waits out their gap more often (the early tempo's first hunt 9.9 h at
			// round 3's s, 11.0 h at round 4's), while fewer visits call one (a hunt by five sessions 49 % with round 3's
			// places, 46 % with round 4's at round 3's s). On 960 other seeds the old bound holds (48 %, 9.6 h in the early tempo).
			assertTrue(wave.hunt(5) >= 0.40 && wave.firstHuntMedian() <= 11, at + "the danger comes late or never");
		}
	}

	/**
	 * Two players (FIX-SC2-PACE, D-098): together they share the first beat (both feel the same one, never a fake) and
	 * never have a hunt (its player alone); apart each has a beat of their own; every limit holds for both.
	 */
	@Test
	void twoPlayersShareTheFirstBeatAndNeverAHuntTogether() {
		List<CardInfo> deck = DirectorTestSupport.registryDeck();
		UUID ana = new UUID(0x5CA1L, 1L);
		UUID ben = new UUID(0x5CA1L, 2L);
		List<DirectorSim.Seat> seats = List.of(new DirectorSim.Seat(ana, 0), new DirectorSim.Seat(ben, 0));
		List<Long> seeds = DirectorApi.tuningSeeds().subList(0, 96);
		int together = 0;
		int apart = 0;
		for (DirectorSim.Sharing sharing : List.of(DirectorSim.Sharing.TOGETHER, DirectorSim.Sharing.APART)) {
			for (DirectorSim.Group group : DirectorTestSupport.groupRuns(Tempo.SLOW_BURN, seats, sharing, seeds)) {
				String at = (sharing == DirectorSim.Sharing.TOGETHER ? "together" : "apart") + ", seed " + group.players.getFirst().params.seed + ": ";
				assertTrue(group.allViolations().isEmpty(), at + group.allViolations());
				List<DirectorSim.Event> beats = new ArrayList<>();
				for (DirectorSim.Result player : group.players) {
					assertTrue(DirectorTestSupport.feltHardLimits(player, deck).isEmpty(), at + DirectorTestSupport.feltHardLimits(player, deck));
					long proximity = player.stageAt(Stage.PROXIMITY);
					DirectorSim.Event beat = player.felt().stream().filter(e -> proximity >= 0 && e.play() >= proximity && ScPacing.BEATS.contains(e.cardId())
							&& !e.fake()).findFirst().orElse(null);
					beats.add(beat);
					if (sharing == DirectorSim.Sharing.TOGETHER) {
						assertTrue(player.felt().stream().noneMatch(e -> ScPacing.HUNTS.contains(e.cardId())), at + "a hunt beside a friend");
					}
				}
				if (beats.get(0) != null && beats.get(1) != null) {
					boolean shared = beats.get(0).cardId().equals(beats.get(1).cardId()) && beats.get(0).dayTicks() == beats.get(1).dayTicks();
					if (sharing == DirectorSim.Sharing.TOGETHER) {
						assertTrue(shared && (beats.get(0).kind() == DirectorSim.Kind.FELT) != (beats.get(1).kind() == DirectorSim.Kind.FELT),
								at + "they did not share their first beat: " + beats);
						together++;
					} else {
						assertTrue(beats.stream().allMatch(e -> e.kind() == DirectorSim.Kind.FIRE), at + "apart, a beat was felt: " + beats);
						apart++;
					}
				}
			}
		}
		A1016_02.LOGGER.info("[a1016] sc2 beats: {} pairs together shared one, {} pairs apart had one each", together, apart);
		assertTrue(together >= 70 && apart >= 70, "too few beats to tell: " + together + " together, " + apart + " apart");
	}

	// --- the brain's rules, on cards of the test's own ---

	private static final CardInfo BEAT_A = DirectorTestSupport.card("t_beat_a", Tier.MINOR, Stage.PROXIMITY, true, CardTag.MOB);
	private static final CardInfo BEAT_B = DirectorTestSupport.card("t_beat_b", Tier.MINOR, Stage.TRACES, true, CardTag.MOB);
	private static final CardInfo GROUP_A = DirectorTestSupport.card("t_group_a", Tier.MINOR, Stage.TRACES, true, CardTag.MOB);
	private static final CardInfo GROUP_B = DirectorTestSupport.card("t_group_b", Tier.MINOR, Stage.TRACES, false, CardTag.ITEM);
	private static final CardInfo MAIN_A = DirectorTestSupport.card("t_main_a", Tier.MINOR, Stage.TRACES, false, CardTag.SOUND);
	private static final CardInfo MAIN_B = DirectorTestSupport.card("t_main_b", Tier.MINOR, Stage.TRACES, false, CardTag.SCAR);
	private static final CardInfo HUNT = DirectorTestSupport.card("t_hunt", Tier.MAJOR, Stage.PROXIMITY, false, CardTag.ACCIDENT);
	private static final CardInfo TRAP = DirectorTestSupport.card("t_trap", Tier.MAJOR, Stage.PROXIMITY, false, CardTag.ACCIDENT);

	/** Rules for the brain tests: the layer's pacing cleared, a minor due every look (the gaps still hold), no quiets. */
	private static DirectorRules testRules() {
		DirectorRules rules = DirectorTestSupport.rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		ScPacing.clear(rules);
		rules.minorsPerHourMin = 500;
		rules.minorsPerHourMax = 500;
		rules.tracesMinorsPerHour = 500;
		rules.rateRefractory = 0;
		rules.tensionThreshold = 1e9;
		rules.emptySessionChance = 0;
		rules.fakeChance = 1.0;
		rules.firstHourMaxFires = -1;
		return rules;
	}

	/**
	 * The first beat (R10-2): from Proximity, the first beat's card is the minor tier's next draw at the first look its
	 * moment fits, at dusk or at night at first, never a fake (every fakeable card is a fake in these rules); a moment that
	 * does not come is never held (the tier's other cards fire meanwhile); the windows run on active play, and the next
	 * beat takes over when one is over; the first that comes ends them.
	 */
	@Test
	void theFirstBeatComesAtItsFirstFittingLookNeverFakeNeverHeld() {
		DirectorRules rules = testRules();
		long minute = rules.hourTicks / 60;
		rules.beats = List.of(new DirectorRules.Beat(BEAT_A.id(), 60 * minute), new DirectorRules.Beat(BEAT_B.id(), 30 * minute));
		rules.beatDarkFirst = 20 * minute;
		DirectorBrain brain = new DirectorBrain(rules, List.of(BEAT_A, BEAT_B, MAIN_A, MAIN_B, AMBIENT), 200);
		RandomSource random = RandomSource.create(5);

		// Morning (time of day 1000): the beat looks only at dusk or night for its first 20 minutes; its moment is there.
		DirectorTestSupport.Solo solo = DirectorTestSupport.pinned(rules);
		PaceEnv env = new PaceEnv();
		DirectorBrain.Clock clock = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS + 1000);
		solo.startAt(clock);
		clock = run(brain, solo, env, clock, 16, random);
		assertFalse(env.fired.contains(BEAT_A.id()), "the beat came in the morning: " + env.fired);
		assertTrue(solo.pacing.beatFrom() >= 0 && !solo.pacing.beatDone(), "the beats' window did not open");
		// On to dusk (12000): the next minor is the beat, real.
		while (Math.floorMod(clock.dayTicks(), DirectorBrain.DAY_TICKS) < 12_000 || Math.floorMod(clock.dayTicks(), DirectorBrain.DAY_TICKS) >= 23_000) {
			clock = run(brain, solo, env, clock, 1, random);
		}
		clock = run(brain, solo, env, clock, 60, random);
		int index = env.fired.indexOf(BEAT_A.id());
		assertTrue(index >= 0 && !env.fakes.get(index), "the beat at dusk: " + env.fired + " " + env.fakes);
		assertTrue(solo.pacing.beatDone(), "the beat came and the beats go on");
		assertTrue(env.fakes.stream().filter(fake -> !fake).count() >= 1 && env.fired.stream().filter(id -> id.equals(BEAT_A.id())).count() == 1,
				"one beat only: " + env.fired);

		// Its moment never comes: never held, the tier fires its other cards; after 60 + 30 minutes of active play it is over.
		solo = DirectorTestSupport.pinned(rules);
		env = new PaceEnv();
		env.fits = card -> !card.id().equals(BEAT_A.id()) && !card.id().equals(BEAT_B.id());
		clock = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS + 13_000);
		solo.startAt(clock);
		boolean everHeld = false;
		for (int i = 0; i < 200; i++) {
			clock = run(brain, solo, env, clock, 1, random);
			everHeld |= solo.pacing.beatHeld != null;
			if (i == 130) {
				DirectorRules.Beat beat = brain.currentBeat(solo.pacing, clock);
				assertTrue(beat != null && beat.cardId().equals(BEAT_B.id()), "the second beat after the first's window: " + beat);
			}
		}
		assertFalse(everHeld, "a beat whose moment did not come was held as a beat");
		assertTrue(env.fired.stream().filter(id -> id.startsWith("t_main")).count() >= 4, "the tier's other cards did not fire: " + env.fired);
		assertTrue(solo.pacing.beatDone() && brain.currentBeat(solo.pacing, clock) == null, "the beats' windows are not over");

		// A friend beside them who already had the beat: never drawn while they stand together; a felt beat ends it.
		solo = DirectorTestSupport.pinned(rules);
		env = new PaceEnv();
		DirectorTestSupport.Solo friend = DirectorTestSupport.pinned(rules);
		friend.pacing.cycleFired.get(Tier.MINOR).add(BEAT_A.id());
		clock = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS + 13_000);
		DirectorBrain.Clock friendClock = clock;
		env.sharers = List.of(new DirectorBrain.Sharer(friend.pacing, friendClock, new PaceEnv(), DirectorBrain.Recorder.NONE));
		solo.startAt(clock);
		clock = run(brain, solo, env, clock, 40, random);
		assertFalse(env.fired.contains(BEAT_A.id()), "drawn beside a friend who had it: " + env.fired);
		DirectorTestSupport.Solo felt = DirectorTestSupport.pinned(rules);
		PaceEnv feltEnv = new PaceEnv();
		DirectorTestSupport.Solo target = DirectorTestSupport.pinned(rules);
		PaceEnv targetEnv = new PaceEnv();
		DirectorBrain.Clock both = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS + 13_000);
		felt.startAt(both);
		target.startAt(both);
		targetEnv.sharers = List.of(new DirectorBrain.Sharer(felt.pacing, both, feltEnv, DirectorBrain.Recorder.NONE));
		for (int i = 0; i < 240 && !targetEnv.fired.contains(BEAT_A.id()); i++) {
			both = both.plus(rules.tickInterval);
			targetEnv.now = both.playTicks();
			targetEnv.sharers = List.of(new DirectorBrain.Sharer(felt.pacing, both, feltEnv, DirectorBrain.Recorder.NONE));
			target.step(brain, both, targetEnv, random, DirectorBrain.Recorder.NONE);
		}
		assertTrue(targetEnv.fired.contains(BEAT_A.id()) && felt.pacing.beatDone() && target.pacing.beatDone(), "a shared beat ends both: "
				+ targetEnv.fired + ", the friend's done " + felt.pacing.beatDone());
	}

	/**
	 * The group (FIX-SC2-PACE): its share of the minor draws takes a group card whose moment fits at that look (one that
	 * does not is never held: the rest of the deck draws); two group moments are at least the gap apart (a held group card
	 * goes back when the gap starts); the same group card not again within its repeat; and with no group card fitting, the
	 * tier fires the rest as ever.
	 */
	@Test
	void theGroupTakesItsShareOnlyForMomentsThatAreThere() {
		DirectorRules rules = testRules();
		long minute = rules.hourTicks / 60;
		rules.groupCards = Set.of(GROUP_A.id(), GROUP_B.id());
		rules.groupShare.put(Stage.PROXIMITY, new java.util.EnumMap<>(Map.of(Tier.MINOR, 1.0)));
		rules.groupGap = 30 * minute;
		rules.groupRepeat = 3 * rules.hourTicks;
		DirectorBrain brain = new DirectorBrain(rules, List.of(GROUP_A, GROUP_B, MAIN_A, MAIN_B, AMBIENT), 200);
		RandomSource random = RandomSource.create(9);
		DirectorTestSupport.Solo solo = DirectorTestSupport.pinned(rules);
		PaceEnv env = new PaceEnv();
		env.fits = card -> !card.id().equals(GROUP_A.id());
		DirectorBrain.Clock clock = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS);
		solo.startAt(clock);
		boolean heldA = false;
		for (int i = 0; i < 12 * 120; i++) {
			clock = run(brain, solo, env, clock, 1, random);
			heldA |= GROUP_A.id().equals(solo.pacing.held(Tier.MINOR));
		}
		assertFalse(heldA || env.fired.contains(GROUP_A.id()), "a group card whose moment never came was held or fired");
		List<Long> groupAt = new ArrayList<>();
		for (int i = 0; i < env.fired.size(); i++) {
			if (env.fired.get(i).equals(GROUP_B.id())) {
				groupAt.add(env.at.get(i));
			}
		}
		assertTrue(groupAt.size() >= 3, "the group's share did not come: " + env.fired);
		for (int i = 1; i < groupAt.size(); i++) {
			assertTrue(groupAt.get(i) - groupAt.get(i - 1) >= rules.groupRepeat, "the same group card within its repeat: " + groupAt);
		}
		assertTrue(env.fired.stream().filter(id -> id.startsWith("t_main")).count() >= 20, "the rest of the deck did not fire: " + env.fired);

		// Every group card fits: the share takes them, never two within the gap, and the minors' gap holds as ever.
		solo = DirectorTestSupport.pinned(rules);
		env = new PaceEnv();
		rules.groupRepeat = 0;
		clock = new DirectorBrain.Clock(2 * rules.hourTicks, 2 * DirectorBrain.DAY_TICKS);
		solo.startAt(clock);
		run(brain, solo, env, clock, 6 * 120, random);
		long last = Long.MIN_VALUE / 4;
		long lastMinor = Long.MIN_VALUE / 4;
		int group = 0;
		for (int i = 0; i < env.fired.size(); i++) {
			long t = env.at.get(i);
			if (rules.groupCards.contains(env.fired.get(i))) {
				assertTrue(t - last >= rules.groupGap, "two group moments within the gap");
				last = t;
				group++;
			}
			if (env.fired.get(i).startsWith("t_")) {
				assertTrue(t - lastMinor >= rules.minorGap || env.fired.get(i).equals(AMBIENT.id()), "minors within the minor gap");
				lastMinor = env.fired.get(i).equals(AMBIENT.id()) ? lastMinor : t;
			}
		}
		assertTrue(group >= 6, "the group fired " + group + " times in 6 h with a share of 1");
	}

	/**
	 * The hunts' own clock (R10-4): never drawn from the major deck; none before its time (though before the first
	 * accident's), the player's first at its first fitting look whatever the slot; a later one only while the major slot
	 * is due within the pull, or when the world calls it; its own gap; the major gap after any major; never in the
	 * major deck's cycle.
	 */
	@Test
	void theHuntsComeOnTheirOwnClock() {
		DirectorRules rules = testRules();
		long hour = rules.hourTicks;
		rules.ownClockCards = Set.of(HUNT.id());
		rules.ownClockFrom = 3 * hour;
		rules.ownClockGap = 2 * hour;
		rules.ownClockPull = hour;
		rules.firstAccident = 4 * hour;
		rules.majorEvery = new Pacing.TickRange(3 * hour, 3 * hour);
		DirectorBrain brain = new DirectorBrain(rules, List.of(HUNT, TRAP, MAJOR, MAIN_A, AMBIENT), 200);
		RandomSource random = RandomSource.create(13);
		DirectorTestSupport.Solo solo = DirectorTestSupport.pinned(rules);
		solo.pacing.firstDayTicks = -10 * DirectorBrain.DAY_TICKS;
		PaceEnv env = new PaceEnv();
		DirectorBrain.Clock clock = new DirectorBrain.Clock(hour, 2 * DirectorBrain.DAY_TICKS);
		solo.startAt(clock);
		clock = run(brain, solo, env, clock, 4 * 120 - 1, random);
		assertFalse(env.fired.contains(HUNT.id()) && env.at.get(env.fired.indexOf(HUNT.id())) < rules.ownClockFrom, "a hunt before its clock");
		int first = env.fired.indexOf(HUNT.id());
		assertTrue(first >= 0 && env.at.get(first) < rules.firstAccident && !env.fakes.get(first), "the first hunt at its clock: " + env.fired + " " + env.at);
		assertFalse(solo.pacing.cycleFired(Tier.MAJOR).contains(HUNT.id()) || HUNT.id().equals(solo.pacing.held(Tier.MAJOR)), "the hunt in the major deck");
		clock = run(brain, solo, env, clock, 16 * 120, random);
		List<Long> hunts = new ArrayList<>();
		List<Long> majors = new ArrayList<>();
		for (int i = 0; i < env.fired.size(); i++) {
			String id = env.fired.get(i);
			if (id.equals(HUNT.id())) {
				hunts.add(env.at.get(i));
			}
			if (id.equals(HUNT.id()) || id.equals(TRAP.id()) || id.equals(MAJOR.id())) {
				majors.add(env.at.get(i));
			}
		}
		for (int i = 1; i < hunts.size(); i++) {
			assertTrue(hunts.get(i) - hunts.get(i - 1) >= rules.ownClockGap, "two hunts within their own gap: " + hunts);
		}
		for (int i = 1; i < majors.size(); i++) {
			assertTrue(majors.get(i) - majors.get(i - 1) >= rules.majorGap, "two majors within the major gap: " + majors);
		}
		assertTrue(hunts.size() >= 2 && hunts.size() <= 8, "hunts in 20 h: " + hunts);

		// No slot near and not called: no second hunt; called: it comes at once (its gaps open).
		solo = DirectorTestSupport.pinned(rules);
		solo.pacing.firstDayTicks = -10 * DirectorBrain.DAY_TICKS;
		env = new PaceEnv();
		clock = new DirectorBrain.Clock(5 * hour, 2 * DirectorBrain.DAY_TICKS);
		solo.startAt(clock);
		clock = run(brain, solo, env, clock, 4, random);
		assertTrue(env.fired.contains(HUNT.id()), "the first hunt any time after its clock: " + env.fired);
		solo.pacing.nextMajorDue = clock.playTicks() + 10 * hour;
		PaceEnv quiet = new PaceEnv();
		quiet.fits = card -> card.id().equals(HUNT.id());
		clock = run(brain, solo, quiet, clock.plus(3 * hour), 40, random);
		assertFalse(quiet.fired.contains(HUNT.id()), "a later hunt with no slot near and no call: " + quiet.fired);
		quiet.called = card -> card.id().equals(HUNT.id());
		run(brain, solo, quiet, clock, 4, random);
		assertTrue(quiet.fired.contains(HUNT.id()), "a called hunt did not come: " + quiet.fired);
	}

	// --- 01+ ---

	/**
	 * 01+: at one of his places the factor is at least {@code remainsFactor} (1.5, not the away factor), a stronger
	 * place's dread stands, and it never passes {@code maxFactor}; away from them nothing changes.
	 */
	@Test
	void hisPlacesRaiseTheFactorToTheRemainsFactorNeverPastTheMax() {
		Sc01Config cfg = new Sc01Config();
		PlaceMemory memory = new PlaceMemory();
		BlockPos at = new BlockPos(100, 64, 100);
		assertTrue(close(Places.factor(memory, Level.OVERWORLD, at, 0, 0, 72_000, true, cfg), 1.5), "at a place of his");
		assertTrue(close(Places.factor(memory, Level.OVERWORLD, at, 0, 0, 72_000, false, cfg), cfg.awayFactor), "away");
		assertTrue(close(Places.factor(memory, Level.OVERWORLD, at, 0, 0, 72_000, cfg), cfg.awayFactor), "the old form is away");
		Places.rememberAnswer(memory, Level.OVERWORLD, at, 0, 0, cfg);
		Places.rememberAnswer(memory, Level.OVERWORLD, at, 0, 0, cfg);
		Places.rememberAnswer(memory, Level.OVERWORLD, at, 0, 0, cfg);
		assertTrue(memory.places().size() == 3 && memory.places().getFirst().tier() == Tier.MINOR && !memory.places().getFirst().sighting(),
				"an answer is remembered as a minor's place: " + memory.places());
		assertTrue(close(Places.factor(memory, Level.OVERWORLD, at, 0, 0, 72_000, true, cfg), 1.8), "three answers (x1.9) capped at 1.8, not lowered to 1.5");
		assertTrue(close(Places.factor(memory, Level.OVERWORLD, at, 0, 0, 72_000, false, cfg), 1.8), "the answers' places count by themselves");
		Sc01Config low = new Sc01Config();
		low.maxFactor = 1.3;
		assertTrue(close(Places.factor(new PlaceMemory(), Level.OVERWORLD, at, 0, 0, 72_000, true, low), 1.3), "past maxFactor");
	}

	/**
	 * 01+: the dry runs model {@code simRemainsShare} of play at his places at {@code remainsFactor} (never past
	 * {@code maxFactor}); without a share every run is as before, and with play there all the time Traces' minors come
	 * oftener.
	 */
	@Test
	void theDryRunsModelTheShareOfPlayAtHisPlaces() {
		Sc01Config cfg = new Sc01Config();
		DirectorSim.Params params = new DirectorSim.Params().places(cfg);
		assertTrue(params.remainsShare == 0.09 && params.remainsFactor == 1.5, "the share " + params.remainsShare + " at " + params.remainsFactor);
		Sc01Config high = new Sc01Config();
		high.remainsFactor = 2.5;
		assertTrue(new DirectorSim.Params().places(high).remainsFactor == high.maxFactor, "past maxFactor");
		assertTrue(new DirectorSim.Params().remainsShare == 0, "a share by default");
		List<CardInfo> deck = DirectorTestSupport.registryDeck();
		double[] minors = new double[2];
		for (int k = 0; k < 2; k++) {
			Sc01Config there = new Sc01Config();
			there.simDreadShare = 0;
			there.simTrustedShare = 0;
			there.awayFactor = 1.0;
			there.simRemainsShare = k == 0 ? 0 : 1;
			List<DirectorSim.Result> runs = new ArrayList<>();
			for (long seed : DirectorApi.tuningSeeds().subList(0, 48)) {
				DirectorConfig config = new DirectorConfig();
				DirectorRules rules = DirectorRules.from(new Pacing(), config, com.forzacode.a1016_02.debug.Playthrough.profile(seed, Tempo.SLOW_BURN));
				DirectorSim.Params p = DirectorSim.Params.from(config, rules).places(there);
				// The mechanism, not round 4's presence by the hour (R4-P): the share as given all the time.
				p.presence = null;
				p.hours = 12;
				p.seed = seed;
				p.attention = config.attentionNeutral;
				runs.add(DirectorSim.run(rules, deck, Math.max(config.historySize, 1), new DirectorMemory(), Stage.ALONE, 0, new DirectorBrain.Clock(0, 0), p));
			}
			minors[k] = DirectorTestSupport.FourB.of(runs, deck).tracesMinorsPerHour();
		}
		A1016_02.LOGGER.info(String.format(Locale.ROOT, "[a1016] sc2 01+: Traces minors %.3f/h away, %.3f/h always at his places", minors[0], minors[1]));
		assertTrue(minors[1] > minors[0] * 1.05, String.format(Locale.ROOT, "Traces minors %.3f there, %.3f away", minors[1], minors[0]));
	}

	/**
	 * 01+ and FIX-SC2-PACE: {@code sc01} version 3 (opaque keys, hand edits) steps to the current version, and version 4
	 * too: every value kept, o and p and the second wave's pacing (q to z) at their defaults and written under their
	 * letters (p through 0.06, version 5's, and 0.10, version 6's (R3-P), to 0.09, version 7's (R4-P)).
	 */
	@Test
	void theSectionStepsFromThreeOnAddingOnlyItsKeys() {
		Sc01Config fresh = new Sc01Config();
		for (int from : List.of(3, 4)) {
			JsonObject old = new JsonObject();
			old.addProperty("version", from);
			old.addProperty("a", 30);
			old.addProperty("k", 0.8);
			old.addProperty("l", 0.25);
			if (from == 4) {
				old.addProperty("o", 1.4);
				old.addProperty("p", 0.03);
			}
			JsonObject sections = new JsonObject();
			sections.add(Sc01Config.SECTION, old);
			Sc01Config cfg = ModConfig.readSection(sections, Sc01Config.SECTION, Sc01Config.class, Sc01Config::new);
			String at = "from version " + from + ": ";
			assertTrue(cfg.version == Sc01Config.CURRENT && Sc01Config.CURRENT == 7, at + "version " + cfg.version);
			assertTrue(cfg.maxPlaces == 30 && cfg.awayFactor == 0.8 && cfg.simDreadShare == 0.25, at + "a hand edit was lost");
			assertTrue(cfg.remainsFactor == (from == 4 ? 1.4 : 1.5) && cfg.simRemainsShare == 0.09, at + "o and p: " + cfg.remainsFactor + ", "
					+ cfg.simRemainsShare);
			assertTrue(cfg.weights.equals(fresh.weights) && java.util.Arrays.equals(cfg.tracesShares, fresh.tracesShares)
					&& java.util.Arrays.equals(cfg.laterShares, fresh.laterShares) && cfg.gapMinutes == fresh.gapMinutes && cfg.repeatHours == fresh.repeatHours
					&& java.util.Arrays.equals(cfg.beatMinutes, fresh.beatMinutes) && cfg.beatDarkMinutes == fresh.beatDarkMinutes
					&& cfg.huntFromHours == fresh.huntFromHours && cfg.huntGapHours == fresh.huntGapHours && cfg.huntPullMinutes == fresh.huntPullMinutes,
					at + "q to z not at their defaults");
			JsonObject written = new Gson().toJsonTree(cfg).getAsJsonObject();
			for (String key : List.of("o", "p", "q", "r", "s", "t", "u", "v", "w", "x", "y", "z")) {
				assertTrue(written.has(key), at + "not written: " + key + " in " + written.keySet());
			}
			assertFalse(written.has("remainsFactor") || written.has("weights"), at + "a key in words: " + written.keySet());
		}
	}

	/**
	 * FIX-SC2-PACE: {@code sc25} version 1 steps to 2: the day's roll ({@code m}) 0.5 to 1.0 where still 0.5, a hand edit
	 * kept; a file already at 2 keeps its value whatever it is.
	 */
	@Test
	void thePacksDayRollGivesWayToTheOwnClock() {
		double[][] cases = {{1, 0.5, 1.0}, {1, 0.7, 0.7}, {2, 0.5, 0.5}};
		for (double[] c : cases) {
			JsonObject old = new JsonObject();
			old.addProperty("version", (int) c[0]);
			old.addProperty("m", c[1]);
			old.addProperty("k", 4);
			JsonObject sections = new JsonObject();
			sections.add(Sc25Config.SECTION, old);
			Sc25Config cfg = ModConfig.readSection(sections, Sc25Config.SECTION, Sc25Config.class, Sc25Config::new);
			assertTrue(cfg.version == 2 && Sc25Config.CURRENT == 2 && cfg.nightChance == c[2] && cfg.maxPerWorld == 4,
					"version " + (int) c[0] + " with m " + c[1] + ": version " + cfg.version + ", m " + cfg.nightChance + ", k " + cfg.maxPerWorld);
		}
		assertTrue(new Sc25Config().nightChance == 1.0, "the default");
	}

	private static boolean close(double a, double b) {
		return Math.abs(a - b) < 1e-9;
	}
}
