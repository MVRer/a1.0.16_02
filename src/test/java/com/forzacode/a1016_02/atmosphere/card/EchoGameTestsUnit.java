package com.forzacode.a1016_02.atmosphere.card;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.core.PlayerAction;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link EchoGameTests} (no world needed). */
class EchoGameTestsUnit {
	/**
	 * R4: an instant break has no hit. In 26.3 a dig's first hit is the client's own, at the dig's start
	 * ({@code MultiPlayerGameMode.startDestroyBlock} calls {@code addBreakingBlockEffects(pos, dir, true)} only on the
	 * not-instant path), the rest the server's every 4 ticks while {@code isDestroyingBlock}; a creative break and an
	 * instant (instamined) survival break go straight to {@code destroyBlock}/{@code destroyAndAck}: no hit at all. Such a
	 * run is spaced by creative's 5-tick destroy delay (6-tick gaps) or by nothing (1 to 3 ticks), so the gap less
	 * {@link EchoMiningCard#LEAD} is 0 or less; {@link EchoMiningCard#digTicks} still gives every block at least 1 tick and
	 * so a hit before each break: a creative or instamined burst comes back with a hit per block that never happened
	 * (D-076: "the same number of hits and breaks").
	 */
	@Test
	void r4EchoMiningHitsAreVanillas() {
		Mc.mod();
		AtmosphereConfig cfg = AtmosphereConfig.get();
		ResourceKey<Level> here = Level.OVERWORLD;
		record Run(String what, BlockState state, int gap) {
		}
		for (Run run : List.of(new Run("stone broken in creative (6-tick gaps)", Blocks.STONE.defaultBlockState(), EchoMiningCard.LEAD),
				new Run("stone instamined (2-tick gaps)", Blocks.STONE.defaultBlockState(), 2))) {
			PlayerAction.Mining burst = EchoGameTests.burst(here, BlockPos.ZERO, List.of(run.state()), 1000, 1000 + run.gap(), 1000 + 2L * run.gap(), 1000 + 3L * run.gap());
			List<EchoCard.Beat> beats = EchoMiningCard.replay(burst.breaks(), cfg);
			SoundType type = run.state().getSoundType();
			long hits = beats.stream().filter(b -> b.sound().value() == type.getHitSound()).count();
			assertTrue(hits == 0, run.what() + ": the echo plays " + hits + " hits for 4 instant breaks (vanilla: none), at "
					+ beats.stream().filter(b -> b.sound().value() == type.getHitSound()).map(EchoCard.Beat::at).toList());
		}
	}

	/**
	 * R4: echo_door plays at vanilla's door volume (1: heard to 16 blocks, falling off linearly to nothing there) from a
	 * door up to 16 blocks away, so the far end of its band is silent: at 16 blocks the player hears 0% of it, at 14
	 * 12%. echo_mining's own check (theEchoCardsAreWhereD076PutsThem) holds its band inside its range; the door's band
	 * reaches the edge of its range.
	 */
	@Test
	void r4EchoDoorIsHeardAcrossItsBand() {
		AtmosphereConfig d = new AtmosphereConfig();
		double range = Math.max(d.echoDoorVolume, 1.0) * 16;
		double atFarEnd = 1.0 - d.echoDoorMaxDistance / range;
		assertTrue(range > d.echoDoorMaxDistance && atFarEnd >= 0.1, "the door echo at " + d.echoDoorMaxDistance + " blocks is heard at "
				+ Math.round(Math.max(0, atFarEnd) * 100) + "% (range " + range + ")");
	}
}
