package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.DENSE_SHARE;
import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.PlaceRows;
import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.runs;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.director.sc.Sc01Config;
import com.forzacode.a1016_02.director.sc.SimFits;
import com.forzacode.a1016_02.testing.Mc;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3PacingTests} (no world needed). */
class SelfCreated3PacingTestsUnit {
	@BeforeAll
	static void mod() {
		Mc.mod();
	}

	/**
	 * Round 3's bounds (D-119), every tempo, every card at its own dice with {@code sc01}'s shares (01+ at round 3's
	 * share, only while awake): from Proximity 0.40 to 0.55 of the second wave's real moments a played hour (its cards
	 * and the moments that are no card); never more than two of them in an hour from the director (its cards and the
	 * crumbs; the depths come when the player goes down and are logged); the first real one by Proximity + 1.5 h in four
	 * runs of five; the hunts on their own clock (the hard limits); every answer within its caps (a visit, an in-game day,
	 * none in a quiet but a player's first). The rows: a sign by session 3 for at least 80 % of players, an answer felt by
	 * session 5 for at least half. {@link SelfCreated2PacingTests} holds D-070, DESIGN 4b and the traps in the four cases
	 * over the same dry runs.
	 */
	@Test
	void theDryRunsKeepRoundThreesBoundsAndMeetItsPlaces() {
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Sc01Config section = new Sc01Config();
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> runs = runs(tempo, all, section, section, null, null, null);
			SelfCreated2PacingTests.Experience wave = SelfCreated2PacingTests.Experience.of(runs, byId);
			PlaceRows places = PlaceRows.of(runs);
			DirectorTestSupport.FirstHour first = DirectorTestSupport.FirstHour.of(runs);
			A1016_02.LOGGER.info("[a1016] sc3 pacing {}: {}; {}; {}", tempo, first.summary(), wave.summary(), places.summary());
			String at = tempo + ": " + wave.summary() + "; " + places.summary() + ": ";
			for (DirectorSim.Result run : runs) {
				assertTrue(run.violations.isEmpty(), at + "seed " + run.params.seed + ": " + run.violations);
				List<String> hard = DirectorTestSupport.feltHardLimits(run, all);
				assertTrue(hard.isEmpty(), at + "seed " + run.params.seed + ": " + hard);
			}
			assertTrue(first.by30() * 4 >= first.runs() * 3 && first.by45() * 10 >= first.runs() * 9, at + "the first hour: " + first.summary());
			assertTrue(wave.proximityRealPerHour() >= 0.40 && wave.proximityRealPerHour() <= 0.55, at + "not 0.40 to 0.55 real an hour from Proximity");
			assertTrue(places.mostDirectorAnHour() <= 2, at + "more than two of the wave's moments in an hour from the director");
			assertTrue(wave.beatShare() >= 0.8, at + "the first real moment comes late");
			assertTrue(wave.beforeStage() == 0, at + "a moment before its stage");
			assertTrue(places.mostAVisit() <= SimFits.ANSWERS_PER_VISIT_MAX + 2 && places.mostADay() <= SimFits.ANSWERS_PER_DAY
					&& places.inQuiet() == 0, at + "an answer past its caps");
			assertTrue(places.share(places.sign(), 3) >= 0.8, at + "a sign by session 3");
			assertTrue(places.share(places.answered(), 5) >= 0.5, at + "an answer by session 5");
		}
	}

	/**
	 * A dense world (a third of every hour of play at his places, visits three times the dry runs'), every tempo: the
	 * answers keep their caps (a visit, an in-game day, the quiet) and their tension buys quiets rather than a stream:
	 * at most 1.5 answers an hour of awake play on average; the director still paces the wave (never more than two of
	 * its moments in an hour, every hard limit).
	 */
	@Test
	void aDenseWorldKeepsItsAnswersToTheirCaps() {
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Sc01Config section = new Sc01Config();
		Sc01Config dense = new Sc01Config();
		dense.simRemainsShare = DENSE_SHARE;
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> runs = runs(tempo, all, section, dense, null, null, null);
			SelfCreated2PacingTests.Experience wave = SelfCreated2PacingTests.Experience.of(runs, byId);
			PlaceRows places = PlaceRows.of(runs);
			DirectorTestSupport.FourB rates = DirectorTestSupport.FourB.of(runs, all);
			A1016_02.LOGGER.info("[a1016] sc3 dense {}: {}; {}; {}", tempo, rates.summary(), wave.summary(), places.summary());
			String at = tempo + " (dense): " + places.summary() + ": ";
			for (DirectorSim.Result run : runs) {
				assertTrue(run.violations.isEmpty(), at + "seed " + run.params.seed + ": " + run.violations);
				List<String> hard = DirectorTestSupport.feltHardLimits(run, all);
				assertTrue(hard.isEmpty(), at + "seed " + run.params.seed + ": " + hard);
			}
			assertTrue(places.mostAVisit() <= SimFits.ANSWERS_PER_VISIT_MAX + 2 && places.mostADay() <= SimFits.ANSWERS_PER_DAY
					&& places.inQuiet() == 0, at + "an answer past its caps");
			assertTrue(places.answersPerHour() <= 1.5, at + "the answers come as a stream");
			assertTrue(places.mostDirectorAnHour() <= 2, at + "more than two of the wave's moments in an hour from the director");
		}
	}

	/**
	 * {@code sc01} version 5 steps to 6 (R3-P): {@code p} 0.06 to 0.10 and {@code s}'s minor share 0.75 to 0.4 where still
	 * version 5's, a hand edit kept (the ambient share and every other key as they were).
	 */
	@Test
	void theSectionStepsFromFiveToSixKeepingHandEdits() {
		for (boolean edited : List.of(false, true)) {
			com.google.gson.JsonObject old = new com.google.gson.JsonObject();
			old.addProperty("version", 5);
			old.addProperty("p", edited ? 0.08 : 0.06);
			com.google.gson.JsonArray shares = new com.google.gson.JsonArray();
			shares.add(edited ? 0.2 : 0.3);
			shares.add(edited ? 0.6 : 0.75);
			old.add("s", shares);
			old.addProperty("t", 40);
			com.google.gson.JsonObject sections = new com.google.gson.JsonObject();
			sections.add(Sc01Config.SECTION, old);
			Sc01Config cfg = com.forzacode.a1016_02.core.ModConfig.readSection(sections, Sc01Config.SECTION, Sc01Config.class, Sc01Config::new);
			String at = (edited ? "edited" : "defaults") + ": ";
			assertTrue(cfg.version == Sc01Config.CURRENT && Sc01Config.CURRENT == 6, at + "version " + cfg.version);
			assertTrue(cfg.simRemainsShare == (edited ? 0.08 : 0.10), at + "p " + cfg.simRemainsShare);
			assertTrue(java.util.Arrays.equals(cfg.laterShares, edited ? new double[] {0.2, 0.6} : new double[] {0.3, 0.4}),
					at + "s " + java.util.Arrays.toString(cfg.laterShares));
			assertTrue(cfg.gapMinutes == 40, at + "t " + cfg.gapMinutes);
		}
	}
}
