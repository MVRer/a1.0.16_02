package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.DirectorGameTests.flagged;
import static com.forzacode.a1016_02.director.DirectorTestSupport.HOURS;
import static com.forzacode.a1016_02.director.DirectorTestSupport.SEEDS;
import static com.forzacode.a1016_02.director.DirectorTestSupport.card;
import static com.forzacode.a1016_02.director.DirectorTestSupport.fires;
import static com.forzacode.a1016_02.director.DirectorTestSupport.fresh;
import static com.forzacode.a1016_02.director.DirectorTestSupport.playthroughs;
import static com.forzacode.a1016_02.director.DirectorTestSupport.rules;
import static com.forzacode.a1016_02.director.DirectorTestSupport.where;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.core.WorldProfile;
import com.forzacode.a1016_02.director.DirectorSim.Event;
import com.forzacode.a1016_02.director.DirectorSim.Kind;
import com.forzacode.a1016_02.director.DirectorTestSupport.Playthrough;
import com.forzacode.a1016_02.director.DirectorTestSupport.ScriptEnv;
import com.forzacode.a1016_02.director.DirectorTestSupport.Solo;
import com.forzacode.a1016_02.testing.Mc;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link DirectorGameTests} (no world needed). */
class DirectorGameTestsUnit {
	@BeforeAll
	static void mod() {
		Mc.mod();
	}

	@Test
	void directorIsInstalled() {
		assertTrue(Services.director() instanceof DirectorImpl, "the real director is not installed: " + Services.director());
	}

	@Test
	void stagesAdvanceInsideTempoWindows() {
		for (Tempo tempo : Tempo.values()) {
			for (long seed : SEEDS) {
				DirectorRules rules = rules(tempo, Signature.CROSS_ROW);
				long tick = rules.tickInterval;
				double band = rules.attentionBand;
				DirectorSim.Result neutral = fresh(rules, seed, rules.attentionNeutral, HOURS);
				long traces = neutral.stageAt(Stage.TRACES);
				long proximity = neutral.stageAt(Stage.PROXIMITY);
				String at = tempo + "/seed " + seed + ": ";
				assertTrue(traces >= rules.tracesStart.min() && traces <= rules.tracesStart.max() + tick,
						at + "Traces at " + traces + " outside " + rules.tracesStart);
				assertTrue(proximity >= rules.proximityStart.min() && proximity <= rules.proximityStart.max() + tick,
						at + "Proximity at " + proximity + " outside " + rules.proximityStart);
				assertTrue(neutral.events.stream().noneMatch(e -> e.kind() == Kind.STAGE && e.stage().atLeast(Stage.TELLING)),
						at + "the director moved into Telling or Removal on its own");

				// Attention tilts the same rolled points, never past the band.
				DirectorSim.Result high = fresh(rules, seed, 100, HOURS);
				DirectorSim.Result low = fresh(rules, seed, 0, HOURS);
				assertTrue(high.stageAt(Stage.TRACES) <= traces && high.stageAt(Stage.TRACES) >= (long) (rules.tracesStart.min() * (1 - band)) - tick,
						at + "high attention Traces at " + high.stageAt(Stage.TRACES));
				assertTrue(high.stageAt(Stage.PROXIMITY) <= proximity && high.stageAt(Stage.PROXIMITY) >= (long) (rules.proximityStart.min() * (1 - band)) - tick,
						at + "high attention Proximity at " + high.stageAt(Stage.PROXIMITY));
				assertTrue(low.stageAt(Stage.TRACES) >= traces && low.stageAt(Stage.TRACES) <= (long) (rules.tracesStart.max() * (1 + band)) + tick,
						at + "low attention Traces at " + low.stageAt(Stage.TRACES));
				assertTrue(low.stageAt(Stage.PROXIMITY) >= proximity && low.stageAt(Stage.PROXIMITY) <= (long) (rules.proximityStart.max() * (1 + band)) + tick,
						at + "low attention Proximity at " + low.stageAt(Stage.PROXIMITY));
			}
		}
	}

	@Test
	void tellingOnlyFromTheEvent() {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		DirectorBrain brain = new DirectorBrain(rules, SyntheticDeck.cards(), 100);
		ScriptEnv env = new ScriptEnv(Stage.PROXIMITY, 0, rules.attentionNeutral);
		Solo memory = new Solo();
		RandomSource random = RandomSource.create(5);
		DirectorBrain.Clock clock = new DirectorBrain.Clock(0, 0);
		for (int i = 0; i < 2000; i++) {
			clock = clock.plus(rules.tickInterval);
			memory.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		}
		assertTrue(env.stage == Stage.PROXIMITY, "no timed fallback into Telling (D-006), got " + env.stage);

		// D-041: writing near his traces counts as telling but never moves the stage, in any stage before Telling.
		WorldMemory world = memory.world;
		DirectorBrain.Clock day5 = new DirectorBrain.Clock(clock.playTicks(), 5 * DirectorBrain.DAY_TICKS + 100);
		for (Stage before : List.of(Stage.ALONE, Stage.TRACES, Stage.PROXIMITY)) {
			env.stage = before;
			world.lastTellingDay = -1;
			world.obeyCounted = true;
			assertFalse(brain.onTelling(world, day5, env, false, DirectorBrain.Recorder.NONE), "writing near his traces started Telling in " + before);
			assertTrue(env.stage == before, "writing near his traces moved " + before + " to " + env.stage);
			assertTrue(world.lastTellingDay == 5 && !world.obeyCounted, "writing near his traces did not count as telling");
		}
		// Only naming him starts Stage 3.
		world.lastTellingDay = -1;
		assertTrue(brain.onTelling(world, day5, env, true, DirectorBrain.Recorder.NONE) && env.stage == Stage.TELLING,
				"naming him did not start Telling, got " + env.stage);
		assertTrue(world.lastTellingDay == 5, "naming him did not count as telling");
		assertFalse(brain.onTelling(world, day5, env, true, DirectorBrain.Recorder.NONE), "Telling started twice");
		env.stage = Stage.REMOVAL;
		assertFalse(brain.onTelling(world, day5, env, true, DirectorBrain.Recorder.NONE) || env.stage != Stage.REMOVAL, "Telling replaced Removal");
	}

	/** OBEYED_AFTER_STOP fires after obeyDays quiet days and the flag director:obeyed_after_stop follows it. */
	@Test
	void obeyedAfterStopSetsItsFlagUntilTheNextTelling() {
		HerobrineState state = new HerobrineState();
		WorldMemory memory = new WorldMemory();
		assertFalse(DirectorTriggers.obeyRule(state, memory, 10, 3) || state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "fired without Stop.");
		state.setStopFired(true);
		assertFalse(DirectorTriggers.obeyRule(state, memory, 10, 3) || DirectorTriggers.obeyRule(state, memory, 12, 3), "fired too early");
		assertFalse(state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "the flag came before the rule fired");
		assertTrue(DirectorTriggers.obeyRule(state, memory, 13, 3) && state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "three quiet days did not fire");
		assertFalse(DirectorTriggers.obeyRule(state, memory, 14, 3), "fired twice");
		assertTrue(state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "the flag went while they kept obeying");
		// A telling: the wait starts over, and the flag goes.
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		new DirectorBrain(rules, SyntheticDeck.cards(), 100).onTelling(memory, new DirectorBrain.Clock(0, 15 * DirectorBrain.DAY_TICKS), new ScriptEnv(Stage.TELLING,
				0, rules.attentionNeutral), false, DirectorBrain.Recorder.NONE);
		assertFalse(DirectorTriggers.obeyRule(state, memory, 15, 3) || state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "the flag stayed after a telling");
		assertTrue(DirectorTriggers.obeyRule(state, memory, 18, 3) && state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "it did not fire again");
		state.setStopFired(false);
		DirectorTriggers.obeyRule(state, memory, 19, 3);
		assertFalse(state.hasFlag(DirectorFlags.OBEYED_AFTER_STOP), "the flag stayed without Stop.");
	}

	@Test
	void signaturesWaitForTheirStage() {
		CardInfo early = card("sig_from_alone", Tier.SIGNATURE, Stage.ALONE, false);
		CardInfo traces = card("sig_from_traces", Tier.SIGNATURE, Stage.TRACES, false);
		CardInfo late = card("sig_from_proximity", Tier.SIGNATURE, Stage.PROXIMITY, false);
		List<CardInfo> deck = List.of(early, traces, late);
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		rules.minAnyGap = 0;
		assertTrue(rules.signatureMinStage == Stage.TRACES, "signatures start in " + rules.signatureMinStage + ", expected Traces by default");
		DirectorBrain brain = new DirectorBrain(rules, deck, 10);
		assertTrue(brain.minStage(early) == Stage.TRACES && brain.minStage(late) == Stage.PROXIMITY, "minimum stages");
		int ticks = (int) (4 * rules.hourTicks / rules.tickInterval);

		ScriptEnv alone = DirectorTestSupport.drive(brain, DirectorTestSupport.pinned(rules), Stage.ALONE, ticks, 3, DirectorBrain.Recorder.NONE);
		assertTrue(alone.fired.isEmpty(), "a signature fired in Alone: " + alone.fired);
		ScriptEnv inTraces = DirectorTestSupport.drive(brain, DirectorTestSupport.pinned(rules), Stage.TRACES, ticks, 3, DirectorBrain.Recorder.NONE);
		assertTrue(new HashSet<>(inTraces.fired).equals(Set.of(early.id(), traces.id())) && inTraces.fired.size() == 2,
				"Traces should fire the two Traces-ready signatures once each: " + inTraces.fired);
		ScriptEnv inProximity = DirectorTestSupport.drive(brain, DirectorTestSupport.pinned(rules), Stage.PROXIMITY, ticks, 3, DirectorBrain.Recorder.NONE);
		assertTrue(inProximity.fired.size() == 3 && new HashSet<>(inProximity.fired).size() == 3, "Proximity should fire all three once: " + inProximity.fired);

		// The config minimum applies on top of each card's own stage.
		rules.signatureMinStage = Stage.PROXIMITY;
		DirectorBrain strict = new DirectorBrain(rules, deck, 10);
		ScriptEnv strictTraces = DirectorTestSupport.drive(strict, DirectorTestSupport.pinned(rules), Stage.TRACES, ticks, 3, DirectorBrain.Recorder.NONE);
		assertTrue(strictTraces.fired.isEmpty(), "signatures fired in Traces with a Proximity minimum: " + strictTraces.fired);
	}

	@Test
	void decksNeverRepeatUntilExhausted() {
		int repeats = 0;
		int refills = 0;
		List<CardInfo> synthetic = SyntheticDeck.cards();
		for (Playthrough p : playthroughs()) {
			Map<Tier, Set<String>> cycle = new EnumMap<>(Tier.class);
			Map<Tier, String> last = new EnumMap<>(Tier.class);
			Map<Tier, Long> lastProgress = new EnumMap<>(Tier.class);
			Set<String> everFired = new HashSet<>();
			// Cards that went back because their moment did not come, parked until these play ticks.
			Map<String, Long> parkedUntil = new HashMap<>();
			String previous = null;
			for (Tier tier : Tier.values()) {
				cycle.put(tier, new HashSet<>());
			}
			for (Event e : p.result().events) {
				if (e.kind() == Kind.DRAW) {
					lastProgress.put(e.tier(), e.dayTicks());
				} else if (e.kind() == Kind.GIVE_UP && e.note().endsWith(DirectorBrain.PARKED)) {
					parkedUntil.put(e.cardId(), e.play() + p.rules().unfitPark);
				} else if (e.kind() == Kind.REFILL) {
					assertFalse(cycle.get(e.tier()).isEmpty(), where(p) + "refilled a deck with nothing fired");
					// No card comes back while one it has not fired could still be drawn in this stage and profile (and is
					// not parked), unless the deck drew nothing for the whole stall.
					List<String> waiting = synthetic.stream().filter(card -> card.tier() == e.tier() && !cycle.get(e.tier()).contains(card.id())
							&& e.play() >= parkedUntil.getOrDefault(card.id(), Long.MIN_VALUE)
							&& !DirectorTestSupport.outOfStageOrProfile(p.rules(), card, e.stage(), everFired)).map(CardInfo::id).toList();
					long stuck = e.dayTicks() - lastProgress.getOrDefault(e.tier(), p.result().startDayTicks);
					assertTrue(waiting.isEmpty() || stuck >= p.rules().deckStall,
							where(p) + e.tier() + " deck reshuffled after " + stuck + " day ticks while " + waiting + " could still be drawn");
					lastProgress.put(e.tier(), e.dayTicks());
					cycle.get(e.tier()).clear();
					refills++;
				} else if (e.kind() == Kind.FIRE) {
					assertFalse(e.cardId().equals(previous), where(p) + e.cardId() + " fired twice in a row");
					assertFalse(e.cardId().equals(last.get(e.tier())), where(p) + e.cardId() + " twice in a row in its deck");
					assertTrue(cycle.get(e.tier()).add(e.cardId()), where(p) + e.cardId() + " repeated before its deck ran out");
					if (!everFired.add(e.cardId())) {
						repeats++;
					}
					last.put(e.tier(), e.cardId());
					previous = e.cardId();
				}
			}
		}
		assertTrue(refills > 0 && repeats > 0, "decks never ran out (refills " + refills + ", repeats " + repeats + "): the test proved nothing");

		// A deck where every card always fits: each cycle is a full permutation before anything comes back.
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		rules.proximityAmbientPerHour = 1000;
		rules.minAnyGap = 0;
		List<CardInfo> deck = List.of(card("a", Tier.AMBIENT, Stage.ALONE, false), card("b", Tier.AMBIENT, Stage.ALONE, false),
				card("c", Tier.AMBIENT, Stage.ALONE, false), card("d", Tier.AMBIENT, Stage.ALONE, false));
		DirectorBrain brain = new DirectorBrain(rules, deck, 100);
		ScriptEnv env = new ScriptEnv(Stage.PROXIMITY, 0, rules.attentionNeutral);
		Solo memory = new Solo();
		RandomSource random = RandomSource.create(77);
		DirectorBrain.Clock clock = new DirectorBrain.Clock(0, 0);
		while (env.fired.size() < 40 && clock.playTicks() < 100 * rules.hourTicks) {
			clock = clock.plus(rules.tickInterval);
			env.tension = 0; // no quiet in this check
			memory.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		}
		assertTrue(env.fired.size() == 40, "only " + env.fired.size() + " fires");
		for (int i = 0; i + 4 <= env.fired.size(); i += 4) {
			assertTrue(new HashSet<>(env.fired.subList(i, i + 4)).size() == 4, "cycle " + env.fired.subList(i, i + 4) + " is not a full deck");
		}
	}

	/** Watches one deck: a repeat inside a cycle, or a reshuffle before every drawable card fired, is a violation. */
	private static final class DeckWatch implements DirectorBrain.Recorder {
		final Set<String> drawable;
		final Set<String> cycle = new HashSet<>();
		final List<String> violations = new ArrayList<>();
		final List<Long> refills = new ArrayList<>();
		final List<Long> fireDays = new ArrayList<>();

		DeckWatch(String... drawable) {
			this.drawable = Set.of(drawable);
		}

		@Override
		public void fired(DirectorBrain.Clock clock, CardInfo card, boolean fake, boolean forced, Stage stage, double tensionAfter) {
			if (!cycle.add(card.id())) {
				violations.add(card.id() + " repeated while " + missing() + " had not fired");
			}
			fireDays.add(clock.dayTicks());
		}

		@Override
		public void refilled(DirectorBrain.Clock clock, Tier tier) {
			if (!cycle.containsAll(drawable)) {
				violations.add("reshuffled at " + clock.dayTicks() + " while " + missing() + " had not fired");
			}
			refills.add(clock.dayTicks());
			cycle.clear();
		}

		Set<String> missing() {
			Set<String> out = new HashSet<>(drawable);
			out.removeAll(cycle);
			return out;
		}
	}

	@Test
	void decksWaitForGatedCards() {
		CardInfo sighting = card("s", Tier.AMBIENT, Stage.ALONE, false, CardTag.SIGHTING);
		CardInfo accident = card("x", Tier.AMBIENT, Stage.ALONE, false, CardTag.ACCIDENT);
		CardInfo telling = card("t", Tier.AMBIENT, Stage.TELLING, false);
		CardInfo text = card("w", Tier.AMBIENT, Stage.ALONE, false, CardTag.TEXT);
		CardInfo a = card("a", Tier.AMBIENT, Stage.ALONE, false);
		CardInfo b = card("b", Tier.AMBIENT, Stage.ALONE, false);
		CardInfo c = card("c", Tier.AMBIENT, Stage.ALONE, false);
		List<CardInfo> deck = List.of(a, b, c, sighting, accident, telling, text);
		DirectorRules rules = deckRules();
		int ticksPerHour = (int) (rules.hourTicks / rules.tickInterval);

		// 1. The accident card waits for its gate and the sighting is mostly skipped by its weight: nothing comes back
		// until both have fired. Telling-only and zero-weight cards never hold the deck.
		rules.firstAccident = 3 * rules.hourTicks; // two hours into the run
		rules.deckStall = Long.MAX_VALUE / 4;
		DeckWatch watch = new DeckWatch("a", "b", "c", "s", "x");
		Solo memory = DirectorTestSupport.pinned(rules);
		ScriptEnv env = DirectorTestSupport.drive(new DirectorBrain(rules, deck, 100), memory, Stage.PROXIMITY, 6 * ticksPerHour, 21, watch);
		assertTrue(watch.violations.isEmpty(), "gated: " + watch.violations);
		int xAt = env.fired.indexOf("x");
		assertTrue(xAt == 4 && new HashSet<>(env.fired.subList(0, 4)).equals(Set.of("a", "b", "c", "s")),
				"before the accident gate opened: " + env.fired);
		assertTrue(watch.refills.size() >= 1 && env.fired.size() > 6, "the deck never came back after the gated card fired: " + env.fired);
		assertFalse(env.fired.contains("t") || env.fired.contains("w"), "a card outside its stage fired: " + env.fired);

		// 2. A card that never gets past its gate holds the deck back only for the stall (default 3 in-game days).
		DirectorRules stall = deckRules();
		stall.firstAccident = Long.MAX_VALUE / 4;
		assertTrue(stall.deckStall == 3 * DirectorBrain.DAY_TICKS, "default stall " + stall.deckStall + " day ticks");
		DeckWatch stallWatch = new DeckWatch("a", "b", "c");
		ScriptEnv stallEnv = DirectorTestSupport.drive(new DirectorBrain(stall, List.of(a, b, c, accident, telling, text), 100),
				DirectorTestSupport.pinned(stall), Stage.PROXIMITY, 4 * ticksPerHour, 21, stallWatch);
		assertTrue(stallWatch.violations.isEmpty(), "stall: " + stallWatch.violations);
		assertFalse(stallEnv.fired.contains("x"), "the gated card fired");
		assertTrue(!stallWatch.refills.isEmpty() && stallEnv.fired.size() > 3, "the stalled deck never reshuffled: " + stallEnv.fired);
		long lastNew = stallWatch.fireDays.get(2);
		assertTrue(stallWatch.refills.getFirst() - lastNew >= stall.deckStall,
				"reshuffled " + (stallWatch.refills.getFirst() - lastNew) + " day ticks after the last new card, before the stall");

		// 3. When only the stage rules the rest out, the deck comes back at once (never the last card first).
		DirectorRules open = deckRules();
		open.deckStall = Long.MAX_VALUE / 4;
		DeckWatch openWatch = new DeckWatch("a", "b");
		ScriptEnv openEnv = DirectorTestSupport.drive(new DirectorBrain(open, List.of(a, b, telling, text), 100),
				DirectorTestSupport.pinned(open), Stage.PROXIMITY, 20, 21, openWatch);
		assertTrue(openWatch.violations.isEmpty() && openEnv.fired.size() >= 15 && openWatch.refills.size() >= 6,
				"stage-only run out: fired " + openEnv.fired + ", refills " + openWatch.refills.size() + ", " + openWatch.violations);
		for (int i = 1; i < openEnv.fired.size(); i++) {
			assertFalse(openEnv.fired.get(i).equals(openEnv.fired.get(i - 1)), "the same card twice in a row: " + openEnv.fired);
		}
	}

	/** Ambient fires as often as the gates allow; sightings are rarely kept and TEXT is out of Proximity. */
	private static DirectorRules deckRules() {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		rules.proximityAmbientPerHour = 1000;
		rules.minAnyGap = 0;
		rules.sightingsPerDayMax = 100;
		Map<CardTag, Double> weights = new EnumMap<>(CardTag.class);
		weights.put(CardTag.SIGHTING, 0.05);
		weights.put(CardTag.TEXT, 0.0);
		rules.stageTagWeights.put(Stage.PROXIMITY, weights);
		return rules;
	}

	@Test
	void quietFromTensionRaisedElsewhere() {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		DirectorBrain brain = new DirectorBrain(rules, List.of(), 10); // nothing can fire: only outside tension counts
		Solo memory = DirectorTestSupport.pinned(rules);
		PacingMemory pacing = memory.pacing;
		ScriptEnv env = new ScriptEnv(Stage.PROXIMITY, rules.tensionThreshold - 10, rules.attentionNeutral);
		RandomSource random = RandomSource.create(8);
		DirectorBrain.Clock clock = new DirectorBrain.Clock(rules.hourTicks, 2 * DirectorBrain.DAY_TICKS);
		memory.startAt(clock);
		clock = clock.plus(rules.tickInterval);
		memory.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		assertFalse(brain.inQuiet(pacing, clock), "a quiet started below the threshold");

		// Another system raises tension between two director ticks (Attention.raiseTension).
		env.addTension(20, "elsewhere");
		clock = clock.plus(rules.tickInterval);
		memory.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		assertTrue(brain.inQuiet(pacing, clock) && pacing.quietCount == 1, "tension raised elsewhere did not start a quiet");
		assertTrue(env.fireCalls == 0 && env.tension <= rules.tensionAfterQuiet + 1e-9, "fires " + env.fireCalls + ", tension " + env.tension);
		long days = (pacing.quietUntilDayTicks - clock.dayTicks()) / DirectorBrain.DAY_TICKS;
		assertTrue(days >= rules.quietMinDays && days <= rules.quietMaxDays, "quiet of " + days + " days");

		// A running quiet is never restarted or stretched.
		long until = pacing.quietUntilDayTicks;
		env.addTension(100, "elsewhere");
		clock = clock.plus(rules.tickInterval);
		memory.step(brain, clock, env, random, DirectorBrain.Recorder.NONE);
		assertTrue(pacing.quietUntilDayTicks == until && pacing.quietCount == 1, "the quiet restarted while running");
	}

	@Test
	void minorAndMajorSpacing() {
		int minors = 0;
		int majors = 0;
		for (Playthrough p : playthroughs()) {
			DirectorRules rules = p.rules();
			long lastMinor = Long.MIN_VALUE / 4;
			List<Long> majorTimes = new ArrayList<>();
			for (Event e : fires(p.result(), e -> true)) {
				if (e.tier() == Tier.MINOR) {
					assertTrue(e.play() - lastMinor >= rules.minorGap, where(p) + "minors " + (e.play() - lastMinor) + " ticks apart");
					lastMinor = e.play();
					minors++;
				} else if (e.tier() == Tier.MAJOR || e.tier() == Tier.SIGNATURE) {
					majorTimes.add(e.play());
					majors++;
				}
			}
			for (long t : majorTimes) {
				long inHour = majorTimes.stream().filter(o -> o >= t && o < t + rules.hourTicks).count();
				assertTrue(inHour <= 1, where(p) + inHour + " majors in the real hour from " + t);
			}
		}
		assertTrue(minors >= 100 && majors >= 18, "too few fires to prove spacing: minors " + minors + ", majors " + majors);
	}

	@Test
	void joinGraceAndNoMajorOnDayZero() {
		for (Playthrough p : playthroughs()) {
			long session = -1;
			for (Event e : p.result().events) {
				if (e.kind() == Kind.SESSION_START) {
					session = e.play();
				} else if (e.kind() == Kind.FIRE) {
					assertTrue(e.play() - session >= p.rules().joinGrace, where(p) + e.cardId() + " fired " + (e.play() - session) + " ticks after joining");
					if (e.tier() == Tier.MAJOR || e.tier() == Tier.SIGNATURE) {
						assertTrue(e.day() >= p.rules().noMajorBeforeDay, where(p) + e.cardId() + " on day " + e.day());
					}
				}
			}
		}

		// Pressure: Proximity from the first tick, a major already due, short sessions, none of them empty,
		// everything always fits.
		DirectorRules rules = rules(Tempo.EARLY, Signature.CROSS_ROW);
		rules.proximityAmbientPerHour = 60;
		rules.emptySessionChance = 0;
		// The first hour's cap (D-070, its own test) would hold the pressure back for most of this 3 h run.
		rules.firstHourMaxFires = -1;
		PacingMemory memory = new PacingMemory();
		memory.nextMajorDue = 0;
		DirectorSim.Params params = DirectorTestSupport.params(rules, 3, rules.attentionNeutral, 3);
		params.fitChance = 1;
		params.noSpotChance = 0;
		params.sessionMin = params.sessionMax = 12 * 60 * 20 * rules.hourTicks / 72000;
		DirectorSim.Result result = DirectorSim.run(rules, SyntheticDeck.cards(), 100, new WorldMemory(), memory, Stage.PROXIMITY, 0,
				new DirectorBrain.Clock(0, 0), params);
		long session = -1;
		boolean firedOnDayZero = false;
		long firstMajor = -1;
		for (Event e : result.events) {
			if (e.kind() == Kind.SESSION_START) {
				session = e.play();
			} else if (e.kind() == Kind.FIRE) {
				assertTrue(e.play() - session >= rules.joinGrace, "pressure: " + e.cardId() + " in the first minutes after joining");
				firedOnDayZero |= e.day() == 0;
				if (e.tier() == Tier.MAJOR && firstMajor < 0) {
					firstMajor = e.play();
					assertTrue(e.day() >= rules.noMajorBeforeDay, "pressure: a major on day " + e.day());
				}
			}
		}
		assertTrue(firedOnDayZero, "pressure: nothing fired on day 0, the gate was not tested");
		assertTrue(firstMajor >= 0, "pressure: no major after day 0, the gate was not tested");
	}

	@Test
	void forcedQuietFollowsThreshold() {
		Set<Long> lengths = new HashSet<>();
		int quiets = 0;
		for (Playthrough p : playthroughs()) {
			DirectorRules rules = p.rules();
			List<Event> events = p.result().events;
			long quietUntil = -1;
			for (int i = 0; i < events.size(); i++) {
				Event e = events.get(i);
				if (e.kind() == Kind.FIRE) {
					assertTrue(e.dayTicks() >= quietUntil, where(p) + e.cardId() + " fired during a quiet");
					if (e.value() >= rules.tensionThreshold) {
						Event next = i + 1 < events.size() ? events.get(i + 1) : null;
						assertTrue(next != null && next.kind() == Kind.QUIET && next.play() == e.play(),
								where(p) + "tension " + e.value() + " after " + e.cardId() + " without a quiet");
					}
				} else if (e.kind() == Kind.QUIET) {
					long days = (e.until() - e.dayTicks()) / DirectorBrain.DAY_TICKS;
					assertTrue(e.value() >= rules.tensionThreshold, where(p) + "quiet at tension " + e.value());
					assertTrue(days >= rules.quietMinDays && days <= rules.quietMaxDays, where(p) + "quiet of " + days + " days");
					quietUntil = e.until();
					lengths.add(days);
					quiets++;
				}
			}
		}
		assertTrue(quiets >= 10 && lengths.size() >= 3, "quiets " + quiets + ", lengths " + lengths + ": not random or never reached");

		// Direct: below the threshold nothing happens; crossing it starts a quiet and spends the tension.
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		DirectorBrain brain = new DirectorBrain(rules, List.of(card("m", Tier.MAJOR, Stage.ALONE, false)), 10);
		Solo solo = new Solo();
		PacingMemory memory = solo.pacing;
		memory.nextMajorDue = 0;
		memory.sessionStart = 0;
		ScriptEnv env = new ScriptEnv(Stage.PROXIMITY, rules.tensionThreshold - rules.tensionFor(Tier.MAJOR) - 1, rules.attentionNeutral);
		DirectorBrain.Clock clock = new DirectorBrain.Clock(rules.hourTicks, 2 * DirectorBrain.DAY_TICKS);
		solo.startAt(clock);
		solo.step(brain, clock, env, RandomSource.create(1), DirectorBrain.Recorder.NONE);
		assertTrue(env.fired.size() == 1 && !brain.inQuiet(memory, clock), "a fire below the threshold started a quiet");
		env.tension = rules.tensionThreshold - rules.tensionFor(Tier.MAJOR) + 0.5; // a little decays before the fire
		memory.cycleFired.get(Tier.MAJOR).clear();
		memory.lastFired.clear();
		memory.nextMajorDue = 0;
		memory.lastMajorOrSignature = DirectorMemory.NEVER;
		memory.lastFireAny = DirectorMemory.NEVER;
		clock = clock.plus(rules.tickInterval);
		solo.step(brain, clock, env, RandomSource.create(2), DirectorBrain.Recorder.NONE);
		assertTrue(env.fired.size() == 2 && brain.inQuiet(memory, clock), "reaching the threshold did not start a quiet");
		assertTrue(env.tension <= rules.tensionAfterQuiet + 1e-9, "tension stayed at " + env.tension + " after the quiet started");
	}

	/** D-070: whole sessions are rolled empty only from Proximity on; before it every session is lively. */
	@Test
	void emptySessionsFromProximityOn() {
		int empty = 0;
		int long45 = 0;
		int earlySessions = 0;
		for (Playthrough p : playthroughs()) {
			for (Event e : p.result().events) {
				if (e.kind() == Kind.SESSION_START) {
					if (e.flag()) {
						assertTrue(e.stage().atLeast(Stage.PROXIMITY), where(p) + "empty session in " + e.stage());
					} else if (!e.stage().atLeast(Stage.PROXIMITY)) {
						earlySessions++;
					}
				}
			}
			for (long[] span : p.result().emptySessions()) {
				empty++;
				if (span[1] - span[0] >= p.rules().emptySessionMin) {
					long45++;
				}
				assertTrue(fires(p.result(), e -> e.play() >= span[0] && e.play() < span[1]).isEmpty(),
						where(p) + "a fire inside the empty session from " + span[0]);
			}
		}
		assertTrue(earlySessions > 0, "no session started in Alone or Traces: the 'from Proximity on' rule was not tested");
		assertTrue(empty >= 6 && long45 >= 4, "empty sessions " + empty + " (45+ min: " + long45 + ")");
	}

	@Test
	void fakeRatioAboutOneThird() {
		int fakeable = 0;
		int fakes = 0;
		for (Playthrough p : playthroughs()) {
			for (Event e : fires(p.result(), e -> true)) {
				CardInfo card = SyntheticDeck.cards().stream().filter(c -> c.id().equals(e.cardId())).findFirst().orElseThrow();
				assertTrue(card.hasFake() || !e.fake(), where(p) + e.cardId() + " fired as a fake but has none");
				if (card.hasFake()) {
					fakeable++;
					fakes += e.fake() ? 1 : 0;
				}
			}
		}
		double ratio = fakes / (double) fakeable;
		assertTrue(fakeable >= 200, "only " + fakeable + " fakeable fires");
		assertTrue(ratio > 0.26 && ratio < 0.41, String.format(Locale.ROOT, "fake ratio %.3f (%d of %d), expected about 1/3", ratio, fakes, fakeable));
	}

	@Test
	void everyLimitHoldsOverTwentyHours() {
		for (Playthrough p : playthroughs()) {
			DirectorRules rules = p.rules();
			assertTrue(p.result().violations.isEmpty(), where(p) + p.result().violations);
			int aloneAmbients = 0;
			Set<String> once = new HashSet<>();
			for (Event e : fires(p.result(), e -> true)) {
				CardInfo card = SyntheticDeck.cards().stream().filter(c -> c.id().equals(e.cardId())).findFirst().orElseThrow();
				if (card.has(CardTag.ACCIDENT)) {
					assertTrue(e.play() >= rules.firstAccident, where(p) + "accident " + e.cardId() + " at " + e.play());
				}
				if (e.stage() == Stage.ALONE) {
					assertTrue(e.tier() == Tier.AMBIENT && ++aloneAmbients <= rules.aloneMaxAmbient, where(p) + "too much in Alone: " + e.cardId());
				}
				if (e.tier() == Tier.SIGNATURE) {
					assertTrue(once.add(e.cardId()), where(p) + "signature " + e.cardId() + " twice");
					WorldProfile profile = rules.profile;
					switch (e.cardId()) {
						case CardInfo.SIGNATURE_STILL_BURNING -> assertTrue(profile.hasStillBurning(), where(p) + "still burning in a " + profile.signature() + " world");
						case CardInfo.SIGNATURE_HOUSE_ELSEWHERE -> assertTrue(profile.hasHouseCopy() && e.day() >= rules.houseCopyMinDay,
								where(p) + "house elsewhere on day " + e.day() + " in a " + profile.signature() + " world");
						case CardInfo.SIGNATURE_CROSS_ROW -> assertTrue(profile.signature() == Signature.CROSS_ROW, where(p) + "cross row in a " + profile.signature() + " world");
						default -> {
						}
					}
				}
			}
			long signatures = fires(p.result(), e -> e.tier() == Tier.SIGNATURE).size();
			assertTrue(signatures == 2, where(p) + signatures + " signature fires, expected the world's own plus the other one");
		}
	}

	@Test
	void heldCardsWaitAndGoBack() {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		rules.proximityAmbientPerHour = 1000;
		CardInfo never = card("never_fits", Tier.AMBIENT, Stage.ALONE, false);
		CardInfo spot = card("needs_spot", Tier.AMBIENT, Stage.ALONE, false);
		CardInfo easy = card("easy", Tier.AMBIENT, Stage.ALONE, false);
		DirectorBrain brain = new DirectorBrain(rules, List.of(never, spot, easy), 100);
		ScriptEnv env = new ScriptEnv(Stage.PROXIMITY, 0, rules.attentionNeutral);
		env.fits = card -> card != never;
		Map<String, Integer> noSpots = new HashMap<>();
		env.result = card -> card == spot && noSpots.merge(card.id(), 1, Integer::sum) <= 3 ? FireResult.NO_SPOT : FireResult.FIRED;
		Solo solo = new Solo();
		PacingMemory memory = solo.pacing;
		RandomSource random = RandomSource.create(11);
		List<String> drawn = new ArrayList<>();
		List<long[]> gaveUp = new ArrayList<>();
		DirectorBrain.Recorder rec = new DirectorBrain.Recorder() {
			@Override
			public void drew(DirectorBrain.Clock clock, CardInfo card) {
				drawn.add(card.id());
			}

			@Override
			public void gaveUp(DirectorBrain.Clock clock, Tier tier, String cardId, String why) {
				gaveUp.add(new long[] {clock.playTicks(), memory.heldSince.getOrDefault(tier, -1L)});
			}
		};
		DirectorBrain.Clock clock = new DirectorBrain.Clock(0, 0);
		long heldNeverAt = -1;
		for (int i = 0; i < 2000 && (gaveUp.isEmpty() || !env.fired.contains("needs_spot")); i++) {
			clock = clock.plus(rules.tickInterval);
			env.tension = 0;
			solo.step(brain, clock, env, random, rec);
			if ("never_fits".equals(memory.held(Tier.AMBIENT)) && heldNeverAt < 0) {
				heldNeverAt = memory.heldSince.get(Tier.AMBIENT);
			}
		}
		assertTrue(env.fired.contains("needs_spot"), "the NO_SPOT card never fired");
		assertTrue(drawn.stream().filter("needs_spot"::equals).count() == 1, "NO_SPOT put the card back instead of holding it: " + drawn);
		assertTrue(heldNeverAt >= 0 && !gaveUp.isEmpty(), "the card that never fits was never held and given up");
		// An ambient whose moment never fits goes back after the short give-back (majors keep the long hold, see
		// aCardWhoseMomentNeverFitsNeverFreezesItsTier).
		long heldFor = gaveUp.getFirst()[0] - heldNeverAt;
		assertTrue(heldFor >= rules.heldUnfitGiveBack && heldFor < rules.holdGiveUp, "gave up after " + heldFor + " ticks");
		assertFalse(memory.cycleFired(Tier.AMBIENT).contains("never_fits"), "the given-up card did not go back into its deck");
		assertFalse(env.fired.contains("never_fits"), "a card fired although its moment never fit");
	}

	@Test
	void sightingsDropOffInTelling() {
		int telling = 0;
		int proximity = 0;
		Map<Tier, Integer> tellingByTier = new EnumMap<>(Tier.class);
		for (long seed : SEEDS) {
			DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
			for (Stage stage : List.of(Stage.TELLING, Stage.PROXIMITY)) {
				DirectorSim.Result result = DirectorSim.run(rules, SyntheticDeck.cards(), 100, new DirectorMemory(), stage, 0,
						new DirectorBrain.Clock(0, 0), DirectorTestSupport.params(rules, seed, rules.attentionNeutral, HOURS));
				List<Event> sightings = fires(result, e -> SyntheticDeck.cards().stream().anyMatch(c -> c.id().equals(e.cardId()) && c.has(CardTag.SIGHTING)));
				if (stage == Stage.TELLING) {
					telling += sightings.size();
					sightings.forEach(e -> tellingByTier.merge(e.tier(), 1, Integer::sum));
				} else {
					proximity += sightings.size();
				}
			}
		}
		assertTrue(proximity >= 8 && telling * 5 <= proximity, "sightings: Telling " + telling + " " + tellingByTier + ", Proximity " + proximity);
	}

	/**
	 * The dry run that reaches Telling: every tempo and seed plays 20 h from a fresh world and someone names him
	 * at {@code tellingAtHour}. Telling starts on that tick and only then (D-041), the stage never moves on, every
	 * limit holds in Stage 3 (checked here, independently of {@link DirectorSim#check}, and by it), Stage 3's own
	 * cards fire, and sightings almost stop: over the same hours, at most a fifth of what the same worlds see when
	 * nobody names him. The registered deck keeps its limits in Telling too.
	 */
	@Test
	void dryRunReachesTellingAndKeepsItsLimits() {
		double tellingAtHour = 10;
		Signature[] signatures = Signature.values();
		Set<String> sightingCards = new HashSet<>();
		SyntheticDeck.cards().stream().filter(c -> c.has(CardTag.SIGHTING)).forEach(c -> sightingCards.add(c.id()));
		Set<String> tellingOnly = new HashSet<>();
		SyntheticDeck.cards().stream().filter(c -> c.earliestStage() == Stage.TELLING).forEach(c -> tellingOnly.add(c.id()));
		int toldSightings = 0;
		int baselineSightings = 0;
		int stageThreeFires = 0;
		int tellingOnlyFires = 0;
		for (Tempo tempo : Tempo.values()) {
			for (int i = 0; i < SEEDS.length; i++) {
				long seed = SEEDS[i];
				DirectorRules rules = rules(tempo, signatures[i % signatures.length]);
				DirectorSim.Params params = DirectorTestSupport.params(rules, seed, rules.attentionNeutral, HOURS);
				params.tellingAtHour = tellingAtHour;
				DirectorSim.Result told = DirectorSim.run(rules, SyntheticDeck.cards(), 1000, new DirectorMemory(), Stage.ALONE, 0,
						new DirectorBrain.Clock(0, 0), params);
				String at = tempo + "/seed " + seed + ": ";
				long namedAt = Math.round(tellingAtHour * rules.hourTicks);

				List<Event> named = told.events.stream().filter(e -> e.kind() == Kind.TELLING).toList();
				List<Event> stages = told.events.stream().filter(e -> e.kind() == Kind.STAGE).toList();
				assertTrue(named.size() == 1 && named.getFirst().play() >= namedAt && named.getFirst().play() < namedAt + rules.tickInterval,
						at + "not named once at " + tellingAtHour + " h: " + named);
				assertTrue(!stages.isEmpty() && stages.getLast().stage() == Stage.TELLING && stages.getLast().play() == named.getFirst().play()
						&& stages.stream().filter(e -> e.stage() == Stage.TELLING).count() == 1, at + "Telling did not start when named, or moved on: " + stages);
				assertTrue(told.stage == Stage.TELLING && told.stageTicks(Stage.TELLING) >= Math.round((HOURS - tellingAtHour) * rules.hourTicks)
						- rules.tickInterval, at + "ended in " + told.stage + " after " + told.stageTicks(Stage.TELLING) + " ticks of Telling");
				assertTrue(told.violations.isEmpty(), at + told.violations);

				// Every limit, independently, over the whole run (Telling included).
				long session = Long.MIN_VALUE;
				long quietUntil = -1;
				Event lastMinor = null;
				Event lastMajor = null;
				Map<Long, Integer> sightingsByDay = new HashMap<>();
				for (Event e : told.events) {
					switch (e.kind()) {
						case SESSION_START -> session = e.play();
						case QUIET -> quietUntil = e.until();
						case FIRE -> {
							assertTrue(session == Long.MIN_VALUE || e.play() - session >= rules.joinGrace, at + e.cardId() + " in the join grace");
							assertTrue(e.dayTicks() >= quietUntil, at + e.cardId() + " fired in a quiet");
							assertTrue(e.play() < namedAt || e.stage() == Stage.TELLING, at + e.cardId() + " fired in " + e.stage() + " after the telling");
							if (e.tier() == Tier.MINOR) {
								assertTrue(lastMinor == null || e.play() - lastMinor.play() >= rules.minorGap, at + "minors too close: " + e.cardId());
								lastMinor = e;
							}
							if (e.tier() == Tier.MAJOR || e.tier() == Tier.SIGNATURE) {
								assertTrue(lastMajor == null || e.play() - lastMajor.play() >= rules.majorGap, at + "majors too close: " + e.cardId());
								assertTrue(e.day() >= rules.noMajorBeforeDay, at + "major " + e.cardId() + " on day " + e.day());
								lastMajor = e;
							}
							if (sightingCards.contains(e.cardId())) {
								int today = sightingsByDay.merge(e.day(), 1, Integer::sum);
								assertTrue(today <= rules.sightingsPerDayMax, at + today + " sightings on day " + e.day());
							}
							if (e.stage() == Stage.TELLING) {
								stageThreeFires++;
								tellingOnlyFires += tellingOnly.contains(e.cardId()) ? 1 : 0;
								toldSightings += sightingCards.contains(e.cardId()) ? 1 : 0;
							}
						}
						default -> {
						}
					}
				}

				// The same world when nobody names him, over the same hours.
				DirectorSim.Result baseline = fresh(rules, seed, rules.attentionNeutral, HOURS);
				assertTrue(baseline.events.stream().noneMatch(e -> e.kind() == Kind.TELLING || e.stage() == Stage.TELLING && e.kind() == Kind.STAGE),
						at + "the baseline reached Telling without a telling");
				baselineSightings += (int) fires(baseline, e -> e.play() >= namedAt && sightingCards.contains(e.cardId())).size();
			}
		}
		A1016_02.LOGGER.info("[a1016] director Telling dry runs: {} fires in Telling ({} Telling-only), sightings after {} h: {} with Telling, {} without",
				stageThreeFires, tellingOnlyFires, tellingAtHour, toldSightings, baselineSightings);
		assertTrue(stageThreeFires >= 100 && tellingOnlyFires > 0, "Stage 3 was not exercised: " + stageThreeFires + " fires in Telling, "
				+ tellingOnlyFires + " of its own cards");
		assertTrue(baselineSightings >= 8 && toldSightings * 5 <= baselineSightings,
				"sightings after " + tellingAtHour + " h: " + toldSightings + " with Telling, " + baselineSightings + " without");

		// The registered deck in Telling: the director's own replay of every limit, naming at a few hours.
		List<CardInfo> deck = DirectorApi.registeredCards().stream().filter(card -> !com.forzacode.a1016_02.debug.DebugPingCard.ID.equals(card.id()))
				.toList();
		for (Tempo tempo : Tempo.values()) {
			for (double hour : new double[] {2, 8, 14}) {
				DirectorConfig config = new DirectorConfig();
				config.simTellingAtHour = hour;
				DirectorRules rules = DirectorRules.from(new com.forzacode.a1016_02.core.Pacing(), config,
						com.forzacode.a1016_02.debug.Playthrough.profile(1016L, tempo));
				DirectorSim.Params params = DirectorSim.Params.from(config, rules);
				params.hours = HOURS;
				params.seed = 1016L;
				params.attention = config.attentionNeutral;
				DirectorSim.Result run = DirectorSim.run(rules, deck, 1000, new DirectorMemory(), Stage.ALONE, 0, new DirectorBrain.Clock(0, 0), params);
				String at = tempo + "/registered deck, named at " + hour + " h: ";
				assertTrue(run.stage == Stage.TELLING && run.stageAt(Stage.TELLING) >= Math.round(hour * rules.hourTicks), at + "ended in " + run.stage);
				assertTrue(run.violations.isEmpty(), at + run.violations);
			}
		}
	}

	@Test
	void forcedFireIsRecorded() {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		CardInfo sighting = card("forced_card", Tier.MAJOR, Stage.PROXIMITY, true, CardTag.SIGHTING);
		DirectorBrain brain = new DirectorBrain(rules, List.of(sighting), 10);
		WorldMemory world = new WorldMemory();
		PacingMemory memory = new PacingMemory();
		DirectorBrain.Clock clock = new DirectorBrain.Clock(1234, 100, 5000);
		// A friend close by (D-060.3), on their own clock: a forced fire skipped every gate, so it counts for them as it
		// does for its target (history, deck, tag time), never their pacing, tension or quiet, even one short of it.
		PacingMemory friend = new PacingMemory();
		long friendQuiet = friend.quietUntilDayTicks;
		long friendMajor = friend.nextMajorDue;
		ScriptEnv friendEnv = new ScriptEnv(Stage.ALONE, rules.tensionThreshold - 1, rules.attentionNeutral);
		DirectorBrain.Sharer close = new DirectorBrain.Sharer(friend, new DirectorBrain.Clock(77, 100, 5000), friendEnv, DirectorBrain.Recorder.NONE);
		brain.recordForced(world, memory, clock, sighting, true, Stage.ALONE, List.of(close), RandomSource.create(3), DirectorBrain.Recorder.NONE);
		DirectorMemory.HistoryEntry last = memory.history().getLast();
		assertTrue(last.cardId().equals("forced_card") && last.forced() && last.fake() && !last.felt() && last.playTicks() == 1234,
				"history: " + memory.history());
		assertTrue(world.lastTagFire(CardTag.SIGHTING) == 5000 && memory.lastTagFire(CardTag.SIGHTING) == 1234
				&& friend.lastTagFire(CardTag.SIGHTING) == 77, "tag time not recorded on the world clock and each player's own");
		assertTrue(memory.lastFireAny == DirectorMemory.NEVER && memory.lastMajorOrSignature == DirectorMemory.NEVER, "a forced fire moved the pacing timers");
		assertTrue(memory.cycleFired(Tier.MAJOR).contains("forced_card"), "a forced fire did not count in its deck");

		DirectorMemory.HistoryEntry felt = friend.history().getLast();
		assertTrue(felt.cardId().equals("forced_card") && felt.felt() && felt.forced() && felt.playTicks() == 77, "the friend's history: " + friend.history());
		assertTrue(friend.lastFireAny == DirectorMemory.NEVER && friend.lastMajorOrSignature == DirectorMemory.NEVER
				&& !friend.lastFireTier.containsKey(Tier.MAJOR) && friend.nextMajorDue == friendMajor, "a forced fire moved the friend's gaps or major slot");
		assertTrue(friendEnv.tension == rules.tensionThreshold - 1 && friend.quietUntilDayTicks == friendQuiet,
				"a forced fire changed the friend's tension (" + friendEnv.tension + ") or started their quiet");
		assertTrue(friend.totalFires == 0 && friend.feltFires == 0 && friend.cycleFired(Tier.MAJOR).contains("forced_card"),
				"a forced fire counted as the friend's moment, or their deck did not see it");
	}

	@Test
	void memoryRoundTripsAndDryRunsChangeNothing() {
		// Two players' pacings and the world part go through a save and load unchanged, in first-join order.
		Playthrough p = playthroughs().getFirst();
		UUID first = new UUID(1, 1);
		UUID second = new UUID(2, 2);
		DirectorMemory played = new DirectorMemory(p.result().world);
		played.put(first, p.result().pacing);
		played.put(second, playthroughs().get(1).result().pacing);
		DirectorMemory copy = DirectorMemory.fromTag(played.toTag());
		assertTrue(copy.toTag().equals(played.toTag()), "memory changed through a save and load");
		assertTrue(List.copyOf(copy.players().keySet()).equals(List.of(first, second)), "players or their order lost: " + copy.players().keySet());
		PacingMemory a = copy.find(first).orElseThrow();
		PacingMemory b = copy.find(second).orElseThrow();
		assertTrue(a.history().equals(p.result().pacing.history()) && a.quietUntilDayTicks() == p.result().pacing.quietUntilDayTicks()
				&& b.history().equals(playthroughs().get(1).result().pacing.history()), "history or quiet lost");
		assertTrue(copy.world().signaturesFired().equals(p.result().world.signaturesFired()), "the world part lost its signatures");

		// A dry run never touches the memory it starts from; advancing time alone never fires anything.
		DirectorMemory before = played.copy();
		DirectorSim.Params params = DirectorTestSupport.params(p.rules(), 9, 10, 5);
		params.player = second;
		DirectorSim.run(p.rules(), SyntheticDeck.cards(), 100, played, p.result().stage, p.result().tension,
				new DirectorBrain.Clock(p.result().endPlay, p.result().endPlay), params);
		assertTrue(before.toTag().equals(played.toTag()), "a dry run changed the live memory");
		DirectorBrain brain = new DirectorBrain(p.rules(), SyntheticDeck.cards(), 1000);
		ScriptEnv env = new ScriptEnv(Stage.ALONE, 50, p.rules().attentionNeutral);
		Solo fresh = new Solo();
		RandomSource random = RandomSource.create(4);
		for (long t = 0; t <= 30 * DirectorBrain.DAY_TICKS; t += p.rules().tickInterval) {
			brain.advanceTime(fresh.world, fresh.pacing, new DirectorBrain.Clock(t, t), env, random, DirectorBrain.Recorder.NONE);
		}
		assertTrue(env.fireCalls == 0 && fresh.pacing.history().isEmpty(), "advancing time fired a card");
		assertTrue(env.stage == Stage.PROXIMITY && env.tension < 50, "time alone did not move the stage or decay tension: " + env.stage + " " + env.tension);
	}

	/**
	 * 4b's rates (v1.2, D-070) on the multi-seed average of the scripted playthrough (registered deck, 20 h per seed,
	 * code defaults, fog weather rolled): at the low end of every range, never below its floor, and the silence still
	 * there. One seed is one world's dice, so only the pooled rates are asserted; every run's hard limits hold too.
	 */
	@Test
	void softRatesLandAtTheLowEndOfFourB() {
		Map<Tier, Long> deck = new EnumMap<>(Tier.class);
		DirectorApi.registeredCards().forEach(card -> deck.merge(card.tier(), 1L, Long::sum));
		assertTrue(deck.getOrDefault(Tier.MINOR, 0L) >= 8 && deck.getOrDefault(Tier.MAJOR, 0L) >= 8,
				"the registered deck is too small for the rates to mean anything: " + deck);
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> runs = DirectorTestSupport.registryRuns(tempo);
			DirectorSim.Rates rates = DirectorSim.Rates.of(runs);
			DirectorTestSupport.FourB fourB = DirectorTestSupport.FourB.of(runs, DirectorTestSupport.registryDeck());
			DirectorRules rules = runs.getFirst().rules;
			double hour = rules.hourTicks;
			String at = tempo + " over " + rates.runs() + " seeds: ";
			A1016_02.LOGGER.info("[a1016] director soft rates {}: {}", tempo, rates.summary());
			for (DirectorSim.Result run : runs) {
				assertTrue(run.violations.isEmpty(), at + "seed " + run.params.seed + " broke a limit: " + run.violations);
			}
			assertTrue(rates.runs() >= 5, at + "fewer than 5 seeds");

			// Traces: about two ambients and one minor per hour (fog nights add some), never above the +50% band.
			assertTrue(rates.tracesAmbientsPerHour() >= 0.6 * rules.tracesAmbientPerHour
					&& rates.tracesAmbientsPerHour() <= 1.5 * rules.tracesAmbientPerHour, at + "Traces ambients " + rates.summary());
			assertTrue(fourB.tracesMinorsPerHour() >= 0.5 * rules.tracesMinorsPerHour && fourB.tracesMinorsPerHour() <= 1.5 * rules.tracesMinorsPerHour,
					at + "Traces minors " + fourB.summary());

			// Proximity: 1.5 to 2.5 minors per active hour; overall, with its quiets and empty sessions, at least 0.6
			// of the low end.
			assertTrue(rates.minorsPerActiveHour() >= rules.minorsPerHourMin && rates.minorsPerActiveHour() <= rules.minorsPerHourMax,
					at + "minors while active " + rates.summary());
			double minorFloor = 0.6 * rules.minorsPerHourMin;
			assertTrue(rates.minorsPerHour() >= minorFloor && rates.minorsPerHour() <= rules.minorsPerHourMax,
					at + "minors overall below " + minorFloor + "/h: " + rates.summary());

			// A major every 1.5 to 3 hours times the tempo. As the playthrough checks it: never more often than the
			// shortest gap over all the time, never rarer than the longest over the active time, and over all the time
			// about the longest gap at most (within 5%).
			double every = rates.hoursPerMajor();
			double shortest = rules.majorEvery.min() / hour;
			double longest = rules.majorEvery.max() / hour;
			assertTrue(every >= shortest && rates.activeHoursPerMajor() <= longest && every <= longest * 1.05,
					at + String.format(Locale.ROOT, "a major every %.2f h (%.2f h active), outside %.1f to about %.1f h", every,
							rates.activeHoursPerMajor(), shortest, longest));

			// The first accident never before 3.5 h times the tempo (a hard limit), and it comes: most runs have one.
			assertTrue(fourB.firstAccidentMinHours() >= rules.firstAccident / hour - 1e-9 && fourB.runsWithAnAccident() * 2 >= fourB.runs(),
					at + "first accident " + fourB.summary());

			// Rarity: forced quiets and empty sessions still take a clear share, and from Proximity on some whole
			// 45+ minute sessions have nothing at all (about 1 in 10 sessions is rolled empty).
			assertTrue(rates.proximityQuietShare() >= 0.3, at + "Proximity is quiet or empty only " + rates.summary());
			assertTrue(rates.quiets() >= 2 * rates.runs() && rates.emptySessions() >= rates.runs() / 2
					&& rates.silentSessions() >= rates.runs() / 2, at + "too few silences: " + rates.summary());
		}
	}

	@Test
	void flagsParseDefensively() {
		assertTrue(DirectorFlags.parse(Set.of()).equals(DirectorFlags.Values.NONE), "no flags should mean no silence and pace x1");
		assertTrue(DirectorFlags.parse(Set.of("lore:f04_done", "ending:last_sighting")).equals(DirectorFlags.Values.NONE),
				"other workstreams' flags changed the director");

		// Silence: a day, -1 or the literal mean what they say; the latest day wins; bad values are ignored.
		assertTrue(DirectorFlags.parse(Set.of("director:silence_until_day=12")).silenceUntilDay() == 12, "silence until day 12");
		assertTrue(DirectorFlags.parse(Set.of("director:silence_until_day=-1")).silenceUntilDay() == DirectorFlags.FOREVER, "-1 is forever");
		assertTrue(DirectorFlags.parse(Set.of("director:silence_forever")).silenceUntilDay() == DirectorFlags.FOREVER, "the literal is forever");
		assertTrue(DirectorFlags.parse(Set.of("director:silence_until_day=5", "director:silence_until_day=9")).silenceUntilDay() == 9,
				"two silences: the later day should win");
		for (String bad : List.of("director:silence_until_day=", "director:silence_until_day=abc", "director:silence_until_day=-5",
				"director:silence_until_day=2.5")) {
			assertTrue(DirectorFlags.parse(Set.of(bad)).equals(DirectorFlags.Values.NONE), "bad flag '" + bad + "' was not ignored");
		}
		assertTrue(DirectorFlags.parse(Set.of("director:silence_until_day=abc", "director:silence_until_day=7")).silenceUntilDay() == 7,
				"a bad silence flag hid a good one");
		DirectorFlags.Values day3 = DirectorFlags.parse(Set.of("director:silence_until_day=3"));
		assertTrue(day3.silenced(2) && !day3.silenced(3) && !DirectorFlags.Values.NONE.silenced(0), "silenced(day)");

		// Pace multiplier: 0.25 to 4, the largest wins; out of range is clamped, not a number is ignored.
		assertTrue(DirectorFlags.parse(Set.of("director:pace_multiplier=2")).paceMultiplier() == 2, "pace x2");
		assertTrue(DirectorFlags.parse(Set.of("director:pace_multiplier=0.25")).paceMultiplier() == 0.25, "pace x0.25 (the floor)");
		assertTrue(DirectorFlags.parse(Set.of("director:pace_multiplier=4")).paceMultiplier() == 4, "pace x4 (the cap)");
		assertTrue(DirectorFlags.parse(Set.of("director:pace_multiplier=0.5", "director:pace_multiplier=1.5")).paceMultiplier() == 1.5,
				"two multipliers: the larger should win");
		Map<String, Double> clamped = Map.of("director:pace_multiplier=5", 4.0, "director:pace_multiplier=Infinity", 4.0,
				"director:pace_multiplier=0.1", 0.25, "director:pace_multiplier=-2", 0.25, "director:pace_multiplier=0", 0.25);
		clamped.forEach((flag, expected) -> assertTrue(DirectorFlags.parse(Set.of(flag)).paceMultiplier() == expected,
				"'" + flag + "' should clamp to " + expected + ", got " + DirectorFlags.parse(Set.of(flag)).paceMultiplier()));
		for (String bad : List.of("director:pace_multiplier=NaN", "director:pace_multiplier=fast", "director:pace_multiplier=")) {
			assertTrue(DirectorFlags.parse(Set.of(bad)).paceMultiplier() == 1, "bad flag '" + bad + "' was not ignored");
		}

		// Applied (D-045): the typical major schedule divided down to the 1 h floor, decay multiplied; the minor and
		// major gaps never shorter (a slower pace lengthens them); join grace, day 0 and the first accident untouched.
		DirectorRules plain = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		long hour = plain.hourTicks;
		assertTrue(plain.majorGap == hour && plain.minorGap == hour / 4, "default floors: major gap " + plain.majorGap + ", minor gap "
				+ plain.minorGap);
		for (double x : new double[] {1.6, 4, 0.5}) {
			DirectorRules paced = DirectorFlags.apply(rules(Tempo.SLOW_BURN, Signature.CROSS_ROW),
					DirectorFlags.parse(Set.of("director:pace_multiplier=" + x)));
			String at = "pace x" + x + ": ";
			long minorGap = Math.max(plain.minorGap, Math.round(plain.minorGap / x));
			long majorGap = Math.max(plain.majorGap, Math.round(plain.majorGap / x));
			assertTrue(paced.minorGap == minorGap && paced.minorGap >= hour / 4, at + "minor gap " + paced.minorGap);
			assertTrue(paced.majorGap == majorGap && paced.majorGap >= hour, at + "major gap " + paced.majorGap);
			long everyMin = Math.max(majorGap, Math.round(plain.majorEvery.min() / x));
			long everyMax = Math.max(everyMin, Math.round(plain.majorEvery.max() / x));
			assertTrue(paced.majorEvery.min() == everyMin && paced.majorEvery.max() == everyMax && paced.majorEvery.min() >= hour,
					at + "majors every " + paced.majorEvery);
			assertTrue(Math.abs(paced.tensionDecayPerTick - plain.tensionDecayPerTick * x) < 1e-12, at + "decay " + paced.tensionDecayPerTick);
			assertTrue(paced.joinGrace == plain.joinGrace && paced.noMajorBeforeDay == plain.noMajorBeforeDay
					&& paced.firstAccident == plain.firstAccident && paced.minAnyGap == plain.minAnyGap, at + "a protecting limit was scaled");
		}
		DirectorRules unflagged = DirectorFlags.apply(rules(Tempo.SLOW_BURN, Signature.CROSS_ROW), DirectorFlags.Values.NONE);
		assertTrue(unflagged.minorGap == plain.minorGap && unflagged.majorEvery.equals(plain.majorEvery)
				&& unflagged.silenceUntilDay == DirectorFlags.NO_SILENCE, "no flags changed the rules");
	}

	@Test
	void silenceFlagStopsEveryFire() {
		DirectorSim.Result control = flagged(Set.of(), 8);
		assertTrue(fires(control, e -> e.day() < 5).size() >= 3, "control: too few fires before day 5 to prove the silence");

		DirectorSim.Result untilDay5 = flagged(Set.of("director:silence_until_day=5"), 8);
		assertTrue(fires(untilDay5, e -> e.day() < 5).isEmpty(), "fired while silenced: " + fires(untilDay5, e -> e.day() < 5));
		assertTrue(fires(untilDay5, e -> e.day() >= 5).size() >= 5, "pacing did not come back after the silence");
		assertTrue(untilDay5.violations.isEmpty(), "limits after the silence: " + untilDay5.violations);

		for (String forever : List.of("director:silence_forever", "director:silence_until_day=-1")) {
			DirectorSim.Result silent = flagged(Set.of(forever), 8);
			assertTrue(silent.count(Kind.FIRE) == 0, forever + ": " + silent.count(Kind.FIRE) + " fires, fakes included");
		}

		// The silence is one more gate: the brain says so, and clearing the flag opens it again.
		DirectorRules rules = DirectorFlags.apply(rules(Tempo.SLOW_BURN, Signature.CROSS_ROW), DirectorFlags.parse(Set.of("director:silence_forever")));
		DirectorBrain brain = new DirectorBrain(rules, SyntheticDeck.cards(), 10);
		PacingMemory memory = DirectorTestSupport.pinned(rules).pacing;
		DirectorBrain.Clock day9 = new DirectorBrain.Clock(5 * rules.hourTicks, 9 * DirectorBrain.DAY_TICKS);
		assertTrue("silenced for good".equals(brain.globalBlock(memory, day9)), "gate: " + brain.globalBlock(memory, day9));
		DirectorBrain cleared = new DirectorBrain(rules(Tempo.SLOW_BURN, Signature.CROSS_ROW), SyntheticDeck.cards(), 10);
		assertTrue(cleared.globalBlock(memory, day9) == null, "cleared flag still blocks: " + cleared.globalBlock(memory, day9));
	}

	/**
	 * Ending B's pace multiplier (D-045) on v1.2's pacing: accidents come closer together, more majors and minors than
	 * at x1 (pooled over 12 seeds: at v1.2's rates one 30 h run at x1.6 can lose minors to the tension quiets the extra
	 * fires start, so one seed proves nothing), but never closer than 4b's floors in any run.
	 */
	@Test
	void paceMultiplierKeepsTheHardFloors() {
		List<DirectorSim.Result> normal = new ArrayList<>();
		for (long seed = 1; seed <= 12; seed++) {
			normal.add(flagged(Set.of(), 30, seed));
		}
		long normalMajors = normal.stream().mapToLong(r -> fires(r, e -> e.tier() == Tier.MAJOR).size()).sum();
		long normalMinors = normal.stream().mapToLong(r -> fires(r, e -> e.tier() == Tier.MINOR).size()).sum();
		assertTrue(normalMajors > 0 && normalMinors > 0, "x1: majors " + normalMajors + ", minors " + normalMinors);
		long hour = normal.getFirst().rules.hourTicks;
		for (String x : List.of("1.6", "4")) {
			String at = "pace x" + x + ": ";
			long majors = 0;
			long minors = 0;
			for (long seed = 1; seed <= 12; seed++) {
				DirectorSim.Result fast = flagged(Set.of("director:pace_multiplier=" + x), 30, seed);
				majors += fires(fast, e -> e.tier() == Tier.MAJOR).size();
				minors += fires(fast, e -> e.tier() == Tier.MINOR).size();
				// Never closer than 4b's floors: 1 real hour between majors, 15 real minutes between minors.
				long closestMajor = closest(fires(fast, e -> e.tier() == Tier.MAJOR || e.tier() == Tier.SIGNATURE));
				long closestMinor = closest(fires(fast, e -> e.tier() == Tier.MINOR));
				assertTrue(closestMajor >= hour, at + "seed " + seed + ": majors only " + closestMajor + " ticks apart");
				assertTrue(closestMinor >= hour / 4, at + "seed " + seed + ": minors only " + closestMinor + " ticks apart");
				// Join grace and no major on day 0 are replayed by the sim's own check with the unscaled numbers.
				assertTrue(fast.violations.isEmpty() && fast.rules.joinGrace == normal.getFirst().rules.joinGrace, at + "limits " + fast.violations);
			}
			// Accidents come closer together: more majors and minors than at x1.
			assertTrue(majors > normalMajors && minors > normalMinors, at + "majors " + majors + " (x1 " + normalMajors + "), minors " + minors
					+ " (x1 " + normalMinors + ")");
		}
	}

	private static long closest(List<Event> fires) {
		long closest = Long.MAX_VALUE;
		for (int i = 1; i < fires.size(); i++) {
			closest = Math.min(closest, fires.get(i).play() - fires.get(i - 1).play());
		}
		return closest;
	}
}
