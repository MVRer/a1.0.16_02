package com.forzacode.a1016_02.atmosphere.card;

import static com.forzacode.a1016_02.atmosphere.card.SelfCreatedAtmosphereNightTests.DAY;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.atmosphere.AtmosphereData;
import com.forzacode.a1016_02.atmosphere.Curves;
import com.forzacode.a1016_02.atmosphere.WeatherFog;
import com.forzacode.a1016_02.atmosphere.client.ShaderPacks;
import com.forzacode.a1016_02.atmosphere.sc.EmptyNight;
import com.forzacode.a1016_02.atmosphere.sc.EmptyNightPayload;
import com.forzacode.a1016_02.atmosphere.sc.Sc04Config;
import com.forzacode.a1016_02.atmosphere.sc.Sc05Config;
import com.forzacode.a1016_02.atmosphere.sc.Sc06Config;
import com.forzacode.a1016_02.atmosphere.sc.Sc07Config;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.ClientEffects;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogPlace;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedAtmosphereNightTests} (no world needed). */
class SelfCreatedAtmosphereNightTestsUnit {
	/** The four cards are the table's (tier, stage, tags, habits, fake), and every section is version 1 with the doc's numbers. */
	@Test
	void theLayersAtmosphereCardsAndSectionsAreTheDocs() {
		Mc.mod();
		card("sc_05", Tier.MINOR, Stage.TRACES, Set.of(CardTag.SOUND, CardTag.PERSONAL), Set.of(Habit.VISITOR, Habit.WATCHER), true);
		card("sc_05b", Tier.AMBIENT, Stage.TRACES, Set.of(CardTag.MOB), Set.of(Habit.WATCHER, Habit.VISITOR), true);
		card("sc_06", Tier.AMBIENT, Stage.ALONE, Set.of(CardTag.SOUND, CardTag.PERSONAL), Set.of(Habit.WATCHER), true);
		card("sc_07", Tier.MINOR, Stage.PROXIMITY, Set.of(CardTag.MOB), Set.of(Habit.COLLECTOR, Habit.STRIPPER), false);

		Sc04Config c4 = new Sc04Config();
		assertTrue(java.util.Arrays.equals(c4.chanceByStage, new double[] {0, 0.2, 0.25, 0.25, 0.15}) && c4.minNightsApart == 6 && c4.maxPerWorld == 5
				&& c4.brightPhasesOnly && c4.spawnRadius == 96 && c4.quietRadius == 48 && c4.quietAnimals && c4.noPhantoms, "sc04's numbers");
		Sc05Config c5 = new Sc05Config();
		assertTrue(c5.awayDistance == 48 && c5.awayMinutes == 10 && c5.armMinutes == 60 && c5.houseRadius == 6 && c5.minCoveredCells == 4
				&& c5.minDistance == 6 && c5.maxDistance == 16 && c5.stepsMin == 3 && c5.stepsMax == 5 && c5.stepTicks == 8 && c5.stepVolume == 1.6
				&& c5.closeDelayMin == 15 && c5.closeDelayMax == 30 && c5.closeVolume == 1.6 && c5.approachDistance == 32 && c5.mobRadius == 24
				&& c5.minMobs == 3 && c5.holdSecondsMax == 12 && c5.lookSeconds == 2, "sc05's numbers");
		Sc06Config c6 = new Sc06Config();
		assertTrue(c6.walkSecondsBeforeStart == 3 && c6.behindMin == 6 && c6.behindMax == 9 && c6.lagTicksMin == 4 && c6.lagTicksMax == 6
				&& c6.stepsMin == 6 && c6.stepsMax == 14 && c6.stepVolume == 1.2 && c6.lookBackDegrees == 70, "sc06's numbers");
		Sc07Config c7 = new Sc07Config();
		assertTrue(c7.baseRadius == 64 && c7.nobodyWithin == 16 && c7.awayDistance == 48 && c7.maxPerWorld == 3 && c7.minDaysApart == 3, "sc07's numbers");
		// Every sound is heard at the far end of its band and stays inside the alone radius (48).
		assertTrue(c5.stepVolume * 16 > c5.maxDistance + c5.houseRadius && c5.stepVolume * 16 < 48 && c5.closeVolume * 16 < 48
				&& c6.stepVolume * 16 > c6.behindMax && c6.stepVolume * 16 < 48, "a sound falls short of its band or past the alone radius");

		// Version 2: an old file's section (version 0, a value changed by hand under its old key) is stamped 2 and keeps the value.
		JsonObject sections = JsonParser.parseString("{\"sc04\": {\"maxPerWorld\": 2}, \"sc05\": {\"stepVolume\": 1.2}, \"sc06\": {\"behindMax\": 8},"
				+ " \"sc07\": {\"minDaysApart\": 5}}").getAsJsonObject();
		Sc04Config r4 = ModConfig.readSection(sections, Sc04Config.SECTION, Sc04Config.class, Sc04Config::new);
		Sc05Config r5 = ModConfig.readSection(sections, Sc05Config.SECTION, Sc05Config.class, Sc05Config::new);
		Sc06Config r6 = ModConfig.readSection(sections, Sc06Config.SECTION, Sc06Config.class, Sc06Config::new);
		Sc07Config r7 = ModConfig.readSection(sections, Sc07Config.SECTION, Sc07Config.class, Sc07Config::new);
		assertTrue(r4.version == 2 && r4.maxPerWorld == 2 && r5.version == 2 && r5.stepVolume == 1.2 && r6.version == 2 && r6.behindMax == 8
				&& r7.version == 2 && r7.minDaysApart == 5, "a section's upgrade lost a value or its version");
		assertTrue(!r4.upgrade() && Sc04Config.get().version == 2 && Sc05Config.get().version == 2 && Sc06Config.get().version == 2
				&& Sc07Config.get().version == 2, "the live sections are not version 2");
	}

	/** The roll: never in Alone, never over a fog spell, bright phases only, spaced six nights, five a world, once a night, the stage's chance. */
	@Test
	void theNightRollsOnlyOnABrightClearNightFromTracesSpacedAndCapped() {
		Sc04Config cfg = new Sc04Config();
		EmptyNight.Memory start = EmptyNight.Memory.START;
		assertTrue(EmptyNight.refusal(start, 8, Stage.ALONE, MoonPhase.FULL_MOON, false, cfg).isPresent(), "Alone");
		assertTrue(EmptyNight.refusal(start, 8, Stage.TRACES, MoonPhase.FULL_MOON, true, cfg).isPresent(), "a fog night");
		for (MoonPhase phase : MoonPhase.values()) {
			boolean bright = phase == MoonPhase.FULL_MOON || phase == MoonPhase.WANING_GIBBOUS || phase == MoonPhase.WAXING_GIBBOUS;
			assertTrue(EmptyNight.refusal(start, 8, Stage.TRACES, phase, false, cfg).isEmpty() == bright, "the phase rule for " + phase);
		}
		cfg.brightPhasesOnly = false;
		assertTrue(EmptyNight.refusal(start, 8, Stage.TRACES, MoonPhase.NEW_MOON, false, cfg).isEmpty(), "brightPhasesOnly false keeps a dark night");
		cfg.brightPhasesOnly = true;
		EmptyNight.Memory last = new EmptyNight.Memory(10, 10, 1, EmptyNight.NEVER, Optional.empty());
		assertTrue(EmptyNight.refusal(last, 15, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg).isPresent()
				&& EmptyNight.refusal(last, 16, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg).isEmpty(), "six nights apart");
		EmptyNight.Memory full = new EmptyNight.Memory(40, 30, 5, EmptyNight.NEVER, Optional.empty());
		assertTrue(EmptyNight.refusal(full, 48, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg).isPresent(), "five a world");
		assertTrue(cfg.chance(Stage.ALONE) == 0 && cfg.chance(Stage.TRACES) == 0.2 && cfg.chance(Stage.PROXIMITY) == 0.25
				&& cfg.chance(Stage.TELLING) == 0.25 && cfg.chance(Stage.REMOVAL) == 0.15, "the stage's chance");

		// Certain: the chance at 1 rolls it, at 0 never; a roll is kept with what it changed, and runs once a night.
		cfg.chanceByStage = new double[] {1, 1, 1, 1, 1};
		EmptyNight.Memory rolled = EmptyNight.roll(start, 8 * DAY + 10_000, 8, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg, RandomSource.create(1));
		assertTrue(rolled.night() == 8 && rolled.last() == 8 && rolled.count() == 1 && rolled.rolled() == 8 && rolled.undo().isPresent()
				&& rolled.undo().get().at() == 8 * DAY + 10_000, "a certain roll: " + rolled);
		assertTrue(EmptyNight.roll(rolled, 8 * DAY + 10_500, 8, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg, RandomSource.create(2)) == rolled,
				"night 8 rolled twice");
		cfg.chanceByStage = new double[] {0, 0, 0, 0, 0};
		EmptyNight.Memory clear = EmptyNight.roll(start, 8 * DAY + 10_000, 8, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg, RandomSource.create(1));
		assertTrue(clear.night() == EmptyNight.NEVER && clear.rolled() == 8 && clear.count() == 0, "a roll at no chance made one: " + clear);
		// The roll's time: from fog weather's night roll until the moon rises (11000), and only then.
		assertTrue(EmptyNight.rollTime(8 * DAY + 10_000, 8, 10_000) && EmptyNight.rollTime(8 * DAY + 10_999, 8, 10_000)
				&& !EmptyNight.rollTime(8 * DAY + 11_000, 8, 10_000) && !EmptyNight.rollTime(8 * DAY + 9_999, 8, 10_000), "the roll's time");
	}

	/** The memory reads back; a file from before (no key) or with a bad value loads with none; START is not written; the payload. */
	@Test
	void theNightsMemoryAndPayloadReadBackAndOldFilesLoad() {
		EmptyNight.Memory memory = new EmptyNight.Memory(10, 10, 2, 10, Optional.of(new EmptyNight.Undo(10 * DAY + 10_000, 9, 3, 1, EmptyNight.NEVER)));
		Tag tag = EmptyNight.Memory.CODEC.encodeStart(NbtOps.INSTANCE, memory).getOrThrow();
		assertTrue(EmptyNight.Memory.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(memory), "the memory did not read back");

		AtmosphereData fresh = new AtmosphereData();
		CompoundTag written = (CompoundTag) AtmosphereData.CODEC.encodeStart(NbtOps.INSTANCE, fresh).getOrThrow();
		assertTrue(!written.contains("sc04") && !written.contains("sc07"), "START was written: " + written);
		AtmosphereData old = AtmosphereData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();
		assertTrue(old.emptyNight().equals(EmptyNight.Memory.START) && old.sc07().equals(AtmosphereData.Sc07.START), "an old file did not load with none");
		CompoundTag bad = written.copy();
		bad.putBoolean("musicOffDone", true);
		bad.putString("sc04", "not a memory");
		bad.putString("sc07", "nor this");
		AtmosphereData lenient = AtmosphereData.CODEC.parse(NbtOps.INSTANCE, bad).getOrThrow();
		assertTrue(lenient.musicOffDone() && lenient.emptyNight().equals(EmptyNight.Memory.START), "a bad value stopped the file");
		fresh.setEmptyNight(memory);
		fresh.recordSc07(12);
		CompoundTag full = (CompoundTag) AtmosphereData.CODEC.encodeStart(NbtOps.INSTANCE, fresh).getOrThrow();
		AtmosphereData back = AtmosphereData.CODEC.parse(NbtOps.INSTANCE, full).getOrThrow();
		assertTrue(back.emptyNight().equals(memory) && back.sc07().count() == 1 && back.sc07().lastDay() == 12, "the layer's memory did not read back");

		EmptyNightPayload payload = new EmptyNightPayload(Optional.of(EmptyNight.sky(10)));
		assertTrue(SelfCreatedAtmosphereNightTests.roundTrip(EmptyNightPayload.CODEC, payload).equals(payload)
				&& SelfCreatedAtmosphereNightTests.roundTrip(EmptyNightPayload.CODEC, new EmptyNightPayload(Optional.empty())).window().isEmpty(), "the payload");
		assertTrue(EmptyNightPayload.TYPE.id().toString().equals("a1016_02:atmosphere/sc04"), "the payload's id");
	}

	/** The world's caps: three a world, three in-game days apart. */
	@Test
	void theNameIsGoneKeepsTheWorldsCapsAndSpacing() {
		Sc07Config cfg = new Sc07Config();
		assertTrue(NameGoneCard.caps(AtmosphereData.Sc07.START, 0, cfg).isEmpty(), "a world without one");
		assertTrue(NameGoneCard.caps(new AtmosphereData.Sc07(3, 0), 40, cfg).isPresent(), "a fourth");
		assertTrue(NameGoneCard.caps(new AtmosphereData.Sc07(1, 9), 11, cfg).isPresent() && NameGoneCard.caps(new AtmosphereData.Sc07(1, 9), 12, cfg).isEmpty(),
				"three days apart");
	}

	/** A clock set back before the roll undoes it (the night rolls again); set back further, it rolls as new; a night over is dropped. */
	@Test
	void aClockSetBackUndoesTheNightAndItsWindowEnds() {
		Sc04Config cfg = new Sc04Config();
		cfg.chanceByStage = new double[] {1, 1, 1, 1, 1};
		EmptyNight.Memory before = new EmptyNight.Memory(7, 1, 1, EmptyNight.NEVER, Optional.empty());
		EmptyNight.Memory rolled = EmptyNight.roll(before, 8 * DAY + 10_000, 8, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg, RandomSource.create(3));
		assertTrue(rolled.night() == 8 && rolled.count() == 2, "no night 8: " + rolled);
		// Still in its night: kept.
		assertTrue(EmptyNight.settle(rolled, 8 * DAY + 20_000, 8).equals(rolled), "settled away in its own night");
		// Back before the roll: undone, exactly as before.
		EmptyNight.Memory back = EmptyNight.settle(rolled, 8 * DAY + 9_000, 7);
		assertTrue(back.rolled() == 7 && back.last() == 1 && back.count() == 1 && back.night() == EmptyNight.NEVER && back.undo().isEmpty(),
				"set back before the roll: " + back);
		// Back three days: undone, then the nights ahead roll again as new ones (the count stays).
		EmptyNight.Memory far = EmptyNight.settle(rolled, 5 * DAY + 12_000, 5);
		assertTrue(far.rolled() == 4 && far.night() == EmptyNight.NEVER && far.count() == 1, "set back three days: " + far);
		// Its sky window over (1000 of the next day): the night goes, the count stays.
		EmptyNight.Memory over = EmptyNight.settle(rolled, 9 * DAY + 1_000, 8);
		assertTrue(over.night() == EmptyNight.NEVER && over.count() == 2 && over.last() == 8, "the window ended: " + over);
		// A night set by hand at 05000 for this evening is kept until it comes; its own roll then finds it too soon.
		EmptyNight.Memory forced = EmptyNight.forced(before, 9 * DAY + 5_000, 9);
		EmptyNight.Memory waiting = EmptyNight.settle(forced, 9 * DAY + 6_000, 8);
		assertTrue(waiting.night() == 9, "a forced night dropped before it came: " + waiting);
		EmptyNight.Memory itsRoll = EmptyNight.roll(waiting, 9 * DAY + 10_000, 9, Stage.TRACES, MoonPhase.FULL_MOON, false, cfg, RandomSource.create(4));
		assertTrue(itsRoll.night() == 9 && itsRoll.count() == 2 && itsRoll.rolled() == 9, "the forced night's own roll: " + itsRoll);
	}

	/**
	 * 04's sky under a shaderpack (R8 L6): a pack lights and draws the night from the game's own moon phase, so while
	 * one is in use the sky keeps vanilla's moon inside the window too; without one, the new moon. Iris is not loaded
	 * here, so no pack is in use.
	 */
	@Test
	void theSkyKeepsVanillasMoonWhileAShaderpackDrawsTheNight() {
		Mc.mod();
		Optional<EmptyNight.Window> w = Optional.of(EmptyNight.sky(5));
		assertTrue(EmptyNight.moonFor(5 * DAY + 18_000, w, MoonPhase.FULL_MOON, false) == MoonPhase.NEW_MOON
				&& EmptyNight.moonFor(5 * DAY + 18_000, w, MoonPhase.FULL_MOON, true) == MoonPhase.FULL_MOON
				&& EmptyNight.moonFor(5 * DAY + 11_000, w, MoonPhase.WAXING_GIBBOUS, true) == MoonPhase.WAXING_GIBBOUS
				&& EmptyNight.moonFor(5 * DAY + 10_000, w, MoonPhase.FULL_MOON, true) == MoonPhase.FULL_MOON
				&& EmptyNight.moonFor(5 * DAY + 10_000, w, MoonPhase.FULL_MOON, false) == MoonPhase.FULL_MOON, "the moon under a shaderpack");
		assertTrue(!ShaderPacks.inUse(), "a shaderpack in use without Iris");
	}

	/** A fog place thickens the client's weather fog only inside its radius and time, more toward its centre, with the spell, under the sky. */
	@Test
	void aFogPlaceThickensTheClientsWeatherFogOnlyInsideItsRadiusAndTime() {
		Mc.boot();
		Vec3 center = new Vec3(100.5, 64, 100.5);
		FogPlace place = new FogPlace(Level.OVERWORLD, center, 40, 0.45F, 1_000, 60_000, 1_200, 1_200);
		WeatherFog client = new WeatherFog();
		assertTrue(client.placeAmount(Level.OVERWORLD, center, 20_000, false) == 0.0, "a place before any came");
		client.receive(new ClientEffects.FogPlaces(List.of(place)));
		long clock = 20_000;
		assertTrue(Math.abs(client.placeAmount(Level.OVERWORLD, center, clock, false) - place.level()) < 1.0E-12, "the centre at full");
		double last = -1.0;
		for (int d = 40; d >= 0; d -= 5) {
			double a = client.placeAmount(Level.OVERWORLD, center.add(d, 0, 0), clock, false);
			assertTrue(a > last || d == 40 && a == 0.0, "not thicker toward the centre at " + d + ": " + a);
			last = a;
		}
		assertTrue(client.placeAmount(Level.OVERWORLD, center.add(41, 0, 0), clock, false) == 0.0
				&& client.placeAmount(Level.OVERWORLD, center, 500, false) == 0.0 && client.placeAmount(Level.OVERWORLD, center, 60_000, false) == 0.0
				&& client.placeAmount(Level.NETHER, center, clock, false) == 0.0 && client.placeAmount(Level.OVERWORLD, center, clock, true) == 0.0,
				"a place outside its radius, time or dimension, or where time is fixed");
		// The frame: with no place where the camera is, exactly the spell's alone; inside, the spell's and the place's together.
		FogSpell spell = new FogSpell(10_000, 40_000, 0.5F, false);
		client.receive(new ClientEffects.FogSpell(Optional.of(spell)));
		WeatherFog alone = new WeatherFog();
		alone.receive(new ClientEffects.FogSpell(Optional.of(spell)));
		assertTrue(client.frame(clock, false, 15, 0.0, Level.OVERWORLD, center.add(80, 0, 0)) == alone.frame(clock, false, 15, 0.0),
				"a place far away changed the spell's fog");
		client.resetSky();
		double both = client.frame(clock, false, 15, 0.0, Level.OVERWORLD, center);
		assertTrue(Math.abs(both - FogLimits.combine(spell.amount(clock), place.level())) < 1.0E-12 && both > spell.amount(clock) && both > place.level(),
				"not combined with the spell: " + both);
		// No pop at the edge: just inside the radius the frame is the spell's alone, within a hair.
		WeatherFog edge = new WeatherFog();
		edge.receive(new ClientEffects.FogSpell(Optional.of(spell)));
		edge.receive(new ClientEffects.FogPlaces(List.of(place)));
		assertTrue(Math.abs(edge.frame(clock, false, 15, 0.0, Level.OVERWORLD, center.add(39.999, 0, 0)) - alone.frame(clock, false, 15, 0.0)) < 1.0E-6,
				"a pop at the place's edge");
		WeatherFog tunnel = new WeatherFog();
		tunnel.receive(new ClientEffects.FogPlaces(List.of(place)));
		assertTrue(tunnel.frame(clock, false, FogLimits.SKY_NONE, 0.0, Level.OVERWORLD, center) == 0.0, "a place's fog in a tunnel");
		// Sync carries the places; a disconnect drops them.
		WeatherFog joined = new WeatherFog();
		joined.receive(new ClientEffects.Sync(false, 0.3F, Optional.empty(), List.of(place)));
		assertTrue(joined.places().equals(List.of(place)), "the sync's places");
		joined.reset();
		assertTrue(joined.places().isEmpty() && joined.placeAmount(Level.OVERWORLD, center, clock, false) == 0.0, "a disconnect kept the places");
	}

	/** The server's fog end and the client's drawn fog end agree with a fog place (and a spell), at every stage and view distance. */
	@Test
	void serverAndClientFogAgreeWithAFogPlace() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		FogLimits.Shape shape = cfg.fogShape();
		assertTrue(FogLimits.shape().equals(shape), "FogLimits does not use atmosphere's live config");
		Vec3 center = new Vec3(0.5, 70, 0.5);
		FogPlace place = new FogPlace(Level.OVERWORLD, center, 40, 0.45F, 12_000, 60_000, 1_200, 1_200);
		FogSpell spell = new FogSpell(30_000, 50_000, 0.55F, false);
		for (Vec3 at : List.of(center, center.add(12, 0, 5), center.add(30, 0, 0), center.add(39.9, 0, 0), center.add(60, 0, 0))) {
			for (long clock = 11_000; clock <= 61_000; clock += 500) {
				WeatherFog client = new WeatherFog();
				client.receive(new ClientEffects.FogSpell(Optional.of(spell)));
				client.receive(new ClientEffects.FogPlaces(List.of(place)));
				double amount = client.frame(clock, false, 15, 0.0, Level.OVERWORLD, at);
				double placeAmount = FogLimits.placeAmount(List.of(place), Level.OVERWORLD, at, clock);
				for (Stage stage : Stage.values()) {
					float dusk = cfg.duskFogFor(stage);
					for (int chunks : new int[] {2, 8, 12, 32}) {
						FogLimits.Result server = FogLimits.of(chunks, 32, dusk, clock, shape, FogLimits.weatherAmount(spell.amount(clock), placeAmount, 1.0));
						Curves.Fog fog = vanilla(server.renderLimit());
						WeatherFog.shape(fog, Curves.duskAmount(dusk, clock, shape), Curves.duskHaze(clock, shape), amount, 0.0, cfg);
						assertTrue(Math.abs(server.fogEnd() - fog.end()) < 1.0E-9, String.format(Locale.ROOT, "server %.4f != client %.4f at %s, clock %d, %s, %d chunks",
								server.fogEnd(), fog.end(), at, clock, stage, chunks));
					}
				}
			}
		}
	}

	/**
	 * A fog place is seen from outside it (R8 L5): from 100 blocks off, looking at it, the far fog stands over it (from
	 * just past its middle, complete a little past its far side) and hides what is behind it; nothing nearer than where
	 * the view enters it gets more fog; looking past it or away, nothing; under no sky, where time is fixed or in another
	 * dimension, nothing; the night's fog color follows it only while it is in view.
	 */
	@Test
	void aFogPlaceIsSeenFromOutsideItAsAFogStandingOverIt() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		Vec3 center = new Vec3(0.5, 70, 0.5);
		FogPlace place = new FogPlace(Level.OVERWORLD, center, 40, 0.45F, 0, 10 * DAY, 1_200, 1_200);
		long noon = 2 * DAY + 6_000;
		Vec3 house = center.add(0, 0, -100);
		WeatherFog client = new WeatherFog();
		client.receive(new ClientEffects.FogPlaces(List.of(place)));
		double weather = client.frame(noon, false, 15, 0.0, Level.OVERWORLD, house);
		assertTrue(weather == 0.0, "the house is not outside the place: " + weather);
		// Yaw 0 looks toward +z, at the place's centre.
		List<WeatherFog.Seen> toward = client.seen(Level.OVERWORLD, house, 0.0, noon, false);
		assertTrue(toward.size() == 1 && Math.abs(toward.get(0).near() - 60.0) < 1.0E-9 && Math.abs(toward.get(0).weather() - 0.45) < 1.0E-6,
				"seen from the house: " + toward);
		double r = 256.0;
		Curves.Fog eye = vanilla(r);
		assertTrue(!WeatherFog.shape(eye, 0.0, 0.0, weather, 0.0, cfg), "a clear noon outside the place changed the fog");
		Curves.Fog seen = vanilla(r);
		assertTrue(WeatherFog.shape(seen, 0.0, 0.0, weather, 0.0, toward, new Curves.Fog(), cfg), "the seen place changed nothing");
		assertTrue(seen.end() > 100.0 && seen.end() < 100.0 + 40.0 + 24.0 && fogAt(seen, 140.0) >= 0.5 && fogAt(seen, 170.0) == 1.0
				&& fogAt(seen, 100.0) < 0.15, String.format(Locale.ROOT, "not a fog standing over it: ends %.1f, %.2f at its far side, %.2f at its middle",
						seen.end(), fogAt(seen, 140.0), fogAt(seen, 100.0)));
		for (double d = 0.0; d <= 60.0; d += 0.5) {
			assertTrue(fogAt(seen, d) == fogAt(eye, d), "more fog nearer than the place at " + d);
		}
		// Within the cone's 20 degrees it is whole; past it, it thins out to nothing by the place's edge.
		assertTrue(client.seen(Level.OVERWORLD, house, 15.0, noon, false).equals(toward) && client.seen(Level.OVERWORLD, house, -15.0, noon, false).equals(toward),
				"not whole within the cone");
		List<WeatherFog.Seen> aside = client.seen(Level.OVERWORLD, house, 32.0, noon, false);
		assertTrue(aside.size() == 1 && aside.get(0).weather() > 0.0 && aside.get(0).weather() < 0.45 && aside.get(0).near() > 60.0, "half aside: " + aside);
		for (double yaw : new double[] {45.0, -45.0, 90.0, 180.0, -135.0}) {
			assertTrue(client.seen(Level.OVERWORLD, house, yaw, noon, false).isEmpty(), "seen looking past it or away at yaw " + yaw);
		}
		// Inside it, looking away from its centre: exactly the fog at the camera, as before.
		Vec3 inside = center.add(0, 0, -20);
		WeatherFog in = new WeatherFog();
		in.receive(new ClientEffects.FogPlaces(List.of(place)));
		double here = in.frame(noon, false, 15, 0.0, Level.OVERWORLD, inside);
		assertTrue(here > 0.0 && in.seen(Level.OVERWORLD, inside, 180.0, noon, false).isEmpty(), "inside, looking away");
		List<WeatherFog.Seen> inward = in.seen(Level.OVERWORLD, inside, 0.0, noon, false);
		assertTrue(inward.size() == 1 && inward.get(0).near() == 0.0 && Math.abs(inward.get(0).weather() - 0.45) < 1.0E-6 && inward.get(0).weather() > here,
				"inside, toward its centre: " + inward);
		// No sky, fixed time, another dimension: nothing seen.
		WeatherFog tunnel = new WeatherFog();
		tunnel.receive(new ClientEffects.FogPlaces(List.of(place)));
		tunnel.frame(noon, false, FogLimits.SKY_NONE, 0.0, Level.OVERWORLD, house);
		assertTrue(tunnel.seen(Level.OVERWORLD, house, 0.0, noon, false).isEmpty() && client.seen(Level.OVERWORLD, house, 0.0, noon, true).isEmpty()
				&& client.seen(Level.NETHER, house, 0.0, noon, false).isEmpty()
				&& FogLimits.placeViews(List.of(place), Level.OVERWORLD, house, 0.0, 11 * DAY).isEmpty(), "seen under no sky, fixed time, elsewhere or after");
		// The color: at night the fog over it pales the frame's fog toward the night fog's color, only while it is in view.
		long night = 2 * DAY + 18_000;
		double cameraEnd = FogLimits.fogEnd(r, cfg.duskMinFogBlocks, 0.0);
		double tint = WeatherFog.tintAmount(0.0, toward, cameraEnd);
		assertTrue(tint > 0.0 && tint < 0.45 && WeatherFog.colorWeight(tint, Math.floorMod(night, DAY), cfg.fogNightColorLift) > 0.0
				&& WeatherFog.tintAmount(0.0, List.of(), cameraEnd) == 0.0 && WeatherFog.tintAmount(0.0, List.of(new WeatherFog.Seen(cameraEnd, 0.45)), cameraEnd) == 0.0
				&& WeatherFog.tintAmount(0.3, List.of(), cameraEnd) == 0.3, "the color: " + tint);
	}

	/**
	 * The server's fog end follows a fog place seen along the player's yaw exactly as the client draws it, at every
	 * stage, view distance, place time and yaw, with a spell; the seen fog has no pop: continuous over the yaw and
	 * across the radius, and never thinner as one walks toward its centre.
	 */
	@Test
	void theSeenFogPlaceIsTheServersFogEndAndHasNoPop() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		FogLimits.Shape shape = cfg.fogShape();
		Vec3 center = new Vec3(0.5, 70, 0.5);
		FogPlace place = new FogPlace(Level.OVERWORLD, center, 40, 0.45F, 12_000, 60_000, 1_200, 1_200);
		FogSpell spell = new FogSpell(30_000, 50_000, 0.55F, false);
		Curves.Fog scratch = new Curves.Fog();
		int seenAny = 0;
		for (Vec3 at : List.of(center.add(0, 0, -100), center.add(70, 0, 30), center.add(45, 0, 0), center.add(20, 0, -10), center, center.add(-150, 0, 90))) {
			for (double yaw = -180.0; yaw < 180.0; yaw += 15.0) {
				for (long clock = 11_000; clock <= 61_000; clock += 2_500) {
					WeatherFog client = new WeatherFog();
					client.receive(new ClientEffects.FogSpell(Optional.of(spell)));
					client.receive(new ClientEffects.FogPlaces(List.of(place)));
					double weather = client.frame(clock, false, 15, 0.0, Level.OVERWORLD, at);
					List<WeatherFog.Seen> seen = client.seen(Level.OVERWORLD, at, yaw, clock, false);
					double placeAmount = FogLimits.placeAmount(List.of(place), Level.OVERWORLD, at, clock);
					List<FogLimits.PlaceView> views = FogLimits.placeViews(List.of(place), Level.OVERWORLD, at, yaw, clock);
					assertTrue(views.size() == seen.size(), "the client sees other places than the server");
					seenAny += seen.size();
					for (Stage stage : Stage.values()) {
						float dusk = cfg.duskFogFor(stage);
						for (int chunks : new int[] {2, 8, 16, 32}) {
							FogLimits.Result eye = FogLimits.of(chunks, 32, dusk, clock, shape, FogLimits.weatherAmount(spell.amount(clock), placeAmount, 1.0));
							FogLimits.Result server = FogLimits.seen(eye, views, chunks, 32, dusk, clock, shape, spell.amount(clock), 1.0);
							Curves.Fog fog = vanilla(server.renderLimit());
							WeatherFog.shape(fog, Curves.duskAmount(dusk, clock, shape), Curves.duskHaze(clock, shape), weather, 0.0, seen, scratch, cfg);
							assertTrue(Math.abs(server.fogEnd() - fog.end()) < 1.0E-9 && server.fogEnd() <= eye.fogEnd(), String.format(Locale.ROOT,
									"server %.4f != client %.4f at %s, yaw %.0f, clock %d, %s, %d chunks", server.fogEnd(), fog.end(), at, yaw, clock, stage, chunks));
						}
					}
				}
			}
		}
		assertTrue(seenAny > 100, "hardly ever seen: " + seenAny);
		// No pop: over the yaw at the house, from outside into the place toward its centre (never thinner), across the radius.
		long clock = 40_000;
		double last = Double.NaN;
		for (double yaw = -180.0; yaw <= 180.0; yaw += 0.1) {
			double end = seenEnd(place, center.add(0, 0, -100), yaw, clock, cfg);
			assertTrue(Double.isNaN(last) || Math.abs(end - last) < 2.0, String.format(Locale.ROOT, "a pop at yaw %.1f: %.2f to %.2f", yaw, last, end));
			last = end;
		}
		last = Double.NaN;
		for (double d = 200.0; d >= 0.0; d -= 0.25) {
			double end = seenEnd(place, center.add(0, 0, -d), 0.0, clock, cfg);
			assertTrue(Double.isNaN(last) || end <= last + 1.0E-9 && last - end <= 0.25 + 1.0E-9,
					String.format(Locale.ROOT, "walking in, %.2f to %.2f at %.2f", last, end, d));
			last = end;
		}
		assertTrue(Math.abs(seenEnd(place, center.add(0, 0, -40.01), 0.0, clock, cfg) - seenEnd(place, center.add(0, 0, -39.99), 0.0, clock, cfg)) < 0.05,
				"a pop at the radius");
	}

	private static void card(String id, Tier tier, Stage stage, Set<CardTag> tags, Set<Habit> habits, boolean fake) {
		EventCard card = CardRegistry.get(id).orElse(null);
		assertTrue(card != null && card.tier() == tier && card.earliestStage() == stage && card.tags().equals(tags) && card.habits().equals(habits)
				&& card.hasFake() == fake, id + " is not the table's: " + card);
	}

	/** The client's visible fog end at 16 chunks, noon, no spell: the camera's own and the place seen along {@code yaw}. */
	private static double seenEnd(FogPlace place, Vec3 at, double yaw, long clock, AtmosphereConfig cfg) {
		WeatherFog client = new WeatherFog();
		client.receive(new ClientEffects.FogPlaces(List.of(place)));
		long noon = Math.floorDiv(clock, DAY) * DAY + 6_000;
		double weather = client.frame(noon, false, 15, 0.0, Level.OVERWORLD, at);
		Curves.Fog fog = vanilla(256.0);
		WeatherFog.shape(fog, 0.0, 0.0, weather, 0.0, client.seen(Level.OVERWORLD, at, yaw, noon, false), new Curves.Fog(), cfg);
		return fog.end();
	}

	/** The shader's world fog at this distance: the larger of the environmental and the render-distance fog. */
	static double fogAt(Curves.Fog fog, double d) {
		return Math.max(linear(d, fog.environmentalStart, fog.environmentalEnd), linear(d, fog.renderDistanceStart, fog.renderDistanceEnd));
	}

	/** Vanilla's overworld world fog for a render limit (DuskFogGameTests' model). */
	static Curves.Fog vanilla(double r) {
		double span = Math.clamp(r / 10.0, 4.0, 64.0);
		return new Curves.Fog().set(0.0, 1024.0, r - span, r, Math.min(r, 512.0), 2048.0);
	}

	private static double linear(double d, double start, double end) {
		if (d <= start) {
			return 0.0;
		}
		return d >= end ? 1.0 : (d - start) / (end - start);
	}
}
