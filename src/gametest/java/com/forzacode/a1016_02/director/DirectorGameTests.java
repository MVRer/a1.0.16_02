package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.DirectorTestSupport.playthroughs;
import static com.forzacode.a1016_02.director.DirectorTestSupport.rules;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.WorldProfile;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.item.JukeboxSongs;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;

/**
 * Director game tests. The pacing proofs replay fixed-seed 20 h playthroughs (every tempo, six seeds, the
 * synthetic deck) through the same {@link DirectorBrain} the live director runs, and check every limit
 * independently of {@link DirectorSim#check}. The soft-rate floors pool the scripted playthrough (registered deck)
 * over {@link DirectorApi#tuningSeeds()}. Only {@code liveRulesReadTheFlags} touches the shared world state, and
 * puts it back. The two-player tests are in {@link DirectorMultiplayerTests}.
 */
public class DirectorGameTests extends DirectorMultiplayerTests {

	@GameTest
	public void jukeboxMixinApplies(GameTestHelper helper) {
		// Nobody takes part in the test world, so nothing counts; this proves the hooks are woven in and harmless.
		BlockPos rel = new BlockPos(1, 1, 1);
		helper.setBlock(rel, Blocks.JUKEBOX);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(rel);
		helper.assertTrue(pos.getY() < ModConfig.pacing().disc13BelowY, "the test structure is not underground");
		JukeboxBlockEntity jukebox = (JukeboxBlockEntity) level.getBlockEntity(pos);
		Holder<JukeboxSong> thirteen = level.registryAccess().lookupOrThrow(Registries.JUKEBOX_SONG).getOrThrow(JukeboxSongs.THIRTEEN);
		jukebox.getSongPlayer().play(level, thirteen);
		helper.assertTrue(jukebox.getSongPlayer().isPlaying(), "disc 13 did not start");
		jukebox.getSongPlayer().stop(level, level.getBlockState(pos));
		helper.assertFalse(jukebox.getSongPlayer().isPlaying(), "disc 13 did not stop");
		boolean woven = Arrays.stream(JukeboxSongPlayer.class.getDeclaredMethods()).filter(m -> m.getName().contains("a1016$")).count() == 2;
		helper.assertTrue(woven, "the jukebox mixin is not applied");
		helper.succeed();
	}

	@GameTest
	public void liveRulesReadTheFlags(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		HerobrineState state = HerobrineState.get(server);
		DirectorImpl director = DirectorInit.director();
		String silence = "director:silence_until_day=999999";
		String pace = "director:pace_multiplier=2";
		boolean hadSilence = state.hasFlag(silence);
		boolean hadPace = state.hasFlag(pace);
		try {
			state.setFlag(silence, true);
			state.setFlag(pace, true);
			DirectorRules live = director.rules(server);
			helper.assertTrue(live.silenceUntilDay == 999_999 && live.paceMultiplier == 2, "live rules ignored the flags");
			String blocked = DirectorApi.snapshot(server, UUID.randomUUID()).blocked();
			helper.assertTrue(blocked != null && blocked.startsWith("silenced"), "snapshot: " + blocked);
			String lines = String.join("\n", director.debugLines(server));
			helper.assertTrue(lines.contains("silence until day 999999, pace x2.00"), "debug lines:\n" + lines);
		} finally {
			state.setFlag(silence, hadSilence);
			state.setFlag(pace, hadPace);
		}
		DirectorRules cleared = director.rules(server);
		helper.assertTrue(cleared.silenceUntilDay == DirectorFlags.NO_SILENCE && cleared.paceMultiplier == 1, "the flags outlived their removal");
		helper.succeed();
	}

	/** A Proximity run from tick 0, day 0 (every fit lands), with these flags on the rules. */
	static DirectorSim.Result flagged(Set<String> flags, double hours) {
		return flagged(flags, hours, 5);
	}

	static DirectorSim.Result flagged(Set<String> flags, double hours, long seed) {
		DirectorRules base = DirectorRules.from(new Pacing(), new DirectorConfig(),
				DirectorTestSupport.profile(Tempo.SLOW_BURN, Signature.CROSS_ROW, WorldProfile.FIXED_FRAGMENTS));
		DirectorRules rules = DirectorFlags.apply(base, DirectorFlags.parse(flags));
		DirectorSim.Params params = DirectorTestSupport.params(rules, seed, rules.attentionNeutral, hours);
		params.fitChance = 1;
		params.noSpotChance = 0;
		return DirectorSim.run(rules, SyntheticDeck.cards(), 1000, new DirectorMemory(), Stage.PROXIMITY, 0, new DirectorBrain.Clock(0, 0), params);
	}
}
