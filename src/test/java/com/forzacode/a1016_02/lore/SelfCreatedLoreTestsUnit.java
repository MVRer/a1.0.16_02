package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.lore.sc.RecordConfig;
import com.forzacode.a1016_02.lore.sc.RecordRules;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedLoreTests} (no world needed). */
class SelfCreatedLoreTestsUnit {
	private static final ZoneId UTC = ZoneOffset.UTC;
	private static final LocalTime ONE = LocalTime.of(1, 0);
	private static final LocalTime HALF_FOUR = LocalTime.of(4, 30);

	private static long at(int month, int day, int hour, int minute) {
		return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, UTC).toInstant().toEpochMilli();
	}

	private static LocalTime timeOf(long millis) {
		return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), UTC).toLocalTime();
	}

	/** In the gap, in the latest night window it holds, deterministic by the nonce; else the middle of the gap. */
	@Test
	void theFakeLastPlayedIsInTheGapAtNightAndDeterministic() {
		long quit = at(10, 10, 20, 0);
		long now = at(10, 11, 15, 0);
		for (long nonce : new long[] {1L, -7L, 42L, Long.MAX_VALUE, 123_456_789L}) {
			long fake = RecordRules.fakeLastPlayed(nonce, quit, now, ONE, HALF_FOUR, UTC);
			assertTrue(fake >= at(10, 11, 1, 0) && fake <= at(10, 11, 4, 30), "nonce " + nonce + ": " + timeOf(fake));
			assertTrue(fake == RecordRules.fakeLastPlayed(nonce, quit, now, ONE, HALF_FOUR, UTC), "not deterministic");
		}
		assertTrue(RecordRules.fakeLastPlayed(1L, quit, now, ONE, HALF_FOUR, UTC) != RecordRules.fakeLastPlayed(42L, quit, now, ONE, HALF_FOUR, UTC),
				"the nonce picks nothing");
		// Several nights in the gap: the latest one.
		long weekLater = at(10, 17, 12, 0);
		long fake = RecordRules.fakeLastPlayed(5L, quit, weekLater, ONE, HALF_FOUR, UTC);
		assertTrue(fake >= at(10, 17, 1, 0) && fake <= at(10, 17, 4, 30), "not the latest night: " + java.time.Instant.ofEpochMilli(fake));
		// The gap starts inside a night: only the part after the quit.
		long lateQuit = at(10, 11, 3, 0);
		long cut = RecordRules.fakeLastPlayed(9L, lateQuit, at(10, 11, 12, 0), ONE, HALF_FOUR, UTC);
		assertTrue(cut > lateQuit && cut <= at(10, 11, 4, 30), "outside the gap's part of the night: " + timeOf(cut));
		// No night in the gap: the middle.
		long dayQuit = at(10, 11, 8, 0);
		long dayNow = at(10, 11, 18, 0);
		assertTrue(RecordRules.fakeLastPlayed(3L, dayQuit, dayNow, ONE, HALF_FOUR, UTC) == at(10, 11, 13, 0), "not the middle of the gap");
		// No gap at all: the real time.
		assertTrue(RecordRules.fakeLastPlayed(3L, dayNow, dayQuit, ONE, HALF_FOUR, UTC) == dayNow, "a fake with no gap");
		// A window past midnight (23:00 to 02:00).
		long wrap = RecordRules.fakeLastPlayed(11L, at(10, 11, 20, 0), at(10, 12, 12, 0), LocalTime.of(23, 0), LocalTime.of(2, 0), UTC);
		assertTrue(wrap >= at(10, 11, 23, 0) && wrap <= at(10, 12, 2, 0), "the window past midnight: " + java.time.Instant.ofEpochMilli(wrap));
		}

	/** Both files round-trip; anything missing or unreadable reads as none, never failing. */
	@Test
	void theFilesRoundTripLeniently() {
		RecordRules.ServerFile file = new RecordRules.ServerFile(Optional.of(new RecordRules.Beat(77L, false)), Optional.of(new RecordRules.Beat(-5L, true)),
				true, 123_456L, 18_000L);
		RecordRules.ServerFile back = RecordRules.tag(RecordRules.bytes(file.save())).map(RecordRules.ServerFile::load).orElseThrow();
		assertTrue(back.equals(file), "the server's file: " + back);
		assertTrue(RecordRules.ServerFile.load(new CompoundTag()).equals(RecordRules.ServerFile.EMPTY), "an empty tag");
		CompoundTag broken = new CompoundTag();
		broken.putString("a", "not a beat");
		broken.putInt("b", 7);
		broken.putString("stopMs", "soon");
		assertTrue(RecordRules.ServerFile.load(broken).equals(RecordRules.ServerFile.EMPTY), "a broken tag");
		assertTrue(RecordRules.tag(new byte[] {1, 2, 3}).isEmpty() && RecordRules.tag(null).isEmpty(), "garbage read as a tag");
		Set<Long> seen = new LinkedHashSet<>(List.of(3L, 1L, 2L));
		assertTrue(RecordRules.loadSeen(RecordRules.tag(RecordRules.bytes(RecordRules.saveSeen(seen))).orElseThrow()).equals(seen), "the seen file");
		assertTrue(RecordRules.loadSeen(new CompoundTag()).isEmpty(), "no seen beats");
		}

	/** (a) shows after 6 hours away, once (or all this run once shown), never off; (b) once; a debug arm skips the gap. */
	@Test
	void theWorldListShowsEachBeatOnce() {
		long gap = new RecordConfig().gapMillis();
		assertTrue(gap == 6L * 3_600_000L, "6 hours is " + gap);
		long stop = at(10, 10, 20, 0);
		Optional<RecordRules.Beat> beat = Optional.of(new RecordRules.Beat(9L, false));
		assertFalse(RecordRules.showsLast(true, Optional.empty(), Set.of(), false, stop, stop + gap, gap), "nothing armed");
		assertFalse(RecordRules.showsLast(true, beat, Set.of(), false, stop, stop + gap - 1, gap), "under 6 hours away");
		assertTrue(RecordRules.showsLast(true, beat, Set.of(), false, stop, stop + gap, gap), "6 hours away");
		assertFalse(RecordRules.showsLast(true, beat, Set.of(9L), false, stop, stop + gap, gap), "shown before");
		assertTrue(RecordRules.showsLast(true, beat, Set.of(9L), true, stop, stop + gap, gap), "shown in this run");
		assertFalse(RecordRules.showsLast(false, beat, Set.of(), true, stop, stop + gap, gap), "the layer off");
		assertTrue(RecordRules.showsLast(true, Optional.of(new RecordRules.Beat(9L, true)), Set.of(), false, stop, stop + 1, gap), "nogap");
		assertFalse(RecordRules.showsLast(true, beat, Set.of(), false, 0L, stop + gap, gap), "no stop written");
		Optional<RecordRules.Beat> version = Optional.of(new RecordRules.Beat(4L, false));
		assertTrue(RecordRules.showsVersion(true, version, Set.of(9L), false), "the version beat");
		assertFalse(RecordRules.showsVersion(true, version, Set.of(4L), false), "the version shown twice");
		assertTrue(RecordRules.showsVersion(true, version, Set.of(4L), true), "the version in this run");
		assertFalse(RecordRules.showsVersion(false, version, Set.of(), false), "the version with the layer off");
		assertTrue(RecordRules.CANON_VERSION.equals("a1.0.16_02") && RecordRules.CANON_SEED.equals("478868574082066804"), "the canon numbers");
		}

	/** (b) arms at a night stop from Telling, 2 days after (a) was shown, once; never on a day stop, early, or held. */
	@Test
	void theVersionArmsAtANightStopTwoDaysAfter() {
		int telling = Stage.TELLING.level();
		assertTrue(RecordRules.versionArms(true, false, false, 5L, 7L, 2.0, telling, 3, 15_000L), "a night stop 2 days after");
		assertFalse(RecordRules.versionArms(true, false, false, 5L, 6L, 2.0, telling, 3, 15_000L), "1 day after");
		assertFalse(RecordRules.versionArms(true, false, false, -1L, 7L, 2.0, telling, 3, 15_000L), "(a) never shown");
		assertFalse(RecordRules.versionArms(true, false, false, 5L, 7L, 2.0, Stage.PROXIMITY.level(), 3, 15_000L), "before Telling");
		assertFalse(RecordRules.versionArms(true, false, false, 5L, 7L, 2.0, telling, 3, 12_999L), "a day stop");
		assertFalse(RecordRules.versionArms(true, false, false, 5L, 7L, 2.0, telling, 3, 23_000L), "a dawn stop");
		assertFalse(RecordRules.versionArms(true, true, false, 5L, 7L, 2.0, telling, 3, 15_000L), "done");
		assertFalse(RecordRules.versionArms(true, false, true, 5L, 7L, 2.0, telling, 3, 15_000L), "armed already");
		assertFalse(RecordRules.versionArms(false, false, false, 5L, 7L, 2.0, telling, 3, 15_000L), "the story holds it");
		}

	/** The card: sc_14, MINOR, Traces, TEXT and UNSHARED, WATCHER and VISITOR, no fake; the section reads fresh at version 2 with the design's numbers. */
	@Test
	void theRecordCardAndSection() {
		Mc.mod();
		EventCard card = CardRegistry.get("sc_14").orElseThrow(() -> new AssertionError("sc_14 is not registered"));
		assertTrue(card.tier() == Tier.MINOR && card.earliestStage() == Stage.TRACES && card.tags().equals(Set.of(CardTag.TEXT, CardTag.UNSHARED))
				&& card.habits().equals(Set.of(Habit.WATCHER, Habit.VISITOR)) && !card.hasFake(), "the card's shape");
		RecordConfig c = ModConfig.readSection(new JsonObject(), RecordConfig.SECTION, RecordConfig.class, RecordConfig::new);
		assertTrue(c.version == 2 && c.gapHours == 6.0 && c.nightFromTime().equals(ONE) && c.nightToTime().equals(HALF_FOUR) && c.versionFromStage == 3
				&& c.versionAfterDays == 2.0 && c.seedFromStage == 2 && c.stats && c.statsRadius == 64.0, "sc14");
		RecordConfig bad = new RecordConfig();
		bad.nightFrom = "late";
		assertTrue(bad.nightFromTime().equals(ONE), "a bad time is not the default");
		}
}
