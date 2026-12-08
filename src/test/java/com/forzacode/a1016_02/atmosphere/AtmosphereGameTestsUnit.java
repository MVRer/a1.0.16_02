package com.forzacode.a1016_02.atmosphere;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.forzacode.a1016_02.atmosphere.card.AtmosphereCards;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link AtmosphereGameTests} (no world needed). */
class AtmosphereGameTestsUnit {
	@Test
	void cardsAreRegistered() {
		Mc.mod();
		List<EventCard> cards = AtmosphereCards.all();
		for (EventCard card : cards) {
			assertTrue(CardRegistry.get(card.id()).isPresent(), "card not registered: " + card.id());
			assertFalse(card.tags().isEmpty(), "card without tags: " + card.id());
		}
		for (String id : List.of("fog_drift", "animals_face_fog", "distant_cave_sound", "silence", "mining_in_the_dark", "chest_opens",
				"door_left_open", "one_block_missing", "footstep_late", "compass_drift", "cow_where_nothing_spawns", "villagers_inside_at_noon",
				"dog_wont_go", "cat_hisses_corner", "patient_skeleton", "empty_water", "bat_in_sealed_room", "zombie_at_dusk", "far_in_the_rock",
				"echo_mining", "echo_door")) {
			assertTrue(CardRegistry.get(id).isPresent(), "missing card " + id);
		}
		assertTrue(CardRegistry.get("distant_cave_sound").orElseThrow().hasFake(), "the cave sound is a false positive");
		assertTrue(CardRegistry.get("silence").orElseThrow().earliestStage() == Stage.TRACES, "silence stage");
		assertTrue(CardRegistry.get("mining_in_the_dark").orElseThrow().earliestStage() == Stage.PROXIMITY, "mining stage");
	}

	/** Once per night for each player (D-059): A's mining is A's (and that of whoever heard it), never B's. */
	@Test
	void miningCountsOncePerNightPerPlayer() {
		Mc.mod();
		AtmosphereData data = new AtmosphereData();
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();
		long night = 7_000_000L + RandomSource.create().nextInt(1_000_000);
		int perNight = ModConfig.pacing().miningDarkPerNight;
		assertTrue(data.miningOn(a, night) == 0, "a fresh night has plays");
		data.recordMining(a, night);
		assertTrue(data.miningOn(a, night) == 1 && data.miningOn(a, night + 1) == 0, "per-night count");
		assertTrue(data.miningOn(b, night) == 0, "A's mining counted for B, who never heard it");
		assertFalse(Gates.miningInTheDark(true, true, 0, 0, Long.MAX_VALUE, 0, data.miningOn(a, night), Math.min(perNight, 1)),
				"mining allowed again the same night");
		assertTrue(Gates.miningInTheDark(true, true, 0, 0, Long.MAX_VALUE, 0, data.miningOn(b, night), Math.max(perNight, 1)),
				"B's own night was used up by A's");
		data.recordMining(b, night + 1);
		assertTrue(data.miningOn(b, night + 1) == 1 && data.miningOn(a, night + 1) == 0, "the next night is everyone's own again");
	}

	/**
	 * Old saves (D-062.8): a v1.0 atmosphere.dat with one world-level mining count loads as everyone's count for that
	 * night; recording another night drops it, and it is never written again.
	 */
	@Test
	void oldAtmosphereSaveLoads() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		UUID player = UUID.randomUUID();
		CompoundTag old = new CompoundTag();
		old.putBoolean("musicOffDone", true);
		old.putInt("duskStage", 2);
		old.putLong("miningNight", 41L);
		old.putInt("miningCount", 1);
		AtmosphereData loaded = AtmosphereData.CODEC.parse(ops, old).getOrThrow();
		assertTrue(loaded.musicOffDone() && loaded.duskStage() == 2, "v1.0 fields lost");
		assertTrue(loaded.miningOn(player, 41) == 1 && loaded.miningOn(UUID.randomUUID(), 41) == 1 && loaded.miningOn(player, 42) == 0,
				"the old world-level count is not everyone's for its night");
		loaded.recordMining(player, 42);
		CompoundTag saved = (CompoundTag) AtmosphereData.CODEC.encodeStart(ops, loaded).getOrThrow();
		assertFalse(saved.contains("miningNight") || saved.contains("miningCount"), "the old fields are still written: " + saved);
		AtmosphereData again = AtmosphereData.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(again.miningOn(player, 42) == 1 && again.miningOn(UUID.randomUUID(), 42) == 0 && again.miningOn(player, 41) == 0,
				"per-player mining lost on save: " + saved);
	}

	@Test
	void transientEffectsSurviveASave() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		AtmosphereData data = new AtmosphereData();
		UUID player = UUID.randomUUID();
		data.setSilence(player, 1000, 1200, 400);
		data.setCompass(player, 1100, 1200, -300, 450, 48);
		data.setDuskStage(2);
		data.recordMining(player, 5);
		Tag encoded = AtmosphereData.CODEC.encodeStart(ops, data).getOrThrow();
		AtmosphereData decoded = AtmosphereData.CODEC.parse(ops, encoded).getOrThrow();
		AtmosphereData.Transient t = decoded.transientOf(player).orElseThrow();
		assertTrue(t.silenceLeft(1600) == 600 && t.silenceLeft(2200) == 0, "silence left after reload");
		assertTrue(t.compassLeft(1600) == 700 && t.compassX() == -300 && t.compassZ() == 450 && t.compassSettle() == 48, "compass after reload");
		assertTrue(decoded.duskStage() == 2 && decoded.miningOn(player, 5) == 1, "dusk stage / mining count after reload");
		data.setSilence(player, 5000, 0, 0);
		data.setCompass(player, 5000, 0, 0, 0, 0);
		assertTrue(data.transientOf(player).isEmpty(), "ended effects are not dropped");
	}

	@Test
	void curvesShapeTheEffects() {
		// Dusk fog: none at noon or dawn, full at dusk, partial at night, rising smoothly.
		assertTrue(Curves.duskWeight(6000, 0.55) == 0.0 && Curves.duskWeight(0, 0.55) == 0.0, "dusk fog by day");
		assertTrue(Curves.duskWeight(13000, 0.55) == 1.0, "dusk fog peaks at dusk");
		assertTrue(Math.abs(Curves.duskWeight(18000, 0.55) - 0.55) < 1.0E-9, "dusk fog at night");
		// It eases in from 9000 so slowly that the first real minute is hardly there, and gets going toward deep dusk.
		assertTrue(Curves.duskWeight(9000, 0.55) == 0.0 && Curves.duskWeight(9600, 0.55) < 0.02 && Curves.duskWeight(10200, 0.55) < 0.1,
				"dusk fog is not slow to start");
		assertTrue(Curves.duskWeight(12000, 0.55) > 0.6, "dusk fog is not there by sunset");
		double previous = 0.0;
		for (long t = 8800; t <= 13000; t += 100) {
			double w = Curves.duskWeight(t, 0.55);
			assertTrue(w >= previous && w - previous < 0.05, "dusk fog jumps at " + t);
			previous = w;
		}
		for (long t = 13000; t <= 24000; t += 100) {
			double w = Curves.duskWeight(t, 0.55);
			assertTrue(w <= previous && previous - w < 0.05, "dusk fog drops at " + t);
			previous = w;
		}
		assertTrue(Curves.duskWeight(23500, 0.55) == 0.0, "dusk fog not gone before sunrise");
		for (long t = 0; t < 24000; t += 250) {
			assertTrue(Curves.duskWeight(t, 0.55) <= Curves.duskWeight(13000, 0.55), "dusk fog stronger than at dusk at " + t);
		}
		// The timing is the config's: start, peak and ease exponent move the curve; nonsense is put in order.
		FogLimits.Shape early = new FogLimits.Shape(24, 0.55, 6000, 9000, 9500, 12000, 18000, 20000, 2.0);
		assertTrue(Curves.duskWeight(5999, early) == 0.0 && Curves.duskWeight(9000, early) == 1.0
				&& Math.abs(Curves.duskWeight(7500, early) - 0.5) < 1.0E-9, "dusk fog timing not configurable");
		FogLimits.Shape messy = new FogLimits.Shape(24, 0.55, 13000, 9000, -5, 30000, 20000, 19000, Double.NaN);
		assertTrue(messy.duskPeak() == 13000 && messy.duskHoldUntil() == 13000 && messy.duskNightFrom() == 24000
				&& messy.duskEnd() == 24000 && messy.duskEaseExponent() == 3.0, "dusk fog timing not put in order: " + messy);

		// Surge: sharp rise, hold, eased fade, then nothing.
		assertTrue(Curves.surgeEnvelope(0, 16, 100, 100) == 0.0 && Curves.surgeEnvelope(16, 16, 100, 100) == 1.0
				&& Curves.surgeEnvelope(80, 16, 100, 100) == 1.0 && Curves.surgeEnvelope(216, 16, 100, 100) == 0.0, "surge envelope");
		assertTrue(Curves.surgeEnvelope(4, 16, 100, 100) > 0.4, "surge is not sharp");
		assertTrue(Curves.surgeEnvelope(140, 16, 100, 100) > Curves.surgeEnvelope(180, 16, 100, 100), "surge fade is not easing back");

		// Fog distance: amount 0 keeps the distance, 1 reaches the minimum, never pushes fog out.
		assertTrue(Curves.fogEnd(192, 24, 0) == 192 && Math.abs(Curves.fogEnd(192, 24, 1) - 24) < 1.0E-9 && Curves.fogEnd(16, 24, 1) == 16, "fog end");
		double stage0 = Curves.fogEnd(192, 24, 0.15);
		assertTrue(stage0 > 120 && stage0 < 180, "stage 0 dusk fog is not 'slightly heavy': " + stage0);

		// Silence: quick cut, silent, then back gradually (no big steps), ambience before music.
		int fade = 400;
		assertTrue(Curves.silenceVolume(-1, 12, 1200, fade, 0) == 1.0 && Curves.silenceVolume(600, 12, 1200, fade, 0) == 0.0, "silence");
		double last = 0.0;
		for (int t = 1200; t <= 1200 + fade; t++) {
			double v = Curves.silenceVolume(t, 12, 1200, fade, 0);
			assertTrue(v >= last && v - last < 0.02, "silence comes back all at once at " + t);
			last = v;
		}
		assertTrue(last == 1.0, "silence never fully returns");
		assertTrue(Curves.silenceVolume(1400, 12, 1200, fade, 0) > Curves.silenceVolume(1400, 12, 1200, fade, 0.45), "ambience does not come back before music");
	}

	/**
	 * Core's server-side fog ({@code FogLimits}, where he may stand) uses atmosphere's live config and lands exactly
	 * where the client fog ends, for the stage dusk levels at several times of day and view distances, also after the
	 * config changes.
	 */
	@Test
	void serverFogMatchesClientFog() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		assertTrue(FogLimits.shape().equals(cfg.fogShape()), "FogLimits does not use atmosphere's shape: " + FogLimits.shape() + " vs " + cfg.fogShape());
		double minFog = cfg.duskMinFogBlocks;
		double nightWeight = cfg.duskNightWeight;
		long[] timing = {cfg.duskFogStart, cfg.duskFogPeak, cfg.duskFogHoldUntil, cfg.duskFogNightFrom, cfg.duskFogFadeFrom, cfg.duskFogEnd};
		double exponent = cfg.duskFogEaseExponent;
		try {
			for (double[] shape : new double[][] {{minFog, nightWeight, exponent, 0}, {40.0, 0.3, 2.0, 1}, {12.0, 0.9, 4.5, 2}, {24.0, 0.0, 3.0, 3}}) {
				cfg.duskMinFogBlocks = shape[0];
				cfg.duskNightWeight = shape[1];
				cfg.duskFogEaseExponent = shape[2];
				// The default timing, an earlier and shorter one, a later one, and one put in order by the shape.
				long[] times = switch ((int) shape[3]) {
					case 1 -> new long[] {7000, 11000, 11500, 14000, 21000, 22000};
					case 2 -> new long[] {11000, 13500, 14000, 18000, 20000, 23999};
					case 3 -> new long[] {12000, 10000, 15000, 14000, 22000, 21000};
					default -> timing;
				};
				cfg.duskFogStart = times[0];
				cfg.duskFogPeak = times[1];
				cfg.duskFogHoldUntil = times[2];
				cfg.duskFogNightFrom = times[3];
				cfg.duskFogFadeFrom = times[4];
				cfg.duskFogEnd = times[5];
				assertTrue(FogLimits.shape().equals(cfg.fogShape()), "FogLimits did not follow a config change: " + FogLimits.shape());
				for (Stage stage : Stage.values()) {
					float dusk = cfg.duskFogFor(stage);
					for (long time = 0; time <= 24000 * 2; time += 100) {
						for (int chunks : new int[] {2, 8, 12, 32}) {
							FogLimits.Result server = FogLimits.of(chunks, 32, dusk, time);
							// The client's own math in ClientAtmosphere.applyFog, from vanilla's overworld fog.
							Curves.Fog fog = DuskFogGameTests.vanilla(server.renderLimit(), false);
							Curves.applyDusk(fog, Curves.duskAmount(dusk, time, cfg.fogShape()), Curves.duskHaze(time, cfg.fogShape()), cfg.duskMinFogBlocks,
									cfg.heavyFogStartFraction);
							assertTrue(Math.abs(server.fogEnd() - fog.end()) < 1.0E-9, String.format(Locale.ROOT,
									"server fog %.4f != client %.4f (stage %s, t %d, %d chunks, min %.1f, night %.2f, shape %s)", server.fogEnd(), fog.end(),
									stage, time, chunks, cfg.duskMinFogBlocks, cfg.duskNightWeight, cfg.fogShape()));
							assertTrue(FogLimits.duskWeight(time, cfg.fogShape()) == Curves.duskWeight(time, cfg.fogShape()), "dusk weight differs at " + time);
						}
					}
				}
			}
		} finally {
			cfg.duskMinFogBlocks = minFog;
			cfg.duskNightWeight = nightWeight;
			cfg.duskFogEaseExponent = exponent;
			cfg.duskFogStart = timing[0];
			cfg.duskFogPeak = timing[1];
			cfg.duskFogHoldUntil = timing[2];
			cfg.duskFogNightFrom = timing[3];
			cfg.duskFogFadeFrom = timing[4];
			cfg.duskFogEnd = timing[5];
		}
		// Sanity: by day there is no dusk fog, at dusk the heaviest stage pulls it well in.
		float heaviest = cfg.duskFogFor(Stage.REMOVAL);
		assertTrue(FogLimits.of(12, 12, heaviest, 6000).fogEnd() == 192.0 && FogLimits.of(12, 12, heaviest, 13000).fogEnd() < 100.0,
				"dusk fog by day or not at dusk");
	}

	@Test
	void duskFogLevelsRiseWithTheStage() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		float previous = -1.0F;
		for (Stage stage : Stage.values()) {
			float level = cfg.duskFogFor(stage);
			assertTrue(level >= previous && level >= 0.0F && level <= 1.0F, "dusk fog for " + stage + " is " + level);
			previous = level;
		}
		assertTrue(cfg.duskFogFor(Stage.ALONE) > 0.0F && cfg.duskFogFor(Stage.ALONE) <= 0.25F, "stage 0 dusk fog is not slight");
		assertTrue(Services.mobs() instanceof com.forzacode.a1016_02.atmosphere.mob.MobTamperImpl, "MobTamper not installed");
	}
}
