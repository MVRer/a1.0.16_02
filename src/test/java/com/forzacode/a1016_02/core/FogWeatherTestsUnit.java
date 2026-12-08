package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link FogWeatherTests} (no world needed). */
class FogWeatherTestsUnit {
	@Test
	void fogSpellCodecsRoundTrip() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		List<FogSpell> spells = List.of(new FogSpell(11_500L, 23_500L, 0.45F, false), new FogSpell(5 * FogWeatherTests.DAY - 1000, 5 * FogWeatherTests.DAY + 11_500, 0.65F, true),
				new FogSpell(0L, 0L, 0.0F, false), new FogSpell(-1000L, 3_000_000_000L, 1.0F, true));
		for (FogSpell spell : spells) {
			Tag saved = FogSpell.CODEC.encodeStart(ops, spell).getOrThrow();
			assertTrue(FogSpell.CODEC.parse(ops, saved).getOrThrow().equals(spell), "codec " + spell + " -> " + saved);
			assertTrue(FogWeatherTests.roundTrip(FogSpell.STREAM_CODEC, spell).equals(spell), "stream codec " + spell);
			assertTrue(FogWeatherTests.roundTrip(ClientEffects.FogSpell.CODEC, new ClientEffects.FogSpell(Optional.of(spell))).spell().equals(Optional.of(spell)),
					"payload " + spell);
			ClientEffects.Sync sync = new ClientEffects.Sync(true, 0.3F, Optional.of(spell));
			assertTrue(FogWeatherTests.roundTrip(ClientEffects.Sync.CODEC, sync).equals(sync), "sync " + sync);
		}
		assertTrue(FogWeatherTests.roundTrip(ClientEffects.FogSpell.CODEC, new ClientEffects.FogSpell(Optional.empty())).spell().isEmpty(), "payload none");
		ClientEffects.Sync clear = new ClientEffects.Sync(false, 0.15F);
		assertTrue(clear.fogSpell().isEmpty() && FogWeatherTests.roundTrip(ClientEffects.Sync.CODEC, clear).equals(clear), "sync without a spell");

		CompoundTag noQuiet = new CompoundTag();
		noQuiet.putLong("from", 100L);
		noQuiet.putLong("until", 50L);
		noQuiet.putFloat("level", 3.0F);
		FogSpell clamped = FogSpell.CODEC.parse(ops, noQuiet).getOrThrow();
		assertTrue(clamped.equals(new FogSpell(100L, 100L, 1.0F, false)), "quiet defaults to false, until never before from, level 0..1: " + clamped);
		assertTrue(new FogSpell(0L, 10L, Float.NaN, false).level() == 0.0F, "NaN level");
	}

	/**
	 * FIX-CORE (R2#5): a spell carries the ease it was made with. Made with a server's numbers it keeps them through the
	 * save codec, the stream codec and the payload; its amount is its own ease whatever settings a caller passes (so a
	 * client on other numbers draws the server's fog); a spell saved without them (v1.2.0) takes the installed settings
	 * when it loads; the rolls and the hand-over stamp the settings they run on.
	 */
	@Test
	void aFogSpellCarriesItsOwnEase() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		FogWeatherRules.Settings server = new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), FogWeatherTests.D.secondNightChance(), FogWeatherTests.D.clearNightsBeforeFog(),
				FogWeatherTests.D.morningCarryChance(), FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(), FogWeatherTests.D.quietShare(), 5_000L, 800L, 2.0);
		FogSpell spell = new FogSpell(FogWeatherTests.DAY + 11_500, FogWeatherTests.DAY + 23_500, 0.7F, false, server);
		assertTrue(spell.rampTicks() == 5_000L && spell.fadeTicks() == 800L && spell.exponent() == 2.0, "the settings' ease " + spell);
		FogSpell installed = new FogSpell(FogWeatherTests.DAY + 11_500, FogWeatherTests.DAY + 23_500, 0.7F, false);
		FogWeatherRules.Settings now = FogWeatherRules.settings();
		assertTrue(installed.rampTicks() == now.rampTicks() && installed.fadeTicks() == now.fadeTicks() && installed.exponent() == now.easeExponent(),
				"the four-number spell does not take the installed ease " + installed);
		Tag saved = FogSpell.CODEC.encodeStart(ops, spell).getOrThrow();
		assertTrue(FogSpell.CODEC.parse(ops, saved).getOrThrow().equals(spell) && FogWeatherTests.roundTrip(FogSpell.STREAM_CODEC, spell).equals(spell)
				&& FogWeatherTests.roundTrip(ClientEffects.FogSpell.CODEC, new ClientEffects.FogSpell(Optional.of(spell))).spell().equals(Optional.of(spell)),
				"a codec lost the ease: " + saved);
		CompoundTag old = ((CompoundTag) saved).copy();
		old.remove("ramp");
		old.remove("fade");
		old.remove("exponent");
		FogSpell loaded = FogSpell.CODEC.parse(ops, old).getOrThrow();
		assertTrue(loaded.equals(new FogSpell(spell.fromClock(), spell.untilClock(), spell.level(), spell.quiet(), now)),
				"a v1.2.0 spell did not take the installed ease at load: " + loaded);
		for (long t = spell.fromClock() - 100; t <= spell.untilClock() + 100; t += 37) {
			double own = spell.amount(t, 5_000, 800, 2.0);
			assertTrue(spell.amount(t) == own && spell.amount(t, FogWeatherTests.D) == own && FogLimits.spellAmount(Optional.of(spell), t, FogWeatherTests.D) == own
					&& FogLimits.spellAmount(Optional.of(spell), t) == own, "not the spell's own ease at " + t);
		}
		assertTrue(FogLimits.of(12, 12, 0.3F, FogWeatherTests.DAY + 12_000, Optional.of(spell), FogLimits.Shape.DEFAULT, FogWeatherTests.D)
				.equals(FogLimits.of(12, 12, 0.3F, FogWeatherTests.DAY + 12_000, Optional.of(spell), FogLimits.Shape.DEFAULT, server)), "FogLimits read the settings");

		FogWeatherRules.History history = new FogWeatherRules.History(9, 4, false, false);
		FogSpell night = FogWeatherRules.night(RandomSource.create(1), 9, Stage.PROXIMITY, history, server).orElseThrow();
		FogSpell day = FogWeatherRules.day(RandomSource.create(1), 9, Stage.REMOVAL, history, Optional.empty(), FogWeatherTests.alwaysDays(server)).orElseThrow();
		FogSpell joined = FogWeatherRules.handOver(Optional.of(day), night, 9 * FogWeatherTests.DAY + 10_000, server);
		for (FogSpell s : List.of(night, day, joined)) {
			assertTrue(s.rampTicks() == 5_000L && s.fadeTicks() == 800L && s.exponent() == 2.0, "a rolled spell without the settings' ease " + s);
		}
		FogSpell clamped = new FogSpell(0L, 10L, 0.5F, false, -5L, -5L, Double.NaN);
		assertTrue(clamped.rampTicks() == 0L && clamped.fadeTicks() == 0L && clamped.exponent() == 3.0
				&& new FogSpell(0L, 10L, 0.5F, false, 1L, 1L, 20.0).exponent() == 8.0, "the ease is not clamped: " + clamped);
		assertTrue(spell.withClocks(5L, 9L).equals(new FogSpell(5L, 9L, 0.7F, false, server)), "withClocks");
	}

	/**
	 * FIX-CORE (R2#1): {@link FogSpell#counts} is the one "is there fog now" rule: from half the spell's level
	 * ({@code fogGateShare}, 0.5) on the way in to half on the way out, never outside, never for a spell of level 0, and
	 * the share is the settings' (installed like the rest, clamped, NaN is the default).
	 */
	@Test
	void aFogSpellCountsFromHalfItsLevel() {
		FogSpell spell = new FogSpell(FogWeatherTests.DAY + 11_500, FogWeatherTests.DAY + 23_500, 0.6F, false, FogWeatherTests.D);
		assertTrue(FogWeatherTests.D.fogGateShare() == 0.5 && FogWeatherRules.DEFAULT_GATE_SHARE == 0.5, "the default gate share");
		assertTrue(!spell.counts(FogWeatherTests.DAY + 11_499) && !spell.counts(FogWeatherTests.DAY + 11_500) && !spell.counts(FogWeatherTests.DAY + 11_600) && !spell.counts(FogWeatherTests.DAY + 23_500)
				&& !spell.counts(FogWeatherTests.DAY + 23_400), "a spell's edges count as fog");
		assertTrue(spell.counts(FogWeatherTests.DAY + 14_000) && spell.counts(FogWeatherTests.DAY + 20_000), "a spell at full does not count");
		long firstIn = -1;
		long lastOut = -1;
		for (long t = spell.fromClock(); t < spell.untilClock(); t++) {
			boolean counts = spell.counts(t);
			assertTrue(counts == spell.counts(t, 0.5) && counts == spell.amount(t) >= 0.5 * spell.level(), "counts at " + t);
			if (counts && firstIn < 0) {
				firstIn = t;
			}
			if (counts) {
				lastOut = t;
			}
		}
		assertTrue(firstIn > spell.fromClock() + 1000 && firstIn < spell.fromClock() + FogWeatherTests.D.rampTicks() && lastOut > spell.untilClock() - FogWeatherTests.D.fadeTicks()
				&& lastOut < spell.untilClock() - 500, "the gate opens at " + firstIn + " and closes at " + lastOut);
		assertTrue(spell.counts(FogWeatherTests.DAY + 11_501, 0.0) && !spell.counts(FogWeatherTests.DAY + 11_500, 0.0) && spell.counts(FogWeatherTests.DAY + 14_000, 1.5)
				&& !spell.counts(FogWeatherTests.DAY + 12_000, 1.5), "share 0 counts any fog, a share over 1 is 1");
		assertTrue(!new FogSpell(FogWeatherTests.DAY, 2 * FogWeatherTests.DAY, 0.0F, false, FogWeatherTests.D).counts(FogWeatherTests.DAY + 6_000), "a spell of level 0 counts");
		FogWeatherRules.Settings strict = new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), FogWeatherTests.D.secondNightChance(), FogWeatherTests.D.clearNightsBeforeFog(),
				FogWeatherTests.D.morningCarryChance(), FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(), FogWeatherTests.D.quietShare(), FogWeatherTests.D.rampTicks(), FogWeatherTests.D.fadeTicks(),
				FogWeatherTests.D.easeExponent(), 7.0);
		FogWeatherRules.Settings nan = new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), FogWeatherTests.D.secondNightChance(), FogWeatherTests.D.clearNightsBeforeFog(),
				FogWeatherTests.D.morningCarryChance(), FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(), FogWeatherTests.D.quietShare(), FogWeatherTests.D.rampTicks(), FogWeatherTests.D.fadeTicks(),
				FogWeatherTests.D.easeExponent(), Double.NaN);
		assertTrue(strict.fogGateShare() == 1.0 && nan.fogGateShare() == 0.5, "the gate share is not clamped: " + strict.fogGateShare());
	}

	/** D-071: a v1.1 state (effects without fogSpell, or no effects at all) loads with no spell; a spell round-trips. */
	@Test
	void v11StateLoadsWithNoFogSpell() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		HerobrineState state = new HerobrineState();
		state.reroll(7L, 8L);
		state.setEffects(new HerobrineState.Effects(true, 0.4F));
		CompoundTag encoded = (CompoundTag) HerobrineState.CODEC.encodeStart(ops, state).getOrThrow();
		CompoundTag effects = encoded.getCompoundOrEmpty("effects");
		assertTrue(!effects.contains("fogSpell") && effects.contains("duskFogLevel"), "a clear sky wrote a fogSpell: " + effects);

		CompoundTag legacy = encoded.copy();
		CompoundTag v11Effects = new CompoundTag();
		v11Effects.putBoolean("musicOff", true);
		v11Effects.putFloat("duskFogLevel", 0.4F);
		legacy.put("effects", v11Effects);
		HerobrineState old = HerobrineState.CODEC.parse(ops, legacy).getOrThrow();
		assertTrue(old.effects().fogSpell().isEmpty() && old.effects().musicOff() && old.effects().duskFogLevel() == 0.4F, "v1.1 effects " + old.effects());
		legacy.remove("effects");
		assertTrue(HerobrineState.CODEC.parse(ops, legacy).getOrThrow().effects().equals(HerobrineState.Effects.NONE), "no effects at all");

		FogSpell spell = new FogSpell(3 * FogWeatherTests.DAY + 11_500, 4 * FogWeatherTests.DAY + 5_500, 0.55F, true);
		state.setEffects(state.effects().withFogSpell(Optional.of(spell)));
		HerobrineState loaded = HerobrineState.CODEC.parse(ops, HerobrineState.CODEC.encodeStart(ops, state).getOrThrow()).getOrThrow();
		assertTrue(loaded.effects().equals(new HerobrineState.Effects(true, 0.4F, Optional.of(spell))), "spell round trip " + loaded.effects());
		assertTrue(ClientEffects.syncPayload(loaded.effects()).equals(new ClientEffects.Sync(true, 0.4F, Optional.of(spell))), "sync carries it");
	}

	@Test
	void fogSpellAmountEasesInAndOut() {
		FogSpell spell = new FogSpell(10_000L, 30_000L, 0.8F, false);
		assertTrue(spell.amount(9_999, FogWeatherTests.D) == 0.0 && spell.amount(10_000, FogWeatherTests.D) == 0.0 && spell.amount(30_000, FogWeatherTests.D) == 0.0 && spell.amount(40_000, FogWeatherTests.D) == 0.0,
				"fog outside the spell or at its edges");
		assertTrue(Math.abs(spell.amount(10_500, FogWeatherTests.D) - spell.level() * FogLimits.ease(0.2, 3.0)) < 1.0E-9, "the ease in is the dusk fog's ease");
		assertTrue(spell.amount(12_500, FogWeatherTests.D) == spell.level() && spell.amount(20_000, FogWeatherTests.D) == spell.level(), "not full in the middle");
		assertTrue(Math.abs(spell.amount(29_250, FogWeatherTests.D) - spell.level() * FogLimits.ease(0.5, 3.0)) < 1.0E-9, "the ease out");
		assertTrue(spell.activeAt(10_000) && spell.activeAt(29_999) && !spell.activeAt(30_000) && spell.endedBy(30_000) && !spell.endedBy(29_999),
				"activeAt / endedBy");
		assertTrue(Math.abs(spell.amount(10_500.5, 2500, 1500, 3.0) - spell.level() * FogLimits.ease(500.5 / 2500, 3.0)) < 1.0E-9, "partial ticks");
		for (FogSpell s : List.of(spell, new FogSpell(0L, 1_000L, 1.0F, true))) {
			double last = 0.0;
			double max = 0.0;
			for (long t = s.fromClock() - 10; t <= s.untilClock() + 10; t++) {
				double a = s.amount(t, FogWeatherTests.D);
				assertTrue(Math.abs(a - last) < 0.002, "a jump of " + Math.abs(a - last) + " at " + t + " in " + s);
				assertTrue(a >= 0.0 && a <= s.level(), "out of range at " + t);
				last = a;
				max = Math.max(max, a);
			}
			assertTrue(max > 0.0, "a spell gave no fog");
		}
		assertTrue(new FogSpell(0L, 1_000L, 1.0F, true).amount(500, FogWeatherTests.D) < 1.0, "a spell shorter than its ramp reached full");
		assertTrue(new FogSpell(0L, 1_000L, 0.5F, true).amount(1, 0, 0, 3.0) == 0.5, "a zero ramp is a step");
	}

	/** D-071's night rules: the first night clear, the third guaranteed, never two in a row in Alone or Traces, the 4-clear rule. */
	@Test
	void fogNightRollRules() {
		FogWeatherRules.History start = FogWeatherRules.History.START;
		int second = 0;
		RandomSource shared = RandomSource.create(77L); // one stream: first draws of consecutive LCG seeds are not spread out
		for (long seed = 0; seed < 2_000; seed++) {
			for (Stage stage : Stage.values()) {
				RandomSource random = RandomSource.create(seed);
				assertTrue(FogWeatherRules.night(random, 0, stage, start, FogWeatherTests.D).isEmpty(), "the first night was foggy (" + stage + ", " + seed + ")");
				assertTrue(FogWeatherRules.night(random, 2, stage, start.afterNight(false).afterNight(false), FogWeatherTests.D).isPresent(),
						"the third night was clear after two clear ones (" + stage + ")");
				assertTrue(stage.atLeast(Stage.PROXIMITY)
						|| FogWeatherRules.night(random, 2, stage, start.afterNight(false).afterNight(true), FogWeatherTests.D).isEmpty(), "two fog nights in a row in " + stage);
			}
			second += FogWeatherRules.night(shared, 1, Stage.ALONE, start.afterNight(false), FogWeatherTests.D).isPresent() ? 1 : 0;
		}
		assertTrue(second > 900 && second < 1_100, "the second night is foggy at 50%: " + second + " of 2000");
		assertTrue(FogWeatherRules.night(RandomSource.create(1), 9, Stage.PROXIMITY, new FogWeatherRules.History(9, 4, false, false), FogWeatherTests.D).isPresent(),
				"no fog after 4 clear nights");

		for (Stage stage : Stage.values()) {
			int fog = 0;
			int pairs = 0;
			int total = 0;
			for (long seed = 0; seed < 40; seed++) {
				List<Boolean> run = FogWeatherTests.nights(seed * 31 + stage.level(), stage, 250);
				int clearRun = 0;
				for (int i = 0; i < run.size(); i++) {
					boolean foggy = run.get(i);
					clearRun = foggy ? 0 : clearRun + 1;
					assertTrue(clearRun <= 4, "more than 4 clear nights in a row in " + stage + " (night " + i + ")");
					if (i > 0 && foggy && run.get(i - 1)) {
						pairs++;
					}
					fog += foggy ? 1 : 0;
					total++;
				}
				assertTrue(!run.get(0) && (run.get(1) || run.get(2)), "the first nights in " + stage + ": " + run.subList(0, 3));
			}
			assertTrue(stage.atLeast(Stage.PROXIMITY) ? pairs > 0 : pairs == 0, pairs + " pairs of fog nights in " + stage);
			double share = (double) fog / total;
			assertTrue(share >= FogWeatherTests.D.nightChance(stage) - 0.05 && share < 0.65, String.format(java.util.Locale.ROOT, "fog nights in %s: %.3f", stage, share));
		}
	}

	/** The spell a roll makes: D-071's times and levels, the morning carry share, the quiet share near 0.25 over 10 000 rolls. */
	@Test
	void fogSpellsCarryTheirTimesLevelsAndShares() {
		RandomSource random = RandomSource.create(42L);
		FogWeatherRules.History history = new FogWeatherRules.History(10, 4, false, false); // always foggy: 4 clear nights
		int carried = 0;
		int quiet = 0;
		int rolls = 10_000;
		for (int i = 0; i < rolls; i++) {
			Stage stage = Stage.values()[i % Stage.values().length];
			long day = 50 + i;
			FogSpell spell = FogWeatherRules.night(random, day, stage, history, FogWeatherTests.D).orElseThrow();
			boolean carry = spell.untilClock() == (day + 1) * FogWeatherTests.DAY + FogWeatherRules.MORNING_UNTIL;
			assertTrue(spell.fromClock() == day * FogWeatherTests.DAY + 11_500 && (carry || spell.untilClock() == day * FogWeatherTests.DAY + 23_500), "night times " + spell);
			assertTrue(spell.level() == (float) FogWeatherTests.D.nightLevel(stage), "night level " + spell.level() + " in " + stage);
			carried += carry ? 1 : 0;
			quiet += spell.quiet() ? 1 : 0;
		}
		double carryShare = (double) carried / rolls;
		double quietShare = (double) quiet / rolls;
		assertTrue(Math.abs(carryShare - 0.35) < 0.03, "morning carry share " + carryShare);
		assertTrue(Math.abs(quietShare - 0.25) < 0.03, "quiet share " + quietShare);

		float[] nightLevels = {0.45F, 0.55F, 0.65F, 0.72F, 0.8F};
		float[] dayLevels = {0.4F, 0.45F, 0.55F, 0.6F, 0.65F};
		double[] nightChances = {0.25, 0.33, 0.4, 0.45, 0.5};
		double[] dayChances = {0, 0.06, 0.1, 0.12, 0.12};
		for (Stage stage : Stage.values()) {
			int i = stage.level();
			assertTrue((float) FogWeatherTests.D.nightLevel(stage) == nightLevels[i] && (float) FogWeatherTests.D.dayLevel(stage) == dayLevels[i]
					&& FogWeatherTests.D.nightChance(stage) == nightChances[i] && FogWeatherTests.D.dayChance(stage) == dayChances[i], "D-071 numbers for " + stage);
		}
		assertTrue(FogWeatherTests.D.secondNightChance() == 0.5 && FogWeatherTests.D.clearNightsBeforeFog() == 4 && FogWeatherTests.D.morningCarryChance() == 0.35 && FogWeatherTests.D.quietShare() == 0.25
				&& FogWeatherTests.D.rampTicks() == 2500 && FogWeatherTests.D.fadeTicks() == 1500 && FogWeatherTests.D.easeExponent() == 3.0, "D-071 settings " + FogWeatherTests.D);
		// The roll times atmosphere's live weather and the director's dry runs share: tonight at 10000 (a fog day still at
		// full then), a fog day at 21500 of the day before (a fog night still at full then); a fade longer than the default
		// rolls each before the spell it follows thins.
		FogWeatherRules.Settings longFade = new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), FogWeatherTests.D.secondNightChance(), FogWeatherTests.D.clearNightsBeforeFog(),
				FogWeatherTests.D.morningCarryChance(), FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(), FogWeatherTests.D.quietShare(), FogWeatherTests.D.rampTicks(), 3000L,
				FogWeatherTests.D.easeExponent());
		FogWeatherRules.Settings endless = new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), FogWeatherTests.D.secondNightChance(), FogWeatherTests.D.clearNightsBeforeFog(),
				FogWeatherTests.D.morningCarryChance(), FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(), FogWeatherTests.D.quietShare(), FogWeatherTests.D.rampTicks(), 30_000L,
				FogWeatherTests.D.easeExponent());
		assertTrue(FogWeatherRules.NIGHT_ROLL == 10_000L && FogWeatherRules.DAY_ROLL == 21_500L && FogWeatherRules.nightRollTime(FogWeatherTests.D) == 10_000L
				&& FogWeatherRules.nightRollTime(longFade) == 8_500L, "roll times " + FogWeatherRules.nightRollTime(FogWeatherTests.D) + ", " + FogWeatherRules.nightRollTime(longFade));
		assertTrue(FogWeatherRules.dayRollTime(FogWeatherTests.D) == FogWeatherRules.NIGHT_UNTIL - FogWeatherTests.D.fadeTicks() - 500 && FogWeatherRules.dayRollTime(longFade) == 20_000L
				&& FogWeatherRules.dayRollTime(endless) == FogWeatherRules.NIGHT_FROM, "day roll times " + FogWeatherRules.dayRollTime(FogWeatherTests.D) + ", "
						+ FogWeatherRules.dayRollTime(longFade) + ", " + FogWeatherRules.dayRollTime(endless));
	}

	@Test
	void fogDayRollRules() {
		FogWeatherRules.History history = FogWeatherRules.History.START.afterNight(false).afterNight(false);
		RandomSource random = RandomSource.create(9L);
		int days = 0;
		int rolls = 20_000;
		for (int i = 0; i < rolls; i++) {
			long day = 10 + i;
			assertTrue(FogWeatherRules.day(random, day, Stage.ALONE, history, Optional.empty(), FogWeatherTests.D).isEmpty(), "a fog day in Alone");
			assertTrue(FogWeatherRules.day(random, day, Stage.PROXIMITY, history.afterDay(true), Optional.empty(), FogWeatherTests.D).isEmpty(), "two fog days in a row");
			FogSpell carry = new FogSpell(FogWeatherRules.nightFrom(day - 1), FogWeatherRules.nightUntil(day - 1, true), 0.6F, false);
			assertTrue(FogWeatherRules.covers(Optional.of(carry), day)
					&& FogWeatherRules.day(random, day, Stage.REMOVAL, history, Optional.of(carry), FogWeatherTests.D).isEmpty(), "a fog day over a morning carry-over");
			FogSpell plain = new FogSpell(FogWeatherRules.nightFrom(day - 1), FogWeatherRules.nightUntil(day - 1, false), 0.6F, false);
			assertTrue(!FogWeatherRules.covers(Optional.of(plain), day), "a plain fog night covers the next day");
			Optional<FogSpell> spell = FogWeatherRules.day(random, day, Stage.PROXIMITY, history, Optional.of(plain), FogWeatherTests.D);
			if (spell.isPresent()) {
				days++;
				assertTrue(spell.get().fromClock() == day * FogWeatherTests.DAY - 1000 && spell.get().untilClock() == day * FogWeatherTests.DAY + 11_500
						&& spell.get().level() == (float) FogWeatherTests.D.dayLevel(Stage.PROXIMITY), "fog day " + spell.get());
			}
		}
		double share = (double) days / rolls;
		assertTrue(Math.abs(share - 0.1) < 0.015, "fog days in Proximity: " + share);
	}

	/** One spell taking over from another goes on from exactly the fog there is, and a day handed to a night never thins after the roll. */
	@Test
	void handOverNeverPops() {
		long d = 7;
		FogSpell day = new FogSpell(FogWeatherRules.dayFrom(d), FogWeatherRules.dayUntil(d), 0.55F, true);
		FogSpell night = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, false), 0.72F, false);
		for (long now : new long[] {d * FogWeatherTests.DAY + 9_000, d * FogWeatherTests.DAY + 10_000, d * FogWeatherTests.DAY + 11_000, d * FogWeatherTests.DAY + 11_400}) {
			FogSpell joined = FogWeatherRules.handOver(Optional.of(day), night, now, FogWeatherTests.D);
			double before = day.amount(now, FogWeatherTests.D);
			assertTrue(Math.abs(joined.amount(now, FogWeatherTests.D) - before) < 2.0E-3, "a pop at " + now + ": " + before + " -> " + joined.amount(now, FogWeatherTests.D));
			assertTrue(joined.untilClock() == night.untilClock() && !joined.quiet() && joined.level() == 0.72F, "joined " + joined);
			double last = joined.amount(now, FogWeatherTests.D);
			for (long t = now; t < night.untilClock() - FogWeatherTests.D.fadeTicks(); t += 20) {
				double a = joined.amount(t, FogWeatherTests.D);
				assertTrue(a >= last - 1.0E-12 && a > 0.0, "the fog thinned at " + t + " after a roll at " + now);
				last = a;
			}
			assertTrue(joined.amount(night.untilClock() - FogWeatherTests.D.fadeTicks(), FogWeatherTests.D) == night.level(), "never reached the night's level");
		}
		// A fog night still fading when a fog day rolls (23000): no pop; a lighter next spell keeps the heavier fog there is.
		FogSpell prev = new FogSpell(FogWeatherRules.nightFrom(d - 1), FogWeatherRules.nightUntil(d - 1, false), 0.8F, false);
		FogSpell light = new FogSpell(FogWeatherRules.dayFrom(d), FogWeatherRules.dayUntil(d), 0.1F, true);
		long roll = FogWeatherRules.dayFrom(d);
		FogSpell joined = FogWeatherRules.handOver(Optional.of(prev), light, roll, FogWeatherTests.D);
		assertTrue(Math.abs(joined.amount(roll, FogWeatherTests.D) - prev.amount(roll, FogWeatherTests.D)) < 2.0E-3 && joined.level() >= 0.1F && joined.quiet(), "night to day " + joined);
		// Nothing left of the old one: the new one as it is.
		assertTrue(FogWeatherRules.handOver(Optional.empty(), night, d * FogWeatherTests.DAY + 11_000, FogWeatherTests.D) == night, "no current spell");
		assertTrue(FogWeatherRules.handOver(Optional.of(day), night, day.untilClock(), FogWeatherTests.D) == night, "an ended spell");
		assertTrue(Math.abs(FogLimits.ease(FogWeatherRules.inverseEase(0.37, 3.0), 3.0) - 0.37) < 1.0E-9, "inverse ease");
	}

	@Test
	void fogWeatherSettingsAreNormalized() {
		Mc.boot();
		FogWeatherRules.Settings messy = new FogWeatherRules.Settings(FogWeatherRules.perStage(0.2, Double.NaN), 7.0, 0, -1,
				FogWeatherRules.perStage(new float[] {0.5F, 0.6F, 0.7F, 0.8F, 0.9F, 1.0F}), null, List.of(), Double.NaN, -5L, -5L, Double.NaN);
		assertTrue(messy.nightChanceByStage().equals(List.of(0.2, 0.0, 0.0, 0.0, 0.0)), "short list " + messy.nightChanceByStage());
		assertTrue(messy.dayChanceByStage().size() == 5 && messy.dayChance(Stage.REMOVAL) == (double) 0.9F, "long list");
		assertTrue(messy.nightLevelByStage().equals(List.of(0.0, 0.0, 0.0, 0.0, 0.0)) && messy.dayLevel(Stage.TRACES) == 0.0, "null and empty");
		assertTrue(messy.secondNightChance() == 1.0 && messy.clearNightsBeforeFog() == 1 && messy.morningCarryChance() == 0.0
				&& messy.quietShare() == 0.0 && messy.rampTicks() == 0 && messy.fadeTicks() == 0 && messy.easeExponent() == 3.0, "clamps " + messy);
		assertTrue(new FogWeatherRules.Settings(FogWeatherTests.D.nightChanceByStage(), 0.5, 4, 0.35, FogWeatherTests.D.dayChanceByStage(), FogWeatherTests.D.nightLevelByStage(), FogWeatherTests.D.dayLevelByStage(),
				0.25, 2500, 1500, 3.0).equals(FogWeatherTests.D), "settings are compared by value");
		FogWeatherRules.History history = new FogWeatherRules.History(-3, -1, false, false).afterNight(false).afterNight(true).afterDay(true);
		assertTrue(history.equals(new FogWeatherRules.History(2, 0, true, true)), "history steps " + history);
		RegistryOps<Tag> ops = Mc.nbtOps();
		assertTrue(FogWeatherRules.History.CODEC.parse(ops, FogWeatherRules.History.CODEC.encodeStart(ops, history).getOrThrow()).getOrThrow()
				.equals(history) && FogWeatherRules.History.CODEC.parse(ops, new CompoundTag()).getOrThrow().equals(FogWeatherRules.History.START), "history codec");
	}
}
