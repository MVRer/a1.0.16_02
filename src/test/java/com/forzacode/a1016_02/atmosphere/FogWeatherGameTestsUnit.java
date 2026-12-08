package com.forzacode.a1016_02.atmosphere;

import static com.forzacode.a1016_02.atmosphere.FogWeatherGameTests.D;
import static com.forzacode.a1016_02.atmosphere.FogWeatherGameTests.DAY;
import static com.forzacode.a1016_02.atmosphere.FogWeatherGameTests.CHECK;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link FogWeatherGameTests} (no world needed). */
class FogWeatherGameTestsUnit {
	@Test
	void theDefaultsAreTheDecisionsNumbers() {
		Mc.mod();
		AtmosphereConfig fresh = new AtmosphereConfig();
		assertTrue(fresh.fogWeather().equals(D), "atmosphere's fog weather defaults are not D-071's: " + fresh.fogWeather());
		assertTrue(FogWeatherRules.settings().equals(AtmosphereConfig.get().fogWeather()), "core's rules do not use atmosphere's live config");
		assertTrue(FogWeather.nightRollTime(D) == 10_000L && FogWeather.dayRollUntil(5, D) == 5 * DAY + 10_000L
				&& FogWeather.nightRollUntil(5, D) == 5 * DAY + 22_000L, "tonight is not rolled at 10000, before a fog day thins");
		assertTrue(fresh.fogNightRgb() == 0x3b4048 && fresh.fogDayRgb() == 0xb9bec4 && fresh.fogNightColorLift == 0.6, "D-071's colors and lift");
		assertTrue(fresh.fogGateShare == 0.5 && fresh.fogWeather().fogGateShare() == FogWeatherRules.DEFAULT_GATE_SHARE, "the gate share");
		fresh.fogGateShare = 0.7;
		assertTrue(fresh.fogWeather().fogGateShare() == 0.7, "a changed gate share is not installed");
		fresh.fogGateShare = 0.5;
		assertTrue(AtmosphereConfig.rgb("3B4048", 0) == 0x3b4048 && AtmosphereConfig.rgb("#12345", 7) == 7 && AtmosphereConfig.rgb("#zzzzzz", 7) == 7
				&& AtmosphereConfig.rgb(null, 7) == 7, "color parsing");
		fresh.fogNightColor = "#ffffff";
		assertTrue(fresh.fogNightRgb() == 0xffffff, "a changed color is not read again");
	}

	/**
	 * The live schedule over 40 days (eight per stage) for 24 worlds, checked every second as the server does: tonight
	 * rolls at 10000, a fog day at 21500 of the day before (day 0 at once); core's rules hold (the first night clear,
	 * one of the first three foggy, never two fog nights in a row in Alone or Traces, never five clear in a row, no fog
	 * day in Alone, never two in a row, never over a morning carry-over); the fog is there exactly when the rolls say;
	 * and no check ever moves the fog amount (every new spell is joined to the one before).
	 */
	@Test
	void theLiveRollScheduleFollowsTheRules() {
		int fogNights = 0;
		int fogDays = 0;
		int carries = 0;
		for (long seed = 1; seed <= 24; seed++) {
			RandomSource random = RandomSource.create(seed);
			FogWeather.Memory memory = FogWeather.Memory.START;
			Optional<FogSpell> spell = Optional.empty();
			List<Optional<FogSpell>> nights = new ArrayList<>();
			List<Optional<FogSpell>> days = new ArrayList<>();
			List<Stage> dayStages = new ArrayList<>();
			for (long now = 0; now < DAYS * DAY; now += CHECK) {
				long day = Math.floorDiv(now, DAY);
				long time = Math.floorMod(now, DAY);
				FogWeather.Outcome out = FogWeather.step(memory, spell, now, stageOn(day), random, true, false, D);
				String where = String.format(Locale.ROOT, "(seed %d, day %d, time %d)", seed, day, time);
				assertTrue(Math.abs(fog(out.spell(), now) - fog(spell, now)) < HAND_OVER,
						"the fog popped " + fog(spell, now) + " -> " + fog(out.spell(), now) + " " + where + ": " + spell + " -> " + out.spell());
				if (out.memory().nightRolled() != memory.nightRolled()) {
					assertTrue(time == 10_000L && out.memory().nightRolled() == day && nights.size() == day, "tonight rolled " + where);
					nights.add(out.memory().nightRoll());
				}
				if (out.memory().dayRolled() != memory.dayRolled()) {
					long rolled = out.memory().dayRolled();
					assertTrue((now == 0 && rolled == 0 || time == FogWeatherRules.dayRollTime(D) && rolled == day + 1) && days.size() == rolled, "a day rolled " + where);
					days.add(out.memory().dayRoll());
					dayStages.add(stageOn(day));
				}
				memory = out.memory();
				spell = out.spell();
				// The fog is there exactly when the rolls say: in the night's middle, in the morning, at noon.
				if (time == 18_000L) {
					assertTrue(fog(spell, now) > 0.0 == nights.get((int) day).isPresent(), "fog in the night's middle " + where);
				} else if (time == 3_000L && day > 0) {
					boolean carried = nights.get((int) day - 1).filter(s -> s.untilClock() > day * DAY).isPresent();
					assertTrue(fog(spell, now) > 0.0 == (carried || days.get((int) day).isPresent()), "fog in the morning " + where);
				} else if (time == 6_000L) {
					assertTrue(fog(spell, now) > 0.0 == days.get((int) day).isPresent(), "fog at noon " + where);
				}
			}
			// Day 40's daylight is rolled at 21500 of the last day.
			assertTrue(nights.size() == DAYS && days.size() == DAYS + 1 && memory.history().nights() == DAYS,
					"not every night and day rolled once: " + nights.size() + " nights, " + days.size() + " days");
			assertTrue(nights.getFirst().isEmpty(), "the first night was foggy (seed " + seed + ")");
			assertTrue(nights.subList(0, 3).stream().anyMatch(Optional::isPresent), "none of the first three nights was foggy (seed " + seed + ")");
			int clearRun = 0;
			for (int n = 0; n < DAYS; n++) {
				boolean foggy = nights.get(n).isPresent();
				clearRun = foggy ? 0 : clearRun + 1;
				assertTrue(clearRun <= D.clearNightsBeforeFog(), "five clear nights in a row by night " + n + " (seed " + seed + ")");
				if (n > 0 && foggy && nights.get(n - 1).isPresent()) {
					assertTrue(stageOn(n).atLeast(Stage.PROXIMITY), "two fog nights in a row in " + stageOn(n) + " (seed " + seed + ", night " + n + ")");
				}
				fogNights += foggy ? 1 : 0;
				long morning = (n + 1) * DAY;
				carries += nights.get(n).filter(s -> s.untilClock() > morning).isPresent() ? 1 : 0;
			}
			for (int d = 0; d < DAYS; d++) {
				if (days.get(d).isEmpty()) {
					continue;
				}
				fogDays++;
				int day = d;
				assertTrue(dayStages.get(d) != Stage.ALONE, "a fog day in Alone (seed " + seed + ", day " + d + ")");
				assertTrue(d == 0 || days.get(d - 1).isEmpty(), "two fog days in a row (seed " + seed + ", day " + d + ")");
				assertTrue(d == 0 || nights.get(d - 1).filter(s -> s.untilClock() > day * DAY).isEmpty(), "a fog day over a carry-over (day " + d + ")");
			}
		}
		assertTrue(fogNights > 0 && fogDays > 0 && carries > 0, "no fog night, day or carry-over in 960 days: " + fogNights + " " + fogDays + " " + carries);
	}

	/** A fog day still at full when tonight's fog night rolls (10000) never thins on its way into the night. */
	@Test
	void aFogDayHandsOverToAFogNightWithoutThinning() {
		FogWeatherRules.Settings always = new FogWeatherRules.Settings(FogWeatherRules.perStage(1.0), 0.5, 4, 0.0, D.dayChanceByStage(), D.nightLevelByStage(),
				D.dayLevelByStage(), 0.0, D.rampTicks(), D.fadeTicks(), D.easeExponent());
		long d = 12;
		for (Stage stage : new Stage[] {Stage.TRACES, Stage.PROXIMITY, Stage.REMOVAL}) {
			FogSpell fogDay = new FogSpell(FogWeatherRules.dayFrom(d), FogWeatherRules.dayUntil(d), (float) always.dayLevel(stage), false);
			FogWeather.Memory memory = new FogWeather.Memory(new FogWeatherRules.History(9, 0, false, true), d - 1, d, Optional.empty(), Optional.of(fogDay));
			Optional<FogSpell> spell = Optional.of(fogDay);
			double last = fog(spell, d * DAY + 9_000);
			for (long now = d * DAY + 9_000; now <= d * DAY + 16_000; now += CHECK) {
				FogWeather.Outcome out = FogWeather.step(memory, spell, now, stage, RandomSource.create(now), true, false, always);
				boolean rolled = out.memory().nightRolled() != memory.nightRolled();
				memory = out.memory();
				spell = out.spell();
				double fog = fog(spell, now);
				// At the roll itself the joined ramp is placed on whole ticks: within HAND_OVER of the fog there was.
				assertTrue(rolled ? Math.abs(fog - last) < HAND_OVER : fog >= last - 1.0E-9,
						"the fog thinned at " + Math.floorMod(now, DAY) + " in " + stage + ": " + last + " -> " + fog);
				last = fog;
			}
			assertTrue(memory.nightRolled() == d && memory.nightRoll().isPresent(), "tonight did not roll foggy");
			assertTrue(Math.abs(last - always.nightLevel(stage)) < 1.0E-6 || last >= always.nightLevel(stage), "never reached the night's level: " + last);
		}
	}

	/**
	 * Nothing rolls while nobody takes part; the first one on mid-night gets tonight's roll then, easing in from that
	 * moment; a clock set back rolls the nights ahead of it again; a spell over, or far ahead of the clock, is dropped.
	 */
	@Test
	void lateRollsTheClockSetBackAndOldSpells() {
		FogWeatherRules.Settings always = new FogWeatherRules.Settings(FogWeatherRules.perStage(1.0), 1.0, 4, 0.0, D.dayChanceByStage(), D.nightLevelByStage(),
				D.dayLevelByStage(), 0.0, D.rampTicks(), D.fadeTicks(), D.easeExponent());
		FogWeather.Memory memory = new FogWeather.Memory(new FogWeatherRules.History(6, 0, false, false), 4, 5, Optional.empty(), Optional.empty());
		long night = 5;
		// Nobody on through tonight's roll time: nothing.
		for (long now = night * DAY + 9_000; now < night * DAY + 15_000; now += CHECK) {
			FogWeather.Outcome out = FogWeather.step(memory, Optional.empty(), now, Stage.PROXIMITY, RandomSource.create(1), false, false, always);
			assertTrue(out.memory().equals(memory) && out.spell().isEmpty(), "a roll with nobody on at " + now);
		}
		// Someone joins at 15000: tonight rolls now and eases in from now.
		long join = night * DAY + 15_000;
		FogWeather.Outcome late = FogWeather.step(memory, Optional.empty(), join, Stage.PROXIMITY, RandomSource.create(1), true, false, always);
		assertTrue(late.memory().nightRolled() == night && late.spell().isPresent() && late.spell().get().fromClock() == join
				&& late.spell().get().untilClock() == FogWeatherRules.nightUntil(night, false) && fog(late.spell(), join) == 0.0, "the late roll: " + late);
		// Past the window (22000) a night is no longer rolled: it waits for the next one.
		FogWeather.Outcome tooLate = FogWeather.step(memory, Optional.empty(), night * DAY + 22_000, Stage.PROXIMITY, RandomSource.create(1), true, false, always);
		assertTrue(tooLate.memory().nightRolled() == 4, "a night rolled after its window");
		// The clock set back two days: those nights and days roll again when they come; the spell now far ahead is dropped.
		// Night 5's roll is undone (the history before it is back); what was rolled before it goes on counting.
		FogWeather.Memory ahead = late.memory();
		long back = 3 * DAY + 2_000;
		FogWeather.Outcome reset = FogWeather.step(ahead, late.spell(), back, Stage.PROXIMITY, RandomSource.create(2), false, false, always);
		assertTrue(reset.memory().nightRolled() == 1 && reset.memory().dayRolled() == 2 && reset.spell().isEmpty()
				&& reset.memory().history().equals(memory.history()) && reset.memory().undoNight().isEmpty(), "a clock set back: " + reset);
		FogWeather.Outcome again = FogWeather.step(reset.memory(), reset.spell(), 3 * DAY + 10_000, Stage.PROXIMITY, RandomSource.create(2), true, false,
				always);
		assertTrue(again.memory().nightRolled() == 3 && again.spell().isPresent(), "night 3 did not roll again after the clock went back");
		// An ended spell is dropped (it gives no fog).
		FogSpell over = new FogSpell(0, 10_000, 0.5F, false);
		assertTrue(FogWeather.step(FogWeather.Memory.START, Optional.of(over), 10_000, Stage.ALONE, RandomSource.create(3), false, false, D).spell().isEmpty(),
				"an ended spell was kept");
	}

	/**
	 * R2#3: a clock set back past a roll undoes it, and the re-roll replaces it. Night 1 rolls foggy at 34000 while a fog
	 * day still gives fog (joined to it); the clock goes back to 33000 (before the roll, inside the fog day): the history
	 * and the fog day are back exactly as before the roll. The night rolls again at 34000 under settings that make it
	 * clear: no fog of the first roll is left (the fog day fades out at 11500 as it would have), and the night counts in
	 * the history once. Set back the same way after the next day's roll too, both rolls are undone, the later first. A
	 * foggy re-roll is joined to the fog day without a pop.
	 */
	@Test
	void aRerollReplacesTheRollTheClockWentBackPast() {
		FogWeatherRules.Settings always = new FogWeatherRules.Settings(FogWeatherRules.perStage(1.0), 1.0, 4, 0.0, FogWeatherRules.perStage(1.0),
				D.nightLevelByStage(), D.dayLevelByStage(), 0.0, D.rampTicks(), D.fadeTicks(), D.easeExponent());
		FogWeatherRules.Settings never = new FogWeatherRules.Settings(FogWeatherRules.perStage(0.0), 0.0, 4, 0.0, FogWeatherRules.perStage(0.0),
				D.nightLevelByStage(), D.dayLevelByStage(), 0.0, D.rampTicks(), D.fadeTicks(), D.easeExponent());
		Stage stage = Stage.PROXIMITY;
		FogWeatherRules.History before = new FogWeatherRules.History(5, 0, false, false);
		FogSpell fogDay = new FogSpell(FogWeatherRules.dayFrom(1), FogWeatherRules.dayUntil(1), (float) always.dayLevel(stage), false, always);
		FogWeather.Memory memory = new FogWeather.Memory(before, 0, 1, Optional.empty(), Optional.of(fogDay));
		Optional<FogSpell> spell = Optional.of(fogDay);
		// Up to just after tonight's roll: foggy, joined to the fog day.
		for (long now = DAY + 9_000; now <= DAY + 10_500; now += CHECK) {
			FogWeather.Outcome out = FogWeather.step(memory, spell, now, stage, RandomSource.create(now), true, false, always);
			memory = out.memory();
			spell = out.spell();
		}
		assertTrue(memory.nightRolled() == 1 && memory.nightRoll().isPresent() && memory.history().equals(before.afterNight(true))
				&& memory.undoNight().isPresent() && !spell.equals(Optional.of(fogDay)), "night 1 did not roll foggy: " + memory);
		// Back to 33000: the roll is undone.
		long back = DAY + 9_000;
		FogWeather.Outcome undone = FogWeather.step(memory, spell, back, stage, RandomSource.create(1), true, false, never);
		assertTrue(undone.memory().nightRolled() == 0 && undone.memory().history().equals(before) && undone.spell().equals(Optional.of(fogDay))
				&& undone.memory().undoNight().isEmpty() && undone.memory().dayRolled() == 1, "the roll was not undone: " + undone);
		// The clear re-roll at 34000: the fog day fades as it would have, no fog night, the night counted once.
		memory = undone.memory();
		spell = undone.spell();
		double nightFog = -1;
		for (long now = back + CHECK; now <= DAY + 18_000; now += CHECK) {
			FogWeather.Outcome out = FogWeather.step(memory, spell, now, stage, RandomSource.create(now), true, false, never);
			memory = out.memory();
			spell = out.spell();
			assertTrue(fog(spell, now) == fog(Optional.of(fogDay), now), "the fog is not the fog day's at " + now);
			nightFog = fog(spell, now);
		}
		assertTrue(memory.nightRolled() == 1 && memory.nightRoll().isEmpty() && nightFog == 0.0 && memory.history().equals(before.afterNight(false)),
				"the clear re-roll: " + memory + ", fog " + nightFog);

		// Both rolls undone: night 1 (foggy), then day 2 at 21500 (foggy, joined), then back to 30000.
		memory = new FogWeather.Memory(before, 0, 1, Optional.empty(), Optional.of(fogDay));
		spell = Optional.of(fogDay);
		for (long now = DAY + 9_000; now <= DAY + 22_000; now += CHECK) {
			FogWeather.Outcome out = FogWeather.step(memory, spell, now, stage, RandomSource.create(now), true, false, always);
			memory = out.memory();
			spell = out.spell();
		}
		assertTrue(memory.dayRolled() == 2 && memory.undoDay().isPresent() && memory.undoNight().isPresent()
				&& memory.history().equals(before.afterNight(true).afterDay(true)), "night 1 and day 2 did not both roll: " + memory);
		FogWeather.Outcome both = FogWeather.step(memory, spell, DAY + 6_000, stage, RandomSource.create(2), true, false, never);
		assertTrue(both.memory().history().equals(before) && both.memory().nightRolled() == 0 && both.memory().dayRolled() == 1
				&& both.memory().dayRoll().equals(Optional.of(fogDay)) && both.spell().equals(Optional.of(fogDay)), "both rolls were not undone: " + both);
		// Only the day's undone (back to 21000, after night 1's roll): the history keeps the night.
		FogWeather.Outcome dayOnly = FogWeather.step(memory, spell, DAY + 21_000, stage, RandomSource.create(3), false, false, always);
		assertTrue(dayOnly.memory().history().equals(before.afterNight(true)) && dayOnly.memory().nightRolled() == 1
				&& dayOnly.memory().dayRolled() == 1 && dayOnly.memory().undoNight().isPresent() && dayOnly.memory().undoDay().isEmpty(),
				"the day roll alone was not undone: " + dayOnly);

		// A foggy re-roll after the undo is joined to the fog day there is: no pop.
		FogWeather.Outcome again = FogWeather.step(undone.memory(), undone.spell(), DAY + 10_000, stage, RandomSource.create(4), true, false, always);
		assertTrue(again.memory().history().equals(before.afterNight(true)) && Math.abs(fog(again.spell(), DAY + 10_000)
				- fog(Optional.of(fogDay), DAY + 10_000)) < HAND_OVER, "the foggy re-roll: " + again);
	}

	/** A spell keeps its own ease through a late roll, a fade out and a command, whatever the settings now. */
	@Test
	void spellsKeepTheirOwnEase() {
		FogWeatherRules.Settings slow = new FogWeatherRules.Settings(FogWeatherRules.perStage(1.0), 1.0, 4, 0.0, D.dayChanceByStage(), D.nightLevelByStage(),
				D.dayLevelByStage(), 0.0, 5_000L, 3_000L, 2.0);
		long night = 6;
		// A late roll under the slow settings eases in from now with their ease.
		FogWeather.Outcome late = FogWeather.step(new FogWeather.Memory(new FogWeatherRules.History(6, 0, false, false), 5, 6, Optional.empty(),
				Optional.empty()), Optional.empty(), night * DAY + 14_000, Stage.PROXIMITY, RandomSource.create(5), true, false, slow);
		FogSpell rolled = late.spell().orElseThrow();
		assertTrue(rolled.fromClock() == night * DAY + 14_000 && rolled.rampTicks() == 5_000L && rolled.fadeTicks() == 3_000L
				&& rolled.exponent() == 2.0, "the late roll's ease: " + rolled);
		// Faded out under the default settings: the spell's own fade, from exactly where it is.
		long now = night * DAY + 17_000;
		FogSpell faded = FogWeather.fadeOut(Optional.of(rolled), now, D).orElseThrow();
		assertTrue(faded.untilClock() == now + 3_000L && faded.fadeTicks() == 3_000L && faded.exponent() == 2.0
				&& Math.abs(faded.amount(now) - rolled.amount(now)) < 1.0E-6, "the fade out's ease: " + faded);
		// Commands take the settings they are given.
		for (FogWeather.Kind kind : FogWeather.Kind.values()) {
			FogSpell command = FogWeather.commandSpell(kind, night * DAY + 1_000, Stage.TRACES, false, slow);
			assertTrue(command.rampTicks() == 5_000L && command.fadeTicks() == 3_000L && command.exponent() == 2.0, kind + ": " + command);
		}
		// A short spell still easing in when the fog must go is not "easing out" yet: it fades from where it is, never growing.
		FogSpell shortOne = new FogSpell(now - 100, now + 1_400, 0.6F, false, D);
		FogSpell gone = FogWeather.fadeOut(Optional.of(shortOne), now, D).orElseThrow();
		double last = gone.amount(now);
		assertTrue(!gone.equals(shortOne) && Math.abs(last - shortOne.amount(now)) < 1.0E-6, "the short spell's fade: " + gone);
		for (long t = now; t <= gone.untilClock(); t += CHECK) {
			assertTrue(gone.amount(t) <= last + 1.0E-12, "the fog grew while easing out at " + t);
			last = gone.amount(t);
		}
	}

	/** The commands' spells: from now to the end of the night, the morning or the day now or next, at the stage's level, joined without a pop. */
	@Test
	void commandSpellsRunToTheEndOfTheirPart() {
		long d = 9;
		FogSpell night = FogWeather.commandSpell(FogWeather.Kind.NIGHT, d * DAY + 14_000, Stage.TRACES, false, D);
		assertTrue(night.fromClock() == d * DAY + 14_000 && night.untilClock() == FogWeatherRules.nightUntil(d, false) && night.level() == 0.55F
				&& !night.quiet(), "night " + night);
		FogSpell morning = FogWeather.commandSpell(FogWeather.Kind.MORNING, d * DAY + 1_000, Stage.ALONE, true, D);
		assertTrue(morning.untilClock() == d * DAY + FogWeatherRules.MORNING_UNTIL && morning.level() == 0.45F && morning.quiet(), "morning " + morning);
		FogSpell evening = FogWeather.commandSpell(FogWeather.Kind.MORNING, d * DAY + 15_000, Stage.ALONE, false, D);
		assertTrue(evening.untilClock() == (d + 1) * DAY + FogWeatherRules.MORNING_UNTIL, "a morning asked for at night is the next one");
		FogSpell day = FogWeather.commandSpell(FogWeather.Kind.DAY, d * DAY + 2_000, Stage.REMOVAL, false, D);
		assertTrue(day.untilClock() == FogWeatherRules.dayUntil(d) && day.level() == 0.65F, "day " + day);
		FogSpell nextDay = FogWeather.commandSpell(FogWeather.Kind.DAY, d * DAY + 10_500, Stage.REMOVAL, false, D);
		assertTrue(nextDay.untilClock() == FogWeatherRules.dayUntil(d + 1), "a day asked for in its fade is the next one");
		// Joined to a spell giving fog: no pop.
		long now = d * DAY + 18_000;
		FogSpell current = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, false), 0.8F, false);
		FogSpell joined = FogWeatherRules.handOver(Optional.of(current), FogWeather.commandSpell(FogWeather.Kind.DAY, now, Stage.TRACES, true, D), now, D);
		assertTrue(Math.abs(joined.amount(now, D) - current.amount(now, D)) < HAND_OVER, "the command popped the fog");
	}

	/** Old saves: an atmosphere.dat from v1.1 (no fog weather) loads at the start; the memory round-trips. */
	@Test
	void fogWeatherMemoryLoadsAndSaves() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		CompoundTag v11 = new CompoundTag();
		v11.putBoolean("musicOffDone", true);
		v11.putInt("duskStage", 1);
		AtmosphereData old = AtmosphereData.CODEC.parse(ops, v11).getOrThrow();
		assertTrue(old.fogWeather().equals(FogWeather.Memory.START) && old.musicOffDone() && old.duskStage() == 1, "a v1.1 file: " + old.fogWeather());
		FogWeather.Memory memory = new FogWeather.Memory(new FogWeatherRules.History(7, 2, false, true), 6, 7,
				Optional.empty(), Optional.of(new FogSpell(6 * DAY + 23_000, 7 * DAY + 11_500, 0.45F, true)));
		old.setFogWeather(memory);
		Tag saved = AtmosphereData.CODEC.encodeStart(ops, old).getOrThrow();
		assertTrue(AtmosphereData.CODEC.parse(ops, saved).getOrThrow().fogWeather().equals(memory), "the memory did not round-trip: " + saved);
		// With what the last two rolls changed (R2#3), the spells keeping their own ease.
		FogSpell slow = new FogSpell(7 * DAY + 11_500, 8 * DAY + 5_500, 0.72F, false, 4_000L, 2_000L, 2.5);
		FogWeather.Memory undoable = new FogWeather.Memory(new FogWeatherRules.History(8, 0, true, true), 7, 7, Optional.of(slow), Optional.empty(),
				Optional.of(new FogWeather.Undo(7 * DAY + 10_000, new FogWeatherRules.History(7, 2, false, true), 6, Optional.empty(),
						Optional.of(new FogSpell(6 * DAY + 23_000, 7 * DAY + 11_500, 0.45F, true)))),
				Optional.of(new FogWeather.Undo(6 * DAY + 21_500, new FogWeatherRules.History(7, 2, false, false), FogWeather.NEVER, Optional.empty(),
						Optional.empty())));
		old.setFogWeather(undoable);
		Tag withUndo = AtmosphereData.CODEC.encodeStart(ops, old).getOrThrow();
		assertTrue(AtmosphereData.CODEC.parse(ops, withUndo).getOrThrow().fogWeather().equals(undoable), "the undo did not round-trip: " + withUndo);
	}

	/**
	 * D-075: a v1.1 atmosphere section (every field it had, no version) upgrades to version 1: values still at their old
	 * default take the new one (cave sound radius 48 to 24, fog drift fade 100 to 160), values changed by hand stay, the
	 * new fog weather fields get their defaults; a version 1 section is not stepped again; fresh defaults stay as they
	 * are; the live section is at the current version.
	 */
	@Test
	void aV11AtmosphereSectionUpgrades() {
		Mc.mod();
		AtmosphereConfig d = new AtmosphereConfig();
		Gson gson = new Gson();
		AtmosphereConfig v11 = new AtmosphereConfig();
		v11.caveSoundAloneRadius = 48;
		v11.fogDriftFadeTicks = 100;
		JsonObject tree = gson.toJsonTree(v11).getAsJsonObject();
		for (String added : List.of("version", "rockSoundAloneRadius", "rockSoundMinDistance", "rockSoundMaxDistance", "rockSoundMaxAbove",
				"rockSoundMaxBelow", "rockSoundVolume", "rockSoundPitchMin", "rockSoundPitchMax", "rockSoundHitShare", "fogNightChanceByStage",
				"fogSecondNightChance", "fogClearNightsBeforeFog", "fogMorningCarryChance", "fogDayChanceByStage", "fogNightLevelByStage",
				"fogDayLevelByStage", "fogSpellQuietShare", "fogSpellRampTicks", "fogSpellFadeTicks", "fogGateShare", "fogSpellHazeFullAmount",
				"fogNightColor", "fogNightColorLift", "fogDayColor")) {
			assertTrue(tree.remove(added) != null, "not a field: " + added);
		}
		JsonObject sections = new JsonObject();
		sections.add("atmosphere", tree);
		AtmosphereConfig upgraded = ModConfig.readSection(sections, "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		assertTrue(upgraded.version == AtmosphereConfig.VERSION && upgraded.caveSoundAloneRadius == 24 && upgraded.fogDriftFadeTicks == 160,
				"old defaults did not move: " + upgraded.caveSoundAloneRadius + " " + upgraded.fogDriftFadeTicks);
		assertTrue(upgraded.fogWeather().equals(d.fogWeather()) && upgraded.fogNightRgb() == 0x3b4048 && upgraded.rockSoundAloneRadius == 24
				&& upgraded.fogSpellHazeFullAmount == d.fogSpellHazeFullAmount, "the new fields are not at their defaults");

		// Changed by hand: kept, whichever of the two it is; the other one still moves.
		tree.addProperty("caveSoundAloneRadius", 40);
		tree.addProperty("duskMinFogBlocks", 30.0);
		AtmosphereConfig handRadius = ModConfig.readSection(sections, "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		assertTrue(handRadius.caveSoundAloneRadius == 40 && handRadius.fogDriftFadeTicks == 160 && handRadius.duskMinFogBlocks == 30.0,
				"a hand-changed radius: " + handRadius.caveSoundAloneRadius + " " + handRadius.fogDriftFadeTicks);
		tree.addProperty("caveSoundAloneRadius", 48);
		tree.addProperty("fogDriftFadeTicks", 120);
		AtmosphereConfig handFade = ModConfig.readSection(sections, "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		assertTrue(handFade.caveSoundAloneRadius == 24 && handFade.fogDriftFadeTicks == 120, "a hand-changed fade: " + handFade.fogDriftFadeTicks);

		JsonObject current = JsonParser.parseString("{\"atmosphere\": {\"version\": 1, \"caveSoundAloneRadius\": 48, \"fogDriftFadeTicks\": 100}}").getAsJsonObject();
		AtmosphereConfig kept = ModConfig.readSection(current, "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		assertTrue(kept.caveSoundAloneRadius == 48 && kept.fogDriftFadeTicks == 100, "a version 1 section was stepped again");

		AtmosphereConfig fresh = ModConfig.readSection(new JsonObject(), "atmosphere", AtmosphereConfig.class, AtmosphereConfig::new);
		assertTrue(fresh.version == AtmosphereConfig.VERSION && fresh.caveSoundAloneRadius == d.caveSoundAloneRadius
				&& fresh.fogDriftFadeTicks == d.fogDriftFadeTicks && fresh.fogWeather().equals(d.fogWeather()), "fresh defaults changed by the upgrade");
		assertTrue(AtmosphereConfig.get().version == AtmosphereConfig.VERSION, "the live section is not at the current version");
	}

	private static final int DAYS = 40;
	/** The most a hand-over may move the fog amount at its moment (whole-tick rounding of the joined ramp). */
	private static final double HAND_OVER = 2.0E-3;

	/** Eight days a stage: Alone, Traces, Proximity, Telling, Removal. */
	private static Stage stageOn(long day) {
		return Stage.values()[(int) Math.min(Stage.values().length - 1, Math.max(0, day) / 8)];
	}

	private static double fog(Optional<FogSpell> spell, long clock) {
		return FogLimits.spellAmount(spell, clock, D);
	}
}
