package com.forzacode.a1016_02.atmosphere;

import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.core.ClientEffects;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.TraceService;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;

/**
 * Atmosphere's live fog weather (D-071, {@link FogWeather}) and its config (D-075): the roll schedule by core's rules
 * over whole runs of days, late rolls, a clock set back, the quiet for good, the spell in the state and in the join
 * payload, and the v1.1 atmosphere section's upgrade. The schedule runs on D-071's numbers
 * ({@link FogWeatherRules.Settings#DEFAULT}), which the defaults of {@link AtmosphereConfig} are.
 * {@code DuskFogGameTests} extends this.
 */
public class FogWeatherGameTests extends SharedMomentGameTests {
	static final FogWeatherRules.Settings D = FogWeatherRules.Settings.DEFAULT;
	static final long DAY = FogWeatherRules.DAY;
	static final int CHECK = 20;

	/**
	 * Once the world is quiet for good (or during the last minute) nothing rolls and the fog there is eases out over
	 * the fade from exactly where it is; the live gate reads both flags.
	 */
	@GameTest
	public void theQuietForGoodEasesTheFogOut(GameTestHelper helper) {
		long d = 20;
		FogSpell night = new FogSpell(FogWeatherRules.nightFrom(d), FogWeatherRules.nightUntil(d, true), 0.72F, false);
		FogWeather.Memory memory = new FogWeather.Memory(new FogWeatherRules.History(20, 0, true, false), d, d, Optional.of(night), Optional.empty());
		long now = d * DAY + 16_000;
		FogWeather.Outcome out = FogWeather.step(memory, Optional.of(night), now, Stage.TELLING, RandomSource.create(4), true, true, D);
		helper.assertTrue(out.memory().equals(memory), "the quiet rolled or forgot something");
		FogSpell fading = out.spell().orElseThrow();
		helper.assertTrue(Math.abs(fading.amount(now, D) - night.amount(now, D)) < 1.0E-6 && fading.untilClock() == now + D.fadeTicks() && fading.quiet(),
				"not a fade from where the fog is: " + fading);
		double last = fading.amount(now, D);
		for (long t = now; t <= now + D.fadeTicks(); t += CHECK) {
			double fog = fading.amount(t, D);
			helper.assertTrue(fog <= last + 1.0E-12, "the fog grew while easing out at " + t);
			last = fog;
		}
		helper.assertTrue(fading.amount(now + D.fadeTicks(), D) == 0.0, "still fog after the fade");
		// The next check keeps the fade; a spell not started yet goes at once; tonight never rolls.
		helper.assertTrue(FogWeather.step(out.memory(), out.spell(), now + CHECK, Stage.TELLING, RandomSource.create(4), true, true, D).spell().equals(out.spell()),
				"the fade restarted");
		FogSpell coming = new FogSpell(FogWeatherRules.nightFrom(d + 1), FogWeatherRules.nightUntil(d + 1, false), 0.5F, false);
		helper.assertTrue(FogWeather.fadeOut(Optional.of(coming), now, D).isEmpty(), "a spell not started yet was kept");
		FogWeather.Outcome tonight = FogWeather.step(memory, Optional.empty(), (d + 1) * DAY + 10_000, Stage.TELLING, RandomSource.create(4), true, true, D);
		helper.assertTrue(tonight.memory().nightRolled() == d && tonight.spell().isEmpty(), "a night rolled while quiet for good");

		MinecraftServer server = helper.getLevel().getServer();
		HerobrineState state = HerobrineState.get(server);
		boolean silence = state.hasFlag(Gates.SILENCE_FOREVER_FLAG);
		boolean pathC = state.hasFlag(Gates.PATH_C_FLAG);
		boolean lastMinute = state.hasFlag(TraceService.LAST_MINUTE_FLAG);
		try {
			for (String flag : List.of(Gates.SILENCE_FOREVER_FLAG, Gates.PATH_C_FLAG, TraceService.LAST_MINUTE_FLAG)) {
				state.setFlag(Gates.SILENCE_FOREVER_FLAG, false);
				state.setFlag(Gates.PATH_C_FLAG, false);
				state.setFlag(TraceService.LAST_MINUTE_FLAG, false);
				helper.assertFalse(FogWeather.quiet(server), "no fog weather without any flag");
				state.setFlag(flag, true);
				helper.assertTrue(FogWeather.quiet(server), "fog weather goes on with " + flag);
			}
		} finally {
			state.setFlag(Gates.SILENCE_FOREVER_FLAG, silence);
			state.setFlag(Gates.PATH_C_FLAG, pathC);
			state.setFlag(TraceService.LAST_MINUTE_FLAG, lastMinute);
		}
		helper.succeed();
	}

	/**
	 * The spell goes out on change and on join: stored in the state (music and dusk kept), carried by the join payload
	 * core sends ({@code ClientEffects.syncPayload}), through the wire, into the client's state; a change (the spell
	 * ending) reaches it the same way, and a disconnect forgets it. Restores the live state.
	 */
	@GameTest
	public void theSpellGoesOutOnChangeAndOnJoin(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		HerobrineState state = HerobrineState.get(server);
		AtmosphereData data = AtmosphereData.get(server);
		HerobrineState.Effects before = state.effects();
		FogWeather.Memory memoryBefore = data.fogWeather();
		FogWeatherRules.Settings settings = FogWeatherRules.settings();
		try {
			long now = server.overworld().getDefaultClockTime();
			FogSpell spell = new FogSpell(now - 3_000, now + 9_000, 0.65F, false);
			FogWeather.Memory memory = new FogWeather.Memory(new FogWeatherRules.History(3, 0, true, false), Math.floorDiv(now, DAY), memoryBefore.dayRolled(),
					Optional.of(spell), Optional.empty());
			FogWeather.apply(server, new FogWeather.Outcome(memory, Optional.of(spell)));
			helper.assertTrue(state.effects().equals(before.withFogSpell(Optional.of(spell))), "not stored, or music and dusk changed: " + state.effects());
			helper.assertTrue(data.fogWeather().equals(memory), "the memory was not kept");

			ClientEffects.Sync join = roundTrip(ClientEffects.Sync.CODEC, ClientEffects.syncPayload(state.effects()));
			helper.assertTrue(join.fogSpell().equals(Optional.of(spell)), "the join payload has no spell: " + join);
			WeatherFog client = new WeatherFog();
			client.receive(join);
			helper.assertTrue(client.spell().equals(Optional.of(spell)) && client.amount(now, false, settings) == FogLimits.spellAmount(Optional.of(spell), now, settings)
					&& client.amount(now, false, settings) > 0.0 && client.amount(now, true, settings) == 0.0, "the client after joining: " + client.spell());

			FogWeather.apply(server, new FogWeather.Outcome(memory, Optional.empty()));
			ClientEffects.FogSpell change = roundTrip(ClientEffects.FogSpell.CODEC, new ClientEffects.FogSpell(state.effects().fogSpell()));
			client.receive(change);
			helper.assertTrue(state.effects().fogSpell().isEmpty() && client.spell().isEmpty() && client.amount(now, false, settings) == 0.0, "the end of it");
			client.receive(join);
			client.reset();
			helper.assertTrue(client.spell().isEmpty(), "a disconnect kept the spell");

			// The live check with nobody taking part rolls nothing.
			FogWeather.apply(server, new FogWeather.Outcome(memoryBefore, before.fogSpell()));
			if (com.forzacode.a1016_02.core.Services.watch().participants(server).isEmpty() && !FogWeather.quiet(server)) {
				FogWeather.check(server);
				helper.assertTrue(data.fogWeather().history().equals(memoryBefore.history()), "a roll with nobody on");
			}
		} finally {
			ClientEffects.setFogSpell(server, before.fogSpell());
			data.setFogWeather(memoryBefore);
		}
		helper.succeed();
	}

	private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		try {
			codec.encode(buf, value);
			return codec.decode(buf);
		} finally {
			buf.release();
		}
	}
}
