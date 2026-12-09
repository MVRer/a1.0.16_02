package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.DENSE_SHARE;
import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.PlaceRows;
import static com.forzacode.a1016_02.director.SelfCreated3PacingTests.runs;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.director.sc.Sc01Config;
import com.forzacode.a1016_02.director.sc.SimFits;
import com.forzacode.a1016_02.testing.Mc;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3PacingTests} (no world needed). */
class SelfCreated3PacingTestsUnit {
	@BeforeAll
	static void mod() {
		Mc.mod();
	}

	/**
	 * D-119's bounds with round 4's places (R4-P: present by the world's played hours, {@code SimFits.ROUND_4}), every
	 * tempo, every card at its own dice with {@code sc01}'s shares (01+ only while awake): D-070's first hour; from
	 * Proximity 0.40 to 0.55 of the second wave's real moments a played hour (its cards and the moments that are no card
	 * the player goes through); never more than two of them in an hour from the director (its cards and the crumbs; the
	 * depths come when the player goes down, logged); the first real one by Proximity + 1.5 h in four runs of five; the hunts on their
	 * own clock (the hard limits); every answer within its caps (a visit, an in-game day, none in a quiet but a player's
	 * first). The rows: a place met by played hour 6 and 12 for at least 50 % and 90 % of players (F3's, folded in), an
	 * answer felt by session 5 for at least half (R3-P's, kept). {@link SelfCreated2PacingTests} holds D-070, DESIGN 4b and
	 * the traps in the four cases over the same dry runs.
	 */
	@Test
	void theDryRunsKeepTheBoundsAndMeetRoundFoursPlaces() {
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Map<String, CardInfo> byId = new LinkedHashMap<>();
		all.forEach(card -> byId.put(card.id(), card));
		Sc01Config section = new Sc01Config();
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> runs = runs(tempo, all, section, section, null, null, null);
			SelfCreated2PacingTests.Experience wave = SelfCreated2PacingTests.Experience.of(runs, byId);
			PlaceRows places = PlaceRows.of(runs);
			DirectorTestSupport.FirstHour first = DirectorTestSupport.FirstHour.of(runs);
			A1016_02.LOGGER.info("[a1016] sc4 pacing {}: {}; {}; {}", tempo, first.summary(), wave.summary(), places.summary());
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
			assertTrue(places.byHour(places.metBy(), 6) >= 0.5 && places.byHour(places.metBy(), 12) >= 0.9, at + "a place met by hours 6 and 12 (F3)");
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
	 * {@code sc01} versions 5 and 6 step to 7 (R3-P, R4-P, FIX-R4-P): {@code p} 0.06 to 0.10 to 0.09 and {@code s} {0.3,
	 * 0.75} to {0.3, 0.4} to {0.3, 0.85}, each where still the older version's, a hand edit kept; {@code w} stays as it was
	 * (45 or a hand edit), as every other key.
	 */
	@Test
	void theSectionStepsFromFiveAndSixToSevenKeepingHandEdits() {
		for (int from : List.of(5, 6)) {
			for (boolean edited : List.of(false, true)) {
				com.google.gson.JsonObject old = new com.google.gson.JsonObject();
				old.addProperty("version", from);
				old.addProperty("p", edited ? 0.08 : from == 5 ? 0.06 : 0.10);
				com.google.gson.JsonArray shares = new com.google.gson.JsonArray();
				shares.add(edited ? 0.2 : 0.3);
				shares.add(edited ? 0.6 : from == 5 ? 0.75 : 0.4);
				old.add("s", shares);
				old.addProperty("t", 40);
				old.addProperty("w", edited ? 30 : 45);
				com.google.gson.JsonObject sections = new com.google.gson.JsonObject();
				sections.add(Sc01Config.SECTION, old);
				Sc01Config cfg = com.forzacode.a1016_02.core.ModConfig.readSection(sections, Sc01Config.SECTION, Sc01Config.class, Sc01Config::new);
				String at = "from " + from + ", " + (edited ? "edited" : "defaults") + ": ";
				assertTrue(cfg.version == Sc01Config.CURRENT && Sc01Config.CURRENT == 7, at + "version " + cfg.version);
				assertTrue(cfg.simRemainsShare == (edited ? 0.08 : 0.09), at + "p " + cfg.simRemainsShare);
				assertTrue(java.util.Arrays.equals(cfg.laterShares, edited ? new double[] {0.2, 0.6} : new double[] {0.3, 0.85}),
						at + "s " + java.util.Arrays.toString(cfg.laterShares));
				assertTrue(cfg.beatDarkMinutes == (edited ? 30 : 45), at + "w " + cfg.beatDarkMinutes);
				assertTrue(cfg.gapMinutes == 40 && cfg.repeatHours == 2, at + "t " + cfg.gapMinutes + ", u " + cfg.repeatHours);
			}
		}
	}

	/**
	 * FIX-R4-P: a place that arrives (R4-1) is built out of everyone's view, so nobody perceives it when it happens: it is
	 * none of the wave's moments, and it starts no participant's wave gap, buys no quiet and gives no tension (its moment
	 * is meeting or entering the place later, which the visits pace). Held where it could change: no main source of the
	 * director names the arrivals' package (so it hears no arrival: the gap, the quiet and the director's tension are its
	 * own), none of the arrivals' package raises a player's tension or reaches the director, and the dry runs (round 4's
	 * places, the arrived ones in their presence by hour) record no moment of the wave but the crumbs' and the depths'.
	 */
	@Test
	void anArrivalChangesNoParticipantsGapQuietOrTension() throws java.io.IOException {
		java.nio.file.Path mod = java.nio.file.Path.of(System.getProperty("a1016_02.projectDir", "."), "src/main/java/com/forzacode/a1016_02");
		java.nio.file.Path director = mod.resolve("director");
		java.nio.file.Path arrive = mod.resolve("world/sc2/arrive");
		assertTrue(java.nio.file.Files.isDirectory(director) && java.nio.file.Files.isDirectory(arrive), "the sources are not at " + mod);
		List<String> found = new java.util.ArrayList<>();
		int files = 0;
		for (java.nio.file.Path root : List.of(director, arrive)) {
			try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(root)) {
				for (java.nio.file.Path file : walk.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
					files++;
					String text = java.nio.file.Files.readString(file);
					List<String> names = root == director ? List.of("world.sc2.arrive", "ArrivalEvents") : List.of("raiseTension", "Services.director()", "DirectorInit");
					for (String name : names) {
						if (text.contains(name)) {
							found.add(mod.relativize(file) + " names " + name);
						}
					}
				}
			}
		}
		assertTrue(files > 10, "too few sources read: " + files);
		assertTrue(found.isEmpty(), "an arrival reaches a participant's pacing: " + found);

		List<CardInfo> all = DirectorTestSupport.registryDeck();
		Sc01Config section = new Sc01Config();
		int moments = 0;
		for (DirectorSim.Result r : runs(Tempo.SLOW_BURN, all, section, section, null, null, null)) {
			assertTrue(r.params.presence == SimFits.ROUND_4, "the dry runs without round 4's places");
			for (DirectorSim.Event e : r.events) {
				if (e.kind() == DirectorSim.Kind.MOMENT) {
					moments++;
					assertTrue(e.cardId().equals("32b") || e.cardId().equals("32c") || e.cardId().equals("33"), "seed " + r.params.seed + ": a moment " + e.cardId());
				}
			}
		}
		assertTrue(moments > 0, "no moment of the wave that is no card in the dry runs");
	}

	/**
	 * R4-P, the drift guard: the presence tables ({@code SimFits.PLACES}, {@code REACH}, {@code MET_BY}) stay with F3's
	 * explorer model over F3's recorded sites under today's {@code sc34} (10 runs a world, 30 h: each hour's measure within
	 * 0.1 of the table at the hour's middle, from hour 3), and none of them before {@code sc34}'s first hour of places.
	 * A change of the places' hours that moves them fails here, not silently.
	 */
	@Test
	void thePresenceTablesFollowF3sModel() throws java.io.IOException {
		com.forzacode.a1016_02.world.sc2.kit.Sc34Config c = new com.forzacode.a1016_02.world.sc2.kit.Sc34Config();
		assertTrue(SimFits.PLACES[0][0] >= c.openHours && SimFits.REACH[0][0] >= c.openHours, "the first hours");
		PresenceModel.Hours m = PresenceModel.measure(c, PresenceModel.read(), 10, 30, true, false);
		PresenceModel.Hours standing = PresenceModel.measure(c, PresenceModel.read(), 2, 6, false, true);
		double full = 0;
		for (int h = 0; h < standing.hours; h++) {
			full += standing.metWhole(h) / standing.hours;
		}
		assertTrue(Math.abs(full - 0.90) <= 0.04, "every site standing: met in " + full + " of the hours (sc01 p is 0.10 x 0.90)");
		List<String> off = new java.util.ArrayList<>();
		for (int h = 3; h < m.hours; h++) {
			double places = SimFits.at(SimFits.PLACES, h + 0.5);
			double reach = SimFits.at(SimFits.REACH, h + 0.5);
			if (Math.abs(m.metWhole(h) / full - places) > 0.1) {
				off.add("places at " + h + ": " + m.metWhole(h) / full + " against " + places);
			}
			if (Math.abs(m.near22(h) - reach) > 0.1) {
				off.add("reach at " + h + ": " + m.near22(h) + " against " + reach);
			}
			if (h <= 14 && Math.abs(m.metBy(h) - SimFits.at(SimFits.MET_BY, h)) > 0.1) {
				off.add("met by " + h + ": " + m.metBy(h) + " against " + SimFits.at(SimFits.MET_BY, h));
			}
		}
		assertTrue(off.isEmpty(), "the presence tables left F3's model: " + off + "\n" + m.table());
	}

	/**
	 * The wave's moments that are no card (R3-P): 32b and 32c through the director's hook and an answer below the pit
	 * start the player's wave gap; another answer does not; a player the director keeps no pacing for, or rules without
	 * a gap, change nothing; and in the dry runs the crumbs' moments never come inside a gap while 33's start one.
	 * Moved down from {@link SelfCreated3PacingTests#theCrumbsAndTheDepthsStartTheWaveGap}, which keeps the check through
	 * the live director on a server.
	 */
	@Test
	void theCrumbsAndTheDepthsStartTheWaveGap() {
		DirectorMemory memory = new DirectorMemory();
		UUID ana = UUID.randomUUID();
		PacingMemory pacing = memory.pacing(ana, 0);
		long gap = 30 * 60 * 20;
		assertFalse(DirectorImpl.inWaveGap(pacing, 100_000, gap), "no gap before any moment");
		assertTrue(DirectorImpl.waveMoment(memory, ana, 100_000, gap) && pacing.lastGroup() == 100_000, "the moment starts the gap");
		assertTrue(DirectorImpl.inWaveGap(pacing, 100_000 + gap - 1, gap) && !DirectorImpl.inWaveGap(pacing, 100_000 + gap, gap), "30 min");
		assertFalse(DirectorImpl.waveMoment(memory, UUID.randomUUID(), 100_000, gap), "no pacing, no gap");
		assertFalse(DirectorImpl.waveMoment(memory, ana, 200_000, 0) || pacing.lastGroup() != 100_000, "rules without a gap");
		assertTrue(DirectorImpl.belowThePit("33b") && DirectorImpl.belowThePit("33f") && !DirectorImpl.belowThePit("16b")
				&& !DirectorImpl.belowThePit(null), "below the pit");
		long hour = 72_000;
		assertTrue(DirectorImpl.waveMomentMay(null, 0, hour, gap), "no pacing kept: nothing held");
		assertFalse(DirectorImpl.waveMomentMay(pacing, hour - 1, hour, gap), "in the first hour");
		assertFalse(DirectorImpl.waveMomentMay(pacing, 100_000 + gap - 1, hour, gap), "in the gap");
		assertTrue(DirectorImpl.waveMomentMay(pacing, 100_000 + gap, hour, gap), "after the gap");
		List<CardInfo> all = DirectorTestSupport.registryDeck();
		List<DirectorSim.Result> runs = runs(Tempo.SLOW_BURN, all, new Sc01Config(), new Sc01Config(), null, null, p -> {
			p.crumbsPerHour = 2;
			p.visitsPerHour = 2;
			p.depthsShare = 1;
		});
		int crumbs = 0;
		int depths = 0;
		for (DirectorSim.Result r : runs.subList(0, 48)) {
			assertTrue(r.violations.isEmpty(), "seed " + r.params.seed + ": " + r.violations);
			crumbs += (int) r.events.stream().filter(e -> e.kind() == DirectorSim.Kind.MOMENT && e.cardId().startsWith("32")).count();
			depths += (int) r.events.stream().filter(e -> e.kind() == DirectorSim.Kind.MOMENT && e.cardId().equals("33")).count();
		}
		assertTrue(crumbs > 0 && depths > 0, "no moments: " + crumbs + ", " + depths);
	}
}
