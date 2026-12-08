package com.forzacode.a1016_02.debug;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.accident.ArmedTrap;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.director.CardInfo;
import com.forzacode.a1016_02.director.DirectorApi;
import com.forzacode.a1016_02.director.DirectorMemory;
import com.forzacode.a1016_02.director.DirectorSim.Event;
import com.forzacode.a1016_02.director.DirectorSim.Kind;
import com.forzacode.a1016_02.testing.Mc;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link DebugGameTests} (no world needed). */
class DebugGameTestsUnit {
	private static final long[] SEEDS = {Playthrough.DEFAULT_SEED, 1L, 42L};
	private static final Pattern LOCALIZED_DECIMAL = Pattern.compile("\\d,\\d");

	@Test
	void playthroughTwentyHoursHoldsEveryHardLimit() {
		Mc.mod();
		for (long seed : SEEDS) {
			List<Playthrough.Report> reports = Playthrough.runAll(20, seed);
			assertTrue(reports.size() == Tempo.values().length, "one report per tempo, got " + reports.size());
			for (Playthrough.Report report : reports) {
				String at = report.tempo() + "/seed " + seed + ": ";
				// The real deck: every workstream's cards are registered (only debug_ping is left out).
				for (String id : List.of("fog_drift", "sighting_across_water", "tunnel_that_grows", "signature_house_elsewhere", "stop_sign",
						"accident_lava_floor", "missing_first_block")) {
					assertTrue(report.cards().containsKey(id), at + "the playthrough's deck lacks the real card " + id);
				}
				assertTrue(report.leftOut() == 1, at + report.leftOut() + " registered cards left out of the deck (only debug_ping should be)");
				if (seed == Playthrough.DEFAULT_SEED) {
					A1016_02.LOGGER.info("[a1016] playthrough 20h seed {}: {} real cards {}", seed, report.cards().size(), Playthrough.deckByTier(report.cards()));
					// Soft targets are rates: reported in the test log, never asserted.
					A1016_02.LOGGER.info("[a1016] playthrough 20h seed {}: {}", seed, report.summary());
					for (PlaythroughCheck.Check check : report.soft()) {
						A1016_02.LOGGER.info("[a1016]   soft [{}] {}: {}", check.status(), check.name(), check.measured());
					}
				}
				assertTrue(report.result().stageAt(Stage.PROXIMITY) >= 0, at + "never reached Proximity in 20 h, so most limits went untested");
				assertTrue(report.result().count(Kind.FIRE) > 0, at + "nothing fired in 20 h, so the limits went untested");
				int expected = report.limits().groupGap() > 0 && !report.limits().groupCards().isEmpty() ? 8 : 7; // R3-P: the wave's gap when the layer paces
				assertTrue(report.hard().size() == expected, at + "expected " + expected + " hard checks, got " + report.hard().size());
				for (PlaythroughCheck.Check check : report.hard()) {
					assertTrue(check.status() == PlaythroughCheck.Status.PASS, at + check.name() + " broken: " + check.breaches());
				}
			}
		}
	}

	@Test
	void playthroughIsDeterministic() {
		Mc.mod();
		List<String> first = Playthrough.run(Tempo.EARLY, 8, 99L).log();
		List<String> second = Playthrough.run(Tempo.EARLY, 8, 99L).log();
		assertTrue(first.equals(second), "the same seed gave two different playthroughs");
		List<String> other = Playthrough.run(Tempo.EARLY, 8, 100L).log();
		assertFalse(first.equals(other), "a different seed gave the same playthrough");
		assertTrue(first.stream().noneMatch(line -> LOCALIZED_DECIMAL.matcher(line).find()), "the log has a localized decimal");
	}

	@Test
	void hardChecksCatchEveryBrokenLimit() {
		long hour = 72_000;
		PlaythroughCheck.Limits limits = limits(hour);
		Map<String, CardInfo> cards = Map.of("accident_x", new CardInfo("accident_x", Tier.MAJOR, Stage.PROXIMITY, Set.of(), Set.of(CardTag.ACCIDENT), false));

		List<Event> broken = new ArrayList<>();
		broken.add(session(0, Stage.ALONE));
		broken.add(fire(1_000, 1_000, Stage.ALONE, Tier.AMBIENT, "amb_a"));       // 50 s after joining
		broken.add(fire(10_000, 10_000, Stage.ALONE, Tier.AMBIENT, "amb_b"));     // second ambient in Alone
		broken.add(fire(12_000, 12_000, Stage.ALONE, Tier.MINOR, "minor_a"));     // a minor in Alone
		broken.add(stage(15_000, Stage.PROXIMITY));
		broken.add(fire(20_000, 20_000, Stage.PROXIMITY, Tier.MAJOR, "major_a")); // a major on day 0
		broken.add(fire(25_000, 25_000, Stage.PROXIMITY, Tier.MINOR, "minor_b")); // 11 min after minor_a
		broken.add(fire(40_000, 40_000, Stage.PROXIMITY, Tier.MAJOR, "major_b")); // 17 min after major_a
		broken.add(fire(100_000, 100_000, Stage.PROXIMITY, Tier.MAJOR, "accident_x")); // before hour 6
		List<PlaythroughCheck.Check> checks = PlaythroughCheck.hard(broken, limits, cards, List.of("a broken director rule"));
		assertTrue(checks.size() == 7, "expected 7 hard checks, got " + checks.size());
		for (PlaythroughCheck.Check check : checks) {
			assertTrue(check.status() == PlaythroughCheck.Status.FAIL && !check.breaches().isEmpty(), "missed a broken limit: " + check.name());
		}

		List<Event> clean = new ArrayList<>();
		clean.add(session(0, Stage.ALONE));
		clean.add(fire(7_000, 7_000, Stage.ALONE, Tier.AMBIENT, "amb_a"));
		clean.add(stage(20_000, Stage.TRACES));
		clean.add(fire(30_000, 30_000, Stage.TRACES, Tier.MINOR, "minor_a"));
		clean.add(fire(48_000, 48_000, Stage.TRACES, Tier.MINOR, "minor_b"));    // exactly 15 min later
		clean.add(stage(50_000, Stage.PROXIMITY));
		clean.add(fire(60_000, 60_000, Stage.PROXIMITY, Tier.MAJOR, "major_a")); // day 2
		clean.add(fire(132_000, 132_000, Stage.PROXIMITY, Tier.MAJOR, "major_b")); // exactly an hour later
		clean.add(session(200_000, Stage.PROXIMITY));
		clean.add(fire(206_000, 206_000, Stage.PROXIMITY, Tier.AMBIENT, "amb_b")); // 5 min after joining
		clean.add(fire(6 * hour + 72_000, 6 * hour + 72_000, Stage.PROXIMITY, Tier.MAJOR, "accident_x"));
		for (PlaythroughCheck.Check check : PlaythroughCheck.hard(clean, limits, cards, List.of())) {
			assertTrue(check.status() == PlaythroughCheck.Status.PASS, "false alarm on " + check.name() + ": " + check.breaches());
		}

		// Allowing quiet: a quiet and an empty session are left out of the active time the rates use.
		List<Event> timed = new ArrayList<>(clean);
		timed.add(new Event(Kind.QUIET, 140_000, 140_000, Stage.PROXIMITY, null, null, false, 61, 140_000 + 24_000, false, "1d"));
		timed.sort((a, b) -> Long.compare(a.play(), b.play()));
		PlaythroughCheck.Timeline timeline = PlaythroughCheck.timeline(timed, 0, 3 * hour, Stage.ALONE, limits);
		PlaythroughCheck.StageTime proximity = timeline.in(Stage.PROXIMITY);
		// The timeline samples at the director tick (600 ticks here), so stage edges land on the next sample.
		assertTrue(Math.abs(proximity.total() - (3 * hour - 50_000)) <= 600, "Proximity lasted " + proximity.total());
		assertTrue(proximity.active() == proximity.total() - 24_000, "Proximity active " + proximity.active() + " of " + proximity.total());
	}

	@Test
	void overlayTextIgnoresTheSystemLocale() {
		DirectorApi.Snapshot snapshot = new DirectorApi.Snapshot("Ana", true, 2, Stage.PROXIMITY, 12.5, 34.5, 60, Tempo.EARLY, 0.6,
				2 * 72_000 + 14 * 1_200, 5 * 72_000 + 30 * 1_200, 3 * 24_000 + 100, 72_000, true, 5 * 24_000, 0.15, "quiet until day 5",
				List.of(new DirectorApi.Held(Tier.MINOR, "chest_opens", 4 * 1_200, "minor gap")),
				new DirectorMemory.HistoryEntry(72_000, 3, "sighting_close", Tier.MAJOR, true, false, Stage.PROXIMITY, true), 23 * 1_200,
				new DirectorApi.Next("minor gap", 11 * 1_200, -1), new DirectorApi.Next("major gap", 47 * 1_200, 80 * 1_200), 45 * 1_200, false);
		// A fog night on day 3, quiet, a third of the way into its ramp; two players on the ladder.
		Optional<FogSpell> spell = Optional.of(new FogSpell(3 * 24_000L + 11_500, 3 * 24_000L + 23_500, 0.55F, true));
		Locale before = Locale.getDefault();
		List<String> rows;
		try {
			Locale.setDefault(Locale.forLanguageTag("es-ES"));
			String fog = DebugOverlay.fog(spell, 3 * 24_000L + 12_500, FogWeatherRules.Settings.DEFAULT);
			String ladder = DebugOverlay.ladder(List.of(new DebugOverlay.Rung("Ana", true, 2), new DebugOverlay.Rung("Ben", false, 0)));
			String blind = DebugOverlay.blind(List.of(new DebugOverlay.Blind("Ana", true, 64, "blind_step", 5 * 1_200)), 72_000);
			String shot = DebugOverlay.screenshot(List.of(new DebugOverlay.ShotArm("Ana", 36_000, false, true)), -1, null);
			rows = OverlayText.rows(snapshot, "dark_corner (set) at 1, 64, 2", "ridge rising (unseen)", fog, ladder, blind, shot);
		} finally {
			Locale.setDefault(before);
		}
		String text = String.join("\n", rows);
		assertTrue(rows.stream().allMatch(row -> row.indexOf(OverlayPayload.SEPARATOR) > 0), "a row without a label: " + rows);
		assertFalse(LOCALIZED_DECIMAL.matcher(text).find(), "a localized decimal in the overlay: " + text);
		for (String expected : List.of("Ana", "2 taking part", "PROXIMITY", "x0.60", "12.5 (shared)", "your tension 34.5/60", "+15%", "until day 5",
				"chest_opens", "sighting_close (fake)", "felt, someone else's", "23m00s ago", "in 11m00s (minor gap)", "due in 1h20m", "dark_corner",
				"ridge rising", "play 2h14m (world 5h30m)", "day 3", "fog spell\tlevel 0.55, day 3 11500 to day 3 23500 | fog now 0.", "| quiet",
				"ladder\tAna rung 2 (you), Ben rung 0", "blind\tAna (you) blind 64t (3.2 s), last blind_step 5m00s ago",
				"screenshot\tarmed: Ana (1.50 d left, fog on)")) {
			assertTrue(text.contains(expected), "the overlay is missing '" + expected + "':\n" + text);
		}
	}

	/**
	 * The overlay's trap row is the viewer's own (one trap per player): Ana sees hers and how many others are armed,
	 * Ben (no trap of his) sees none and the count, someone alone with their trap sees no count, nobody's sees "none".
	 */
	@Test
	void overlayTrapRowIsTheViewersOwnPlusTheOthersCount() {
		UUID ana = UUID.randomUUID();
		UUID ben = UUID.randomUUID();
		UUID cal = UUID.randomUUID();
		Map<UUID, ArmedTrap> traps = new LinkedHashMap<>();
		traps.put(cal, trap("lava_floor", new BlockPos(100, 12, -40)));
		traps.put(ana, trap("dark_corner", new BlockPos(1, 64, 2)));
		String anas = DebugOverlay.trap(traps, ana);
		String bens = DebugOverlay.trap(traps, ben);
		assertTrue(anas.startsWith("dark_corner (set) at 1, 64, 2") && anas.endsWith("| 1 other armed") && !anas.contains("lava_floor"),
				"Ana's row: " + anas);
		assertTrue(bens.equals("none | 2 others armed"), "Ben's row: " + bens);
		assertTrue(DebugOverlay.trap(Map.of(ana, traps.get(ana)), ana).equals("dark_corner (set) at 1, 64, 2"), "a lone trap got a count");
		assertTrue(DebugOverlay.trap(Map.of(), ana).equals("none"), "nobody's trap: " + DebugOverlay.trap(Map.of(), ana));
	}

	@Test
	void overlayPayloadRoundTrips() {
		OverlayPayload payload = new OverlayPayload(true, List.of("stage\tPROXIMITY", "tension\t12.5/60"));
		ByteBuf buf = Unpooled.buffer();
		try {
			OverlayPayload.CODEC.encode(buf, payload);
			OverlayPayload decoded = OverlayPayload.CODEC.decode(buf);
			assertTrue(decoded.equals(payload), "decoded " + decoded);
		} finally {
			buf.release();
		}
		assertTrue(OverlayPayload.TYPE.id().toString().equals("a1016_02:debug/overlay"), "payload id " + OverlayPayload.TYPE.id());
	}

	/** A run that reached Telling (simTellingAtHour) is checked for "sightings almost none"; one that did not is not. */
	@Test
	void softCheckSightingsInTelling() {
		long hour = 72_000;
		PlaythroughCheck.Limits limits = limits(hour);
		Map<String, CardInfo> cards = Map.of("sight", new CardInfo("sight", Tier.MINOR, Stage.TRACES, Set.of(), Set.of(CardTag.SIGHTING), true),
				"scar", new CardInfo("scar", Tier.MINOR, Stage.TRACES, Set.of(), Set.of(CardTag.SCAR), false));
		List<Event> base = new ArrayList<>();
		base.add(session(0, Stage.ALONE));
		base.add(stage(600, Stage.PROXIMITY));
		for (int i = 0; i < 5; i++) {
			base.add(fire(i * hour + 30_000, i * hour + 30_000, Stage.PROXIMITY, Tier.MINOR, "sight"));
		}
		String name = "Telling: sightings";
		PlaythroughCheck.Timeline noTelling = PlaythroughCheck.timeline(base, 0, 10 * hour, Stage.ALONE, limits);
		assertTrue(PlaythroughCheck.soft(base, noTelling, limits, cards).stream().noneMatch(c -> c.name().startsWith(name)),
				"a run that never reached Telling got the Telling check");

		List<Event> quiet = new ArrayList<>(base);
		quiet.add(new Event(Kind.TELLING, 5 * hour, 5 * hour, Stage.PROXIMITY, null, null, false, 0, -1, true, "named him"));
		quiet.add(stage(5 * hour, Stage.TELLING));
		quiet.add(fire(6 * hour, 6 * hour, Stage.TELLING, Tier.MINOR, "sight"));
		quiet.add(fire(7 * hour, 7 * hour, Stage.TELLING, Tier.MINOR, "scar"));
		PlaythroughCheck.Check ok = PlaythroughCheck.soft(quiet, PlaythroughCheck.timeline(quiet, 0, 10 * hour, Stage.ALONE, limits), limits, cards)
				.stream().filter(c -> c.name().startsWith(name)).findFirst().orElse(null);
		assertTrue(ok != null && ok.status() == PlaythroughCheck.Status.PASS, "one sighting in 5 h of Telling is almost none: " + ok);

		List<Event> busy = new ArrayList<>(quiet);
		busy.add(fire(8 * hour, 8 * hour, Stage.TELLING, Tier.MINOR, "sight"));
		busy.add(fire(9 * hour, 9 * hour, Stage.TELLING, Tier.MINOR, "sight"));
		PlaythroughCheck.Check off = PlaythroughCheck.soft(busy, PlaythroughCheck.timeline(busy, 0, 10 * hour, Stage.ALONE, limits), limits, cards)
				.stream().filter(c -> c.name().startsWith(name)).findFirst().orElse(null);
		assertTrue(off != null && off.status() == PlaythroughCheck.Status.OFF && !off.failed(), "3 sightings in 5 h of Telling passed: " + off);
	}

	/**
	 * R3-P: the second wave's moments apart is a hard check: its cards and its moments that are no card (the crumbs')
	 * never closer than the gap; the depths' (33) only start it.
	 */
	@Test
	void theSecondWavesMomentsApartIsAHardCheck() {
		long hour = 72_000;
		long gap = hour / 2;
		PlaythroughCheck.Limits plain = limits(hour);
		PlaythroughCheck.Limits limits = new PlaythroughCheck.Limits(hour, 600, 6_000, 18_000, 1, 1, 6 * hour, 6, 1.0, 1.0, 1, 2, 2 * hour, 4 * hour, 0.25,
				java.util.Set.of(), 0, java.util.Set.of("w_a", "w_b"), gap);
		List<Event> events = new ArrayList<>();
		events.add(session(0, Stage.PROXIMITY));
		events.add(fire(hour, hour, Stage.PROXIMITY, Tier.MINOR, "w_a"));
		events.add(new Event(Kind.MOMENT, hour + gap / 3, hour + gap / 3, Stage.PROXIMITY, null, "33", false, 0, -1, false, "")); // starts it
		events.add(fire(hour + gap, hour + gap, Stage.PROXIMITY, Tier.MINOR, "w_b"));                                      // 20 min after 33
		events.add(new Event(Kind.MOMENT, 3 * hour, 3 * hour, Stage.PROXIMITY, null, "32c", false, 0, -1, false, ""));
		events.add(new Event(Kind.MOMENT, 3 * hour + gap / 6, 3 * hour + gap / 6, Stage.PROXIMITY, null, "32b", false, 0, -1, false, ""));
		events.add(fire(5 * hour, 5 * hour, Stage.PROXIMITY, Tier.MINOR, "w_a"));
		String name = "at least 30 min between the second wave's moments";
		PlaythroughCheck.Check check = PlaythroughCheck.hard(events, limits, Map.of(), List.of()).stream().filter(c -> c.name().equals(name)).findFirst()
				.orElse(null);
		assertTrue(check != null && check.failed() && check.breaches().size() == 2, "two breaches: " + check);
		assertTrue(PlaythroughCheck.hard(events, plain, Map.of(), List.of()).stream().noneMatch(c -> c.name().equals(name)), "no gap, no check");
	}

	private static ArmedTrap trap(String type, BlockPos pos) {
		return new ArmedTrap(type, Level.OVERWORLD, pos, List.of(), List.of(), Optional.empty(), List.of(), ArmedTrap.Phase.SET,
				new ArmedTrap.Window(0, 0, 0, ArmedTrap.NO_CLOCK), pos, pos, "test", 0, Set.of(), Optional.empty());
	}

	private static PlaythroughCheck.Limits limits(long hour) {
		return new PlaythroughCheck.Limits(hour, 600, 6_000, 18_000, 1, 1, 6 * hour, 6, 1.0, 1.0, 1, 2, 2 * hour, 4 * hour, 0.25, java.util.Set.of(), 0, java.util.Set.of(), 0);
	}

	private static Event session(long play, Stage stage) {
		return new Event(Kind.SESSION_START, play, play, stage, null, null, false, 0, -1, false, "");
	}

	private static Event stage(long play, Stage stage) {
		return new Event(Kind.STAGE, play, play, stage, null, null, false, 0, -1, false, "");
	}

	private static Event fire(long play, long dayTicks, Stage stage, Tier tier, String id) {
		return new Event(Kind.FIRE, play, dayTicks, stage, tier, id, false, 0, -1, false, "");
	}
}
