package com.forzacode.a1016_02.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Fog weather (D-071): {@link FogSpell} and its codecs, the spell in {@link HerobrineState.Effects} and
 * {@link ClientEffects}, {@link FogWeatherRules}' rolls and hand-over, and {@link FogLimits} with a spell. Every roll
 * runs on the defaults ({@link FogWeatherRules.Settings#DEFAULT}), never on whatever atmosphere installed.
 * {@link MultiplayerCoreTests} extends this.
 */
public class FogWeatherTests extends ConfigVersionTests {
	static final FogWeatherRules.Settings D = FogWeatherRules.Settings.DEFAULT;
	static final long DAY = FogWeatherRules.DAY;

	static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		try {
			codec.encode(buf, value);
			T decoded = codec.decode(buf);
			if (buf.readableBytes() != 0) {
				throw new IllegalStateException(buf.readableBytes() + " bytes left after decoding " + value);
			}
			return decoded;
		} finally {
			buf.release();
		}
	}

	/** {@code settings} with a fog day every day not already covered. */
	static FogWeatherRules.Settings alwaysDays(FogWeatherRules.Settings settings) {
		return new FogWeatherRules.Settings(settings.nightChanceByStage(), settings.secondNightChance(), settings.clearNightsBeforeFog(),
				settings.morningCarryChance(), FogWeatherRules.perStage(1.0), settings.nightLevelByStage(), settings.dayLevelByStage(),
				settings.quietShare(), settings.rampTicks(), settings.fadeTicks(), settings.easeExponent(), settings.fogGateShare());
	}

	/**
	 * FIX-CORE (R2#2): the spell is weather, outside. {@link FogLimits#skyFactor} is 1 from sky light 10, 0 to 4,
	 * linear between; {@code FogLimits.of(player)} weights the spell by it at the player's eyes, so a player sealed in
	 * stone has no spell fog (the dusk fog stays).
	 */
	@GameTest(maxTicks = 200)
	public void aFogSpellStaysOutside(GameTestHelper helper) {
		helper.assertTrue(FogLimits.skyFactor(15) == 1.0 && FogLimits.skyFactor(10) == 1.0 && FogLimits.skyFactor(4) == 0.0 && FogLimits.skyFactor(0) == 0.0
				&& FogLimits.skyFactor(-3) == 0.0 && FogLimits.skyFactor(7) == 0.5 && Math.abs(FogLimits.skyFactor(9) - 5.0 / 6.0) < 1.0E-12,
				"sky factors");
		for (int light = 0; light < 15; light++) {
			helper.assertTrue(FogLimits.skyFactor(light) <= FogLimits.skyFactor(light + 1), "the sky factor falls at " + light);
		}
		ServerLevel level = helper.getLevel();
		for (int x = 0; x <= 4; x++) {
			for (int y = 1; y <= 5; y++) {
				for (int z = 0; z <= 4; z++) {
					boolean inside = x >= 1 && x <= 3 && y >= 2 && y <= 4 && z >= 1 && z <= 3;
					helper.setBlock(x, y, z, inside ? Blocks.AIR : Blocks.STONE);
				}
			}
		}
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		Vec3 feet = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
		player.snapTo(feet.x, feet.y, feet.z, 0.0F, 0.0F);
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		MinecraftServer server = level.getServer();
		helper.succeedWhen(() -> {
			helper.assertTrue(level.getBrightness(LightLayer.SKY, eyes) <= FogLimits.SKY_NONE, "sky light in the box " + level.getBrightness(LightLayer.SKY, eyes));
			HerobrineState state = HerobrineState.get(server);
			HerobrineState.Effects before = state.effects();
			try {
				long clock = level.getDefaultClockTime();
				FogSpell spell = new FogSpell(clock - 3_000, clock + 6_000, 0.8F, false);
				ClientEffects.setFogSpell(server, Optional.of(spell));
				FogLimits.Result inside = FogLimits.of(player);
				FogLimits.Result noSpell = FogLimits.of(player.requestedViewDistance(), server.getPlayerList().getViewDistance(), before.duskFogLevel(), clock,
						FogLimits.shape(), 0.0);
				FogLimits.Result outside = FogLimits.of(player.requestedViewDistance(), server.getPlayerList().getViewDistance(), before.duskFogLevel(), clock,
						Optional.of(spell));
				helper.assertTrue(inside.equals(noSpell) && outside.fogEnd() < inside.fogEnd(), "the spell reached into sealed stone: " + inside + " vs " + outside);
			} finally {
				ClientEffects.setFogSpell(server, before.fogSpell());
			}
		});
	}

	/** {@link ClientEffects#setFogSpell} stores the spell and keeps music and dusk; their setters keep the spell. Restores the live state. */
	@GameTest
	public void setFogSpellStoresAndKeepsTheOtherEffects(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		HerobrineState state = HerobrineState.get(server);
		HerobrineState.Effects before = state.effects();
		try {
			FogSpell spell = new FogSpell(11_500L, 23_500L, 0.5F, false);
			state.setEffects(new HerobrineState.Effects(true, 0.3F));
			ClientEffects.setFogSpell(server, Optional.of(spell));
			helper.assertTrue(state.effects().equals(new HerobrineState.Effects(true, 0.3F, Optional.of(spell))), "stored " + state.effects());
			ClientEffects.setDuskFog(server, 0.6F);
			ClientEffects.setMusicOff(server, false);
			helper.assertTrue(state.effects().equals(new HerobrineState.Effects(false, 0.6F, Optional.of(spell))), "a setter dropped the spell " + state.effects());
			ClientEffects.setFogSpell(server, Optional.empty());
			helper.assertTrue(state.effects().equals(new HerobrineState.Effects(false, 0.6F)), "cleared " + state.effects());
		} finally {
			state.setEffects(before);
		}
		helper.succeed();
	}

	/** Steps a run of nights at one stage; returns which were foggy. */
	static List<Boolean> nights(long seed, Stage stage, int count) {
		RandomSource random = RandomSource.create(seed);
		FogWeatherRules.History history = FogWeatherRules.History.START;
		List<Boolean> foggy = new ArrayList<>();
		for (int night = 0; night < count; night++) {
			Optional<FogSpell> spell = FogWeatherRules.night(random, 100 + night, stage, history, D);
			foggy.add(spell.isPresent());
			history = history.afterNight(spell.isPresent());
		}
		return foggy;
	}

	/** FogLimits with a spell: the amounts combine, D-071's distances, no spell changes nothing, the server form reads the stored spell. */
	@GameTest(maxTicks = SKY_WAIT_TICKS + 50)
	public void fogLimitsWithASpell(GameTestHelper helper) {
		FogLimits.Shape shape = FogLimits.Shape.DEFAULT;
		helper.assertTrue(FogLimits.combine(0.3, 0.0) == 0.3 && FogLimits.combine(0.0, 0.45) == 0.45 && Math.abs(FogLimits.combine(0.5, 0.5) - 0.75) < 1.0E-12
				&& FogLimits.combine(2.0, -1.0) == 1.0, "combine");
		// D-071: at a 12-chunk view a 0.45 spell ends the fog at about 75 blocks, 0.8 at about 37 (noon: no dusk fog).
		double light = FogLimits.of(12, 12, 0.0F, 6000L, shape, 0.45).fogEnd();
		double heavy = FogLimits.of(12, 12, 0.0F, 6000L, shape, 0.8).fogEnd();
		helper.assertTrue(Math.abs(light - 75) < 1.5 && Math.abs(heavy - 37) < 1.5, "spell fog ends " + light + " / " + heavy);

		FogSpell night = new FogSpell(FogWeatherRules.nightFrom(3), FogWeatherRules.nightUntil(3, true), 0.65F, false);
		for (long clock = 3 * DAY; clock < 5 * DAY; clock += 125) {
			for (float dusk : new float[] {0.0F, 0.15F, 0.7F}) {
				FogLimits.Result none = FogLimits.of(12, 10, dusk, clock, Optional.empty(), shape, D);
				FogLimits.Result old = FogLimits.of(12, 10, dusk, clock, shape);
				helper.assertTrue(none.equals(old), "no spell changed the fog at " + clock);
				FogLimits.Result with = FogLimits.of(12, 10, dusk, clock, Optional.of(night), shape, D);
				double amount = FogLimits.combine(dusk * FogLimits.duskWeight(clock, shape), night.amount(clock, D));
				helper.assertTrue(Math.abs(with.fogEnd() - FogLimits.fogEnd(with.renderLimit(), shape.duskMinFogBlocks(), amount)) < 1.0E-9
						&& with.fogEnd() <= old.fogEnd() + 1.0E-9 && with.renderLimit() == old.renderLimit(), "spell fog at " + clock + " dusk " + dusk);
			}
		}

		// The server form reads the stored spell on the player's level clock (set and restored within one tick), weighted
		// by the sky at the player's eyes. The light engine lights the fresh test area late under load (it once had no sky
		// by tick 22): wait for the open sky a while, but the check holds for whatever sky light there is (the pure
		// factor), so a slow light engine never fails it; a light that changes while it reads tries again next tick.
		helper.assertTrue(FogLimits.skyFactor(15) == 1.0 && FogLimits.skyFactor(FogLimits.SKY_FULL) == 1.0 && FogLimits.skyFactor(7) == 0.5
				&& FogLimits.skyFactor(FogLimits.SKY_NONE) == 0.0 && FogLimits.skyFactor(0) == 0.0, "the sky factor");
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
				long now = helper.getLevel().getDefaultClockTime();
				FogSpell current = new FogSpell(now - 5000, now + 5000, 0.8F, false);
				state.setEffects(new HerobrineState.Effects(before.musicOff(), 0.2F, Optional.of(current)));
				FogLimits.Result live = FogLimits.of(player);
				helper.assertTrue(helper.getLevel().getBrightness(LightLayer.SKY, eyes) == sky, "the sky light changed while the fog was read");
				int view = player.requestedViewDistance();
				int serverView = server.getPlayerList().getViewDistance();
				FogLimits.Result pure = FogLimits.of(view, serverView, 0.2F, now, FogLimits.shape(), current.amount(now) * FogLimits.skyFactor(sky));
				FogLimits.Result clear = FogLimits.of(view, serverView, 0.2F, now);
				helper.assertTrue(live.equals(pure), "server form at sky light " + sky + ": " + live + " vs " + pure);
				if (sky >= FogLimits.SKY_FULL) {
					helper.assertTrue(live.equals(FogLimits.of(view, serverView, 0.2F, now, Optional.of(current))) && live.fogEnd() < clear.fogEnd(),
							"server form under open sky " + live + " / clear " + clear);
				}
			} finally {
				state.setEffects(before);
			}
		});
	}

	/** How long the server-form fog test waits for the fresh test area's open sky before checking at whatever light there is. */
	private static final int SKY_WAIT_TICKS = 150;
}
