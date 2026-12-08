package com.forzacode.a1016_02.atmosphere;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.forzacode.a1016_02.core.ClientEffects;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Stage;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;

/**
 * Fog weather on the client (D-071, {@link WeatherFog}), with the client's own math: the spell's fog combined with the
 * dusk fog never jumps (across the spell's edges, its hand-overs, a fade for the quiet for good, sunset, sunrise and a
 * dusk level change), is vanilla's or the dusk fog's bit for bit without a spell, and ends exactly where core's
 * {@code FogLimits} says on the server; the color lift is 0 without a spell and grows with it, and never jumps either.
 * {@code DeadMountainGameTests} extends this.
 */
public class WeatherFogGameTests extends DuskFogGameTests {
	static final long DAY = FogWeatherRules.DAY;

	/** One stretch of the stored spell: from this clock tick on, the server stores {@code spell}. */
	record Piece(long from, Optional<FogSpell> spell) {
	}

	/** The spell the server stores over time, as a list of pieces from the earliest. */
	record Weather(String name, List<Piece> pieces) {
		Optional<FogSpell> at(long clock) {
			Optional<FogSpell> spell = Optional.empty();
			for (Piece piece : pieces) {
				if (piece.from() <= clock) {
					spell = piece.spell();
				}
			}
			return spell;
		}

		long start() {
			return pieces.getFirst().spell().map(FogSpell::fromClock).orElse(pieces.getFirst().from()) - 1_000;
		}

		long end() {
			return pieces.getLast().spell().map(FogSpell::untilClock).orElse(pieces.getLast().from()) + 1_000;
		}
	}

	/** Night, carry-over, fog day, both hand-overs, a late roll, a fade for the quiet for good, a short spell, a command from noon. */
	static List<Weather> weathers(FogWeatherRules.Settings s) {
		long d = 1;
		FogSpell night45 = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, false), 0.45F, false);
		FogSpell night80 = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, true), 0.8F, false);
		FogSpell day65 = new FogSpell(FogWeatherRules.dayFrom(d), FogWeatherRules.dayUntil(d), 0.65F, true);
		FogSpell tonight = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, false), 0.8F, false);
		long nightRoll = d * DAY + FogWeather.nightRollTime(s);
		FogSpell night72 = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, false), 0.72F, false);
		FogSpell day55 = new FogSpell(FogWeatherRules.dayFrom(d + 1), FogWeatherRules.dayUntil(d + 1), 0.55F, false);
		long dayRoll = FogWeatherRules.dayFrom(d + 1);
		FogSpell late = new FogSpell(d * DAY + 15_000, FogWeatherRules.nightUntil(d, false), 0.8F, false);
		long quietAt = d * DAY + 17_000;
		long noon = d * DAY + 6_000;
		return List.of(
				new Weather("night 0.45", List.of(new Piece(0, Optional.of(night45)))),
				new Weather("night 0.8 into its morning", List.of(new Piece(0, Optional.of(night80)))),
				new Weather("fog day 0.65 handed to a fog night 0.8", List.of(new Piece(0, Optional.of(day65)),
						new Piece(nightRoll, Optional.of(FogWeatherRules.handOver(Optional.of(day65), tonight, nightRoll, s))))),
				new Weather("fog night 0.72 handed to a fog day 0.55", List.of(new Piece(0, Optional.of(night72)),
						new Piece(dayRoll, Optional.of(FogWeatherRules.handOver(Optional.of(night72), day55, dayRoll, s))))),
				new Weather("a late night 0.8 from 15000", List.of(new Piece(0, Optional.of(late)))),
				new Weather("night 0.8 eased out for the quiet for good", List.of(new Piece(0, Optional.of(night80)),
						new Piece(quietAt, FogWeather.fadeOut(Optional.of(night80), quietAt, s)))),
				new Weather("a short spell", List.of(new Piece(0, Optional.of(new FogSpell(d * DAY + 1_000, d * DAY + 3_000, 0.8F, false))))),
				new Weather("a command fog day from noon", List.of(new Piece(0, Optional.empty()),
						new Piece(noon, Optional.of(FogWeather.commandSpell(FogWeather.Kind.DAY, noon, Stage.REMOVAL, false, s))))));
	}

	/**
	 * Core's server-side fog ({@code FogLimits.of} with the spell, where he may stand) lands exactly where the client's
	 * fog with the same spell ends, for every stage's dusk level, every spell above, across two days and four view
	 * distances, with atmosphere's live settings; the server form reads the stored spell on the level's clock.
	 */
	@GameTest(maxTicks = SKY_WAIT_TICKS + 50)
	public void serverFogMatchesClientFogWithASpell(GameTestHelper helper) {
		AtmosphereConfig cfg = AtmosphereConfig.get();
		FogWeatherRules.Settings settings = FogWeatherRules.settings();
		helper.assertTrue(settings.equals(cfg.fogWeather()) && FogLimits.shape().equals(cfg.fogShape()), "FogLimits does not use atmosphere's live config");
		WeatherFog client = new WeatherFog();
		for (Weather weather : weathers(settings)) {
			for (Stage stage : Stage.values()) {
				float dusk = cfg.duskFogFor(stage);
				for (long clock = weather.start(); clock <= weather.end(); clock += 100) {
					Optional<FogSpell> spell = weather.at(clock);
					client.receive(new ClientEffects.FogSpell(spell));
					double amount = client.amount(clock, false, settings);
					helper.assertTrue(amount == FogLimits.spellAmount(spell, clock, settings) && client.amount(clock, true, settings) == 0.0, "the client's amount");
					for (int chunks : new int[] {2, 8, 12, 32}) {
						FogLimits.Result server = FogLimits.of(chunks, 32, dusk, clock, spell);
						Curves.Fog fog = vanilla(server.renderLimit(), false);
						WeatherFog.shape(fog, Curves.duskAmount(dusk, clock, cfg.fogShape()), Curves.duskHaze(clock, cfg.fogShape()), amount, 0.0, cfg);
						helper.assertTrue(Math.abs(server.fogEnd() - fog.end()) < 1.0E-9, String.format(Locale.ROOT,
								"server fog %.4f != client %.4f (%s, stage %s, day %d %d, %d chunks)", server.fogEnd(), fog.end(), weather.name(), stage,
								Math.floorDiv(clock, DAY), Math.floorMod(clock, DAY), chunks));
					}
				}
			}
		}
		// The server form: the stored spell, the player's level clock and view distance, the spell weighted by the sky at
		// the player's eyes (core's skyFactor). The light engine lights the fresh test area late under load: wait for the
		// open sky a while, but the check holds for whatever sky light there is (the pure factor), so it never times out
		// on a slow light engine; a light that changes while it reads tries again on the next tick.
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		int[] waited = {0};
		helper.succeedWhen(() -> {
			int sky = helper.getLevel().getBrightness(LightLayer.SKY, eyes);
			helper.assertTrue(sky >= FogLimits.SKY_FULL || ++waited[0] > SKY_WAIT_TICKS, "no sky at the player's eyes yet");
			HerobrineState state = HerobrineState.get(server);
			HerobrineState.Effects before = state.effects();
			try {
				long now = player.level().getDefaultClockTime();
				FogSpell spell = new FogSpell(now - 3_000, now + 6_000, 0.7F, false);
				ClientEffects.setFogSpell(server, Optional.of(spell));
				FogLimits.Result live = FogLimits.of(player);
				helper.assertTrue(helper.getLevel().getBrightness(LightLayer.SKY, eyes) == sky, "the sky light changed while the fog was read");
				FogLimits.Result pure = FogLimits.of(player.requestedViewDistance(), server.getPlayerList().getViewDistance(), before.duskFogLevel(), now,
						FogLimits.shape(), spell.amount(now) * FogLimits.skyFactor(sky));
				helper.assertTrue(live.equals(pure), "the server form at sky light " + sky + ": " + live + " vs " + pure);
				if (sky >= FogLimits.SKY_FULL) {
					helper.assertTrue(live.equals(FogLimits.of(player.requestedViewDistance(), server.getPlayerList().getViewDistance(), before.duskFogLevel(),
							now, Optional.of(spell))) && live.fogEnd() < live.renderLimit(), "the server form under open sky: " + live);
				}
			} finally {
				ClientEffects.setFogSpell(server, before.fogSpell());
			}
		});
	}

	/** How long the server-form fog tests wait for the fresh test area's open sky before checking at whatever light there is. */
	static final int SKY_WAIT_TICKS = 150;
}
