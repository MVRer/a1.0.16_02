package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.DirectorTestSupport.rules;

import java.util.List;
import java.util.UUID;

import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.director.DirectorTestSupport.PlayerEnv;
import com.forzacode.a1016_02.director.DirectorTestSupport.SharedStage;
import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Two-player director tests (MP-1, D-058 to D-062). Nobody takes part on the game test server and other tests run
 * beside these, so every test uses pure logic with its own players' UUIDs, memories and envs ({@link PlayerEnv},
 * {@link DirectorSim#runGroup}), or players of its own that never join the server. Nothing here touches the live
 * director's memory or the world's state. {@link DirectorGameTests} extends this.
 */
public class DirectorMultiplayerTests extends DirectorV13Tests {

	/** A player that never joins the server: only a position, a level and a game mode for the checks that read them. */
	private static final class Stranger extends ServerPlayer {
		Stranger(ServerLevel level, String name, Vec3 pos) {
			super(level.getServer(), level, new GameProfile(UUID.randomUUID(), name), ClientInformation.createDefault());
			GameType.SURVIVAL.updatePlayerAbilities(getAbilities());
			snapTo(pos, 0.0F, 0.0F);
		}

		@Override
		public GameType gameMode() {
			return GameType.SURVIVAL;
		}

		@Override
		public boolean isClientAuthoritative() {
			return false;
		}
	}

	// --- triggers: once per occasion, or per player ---

	/**
	 * Attention triggers count once per occasion, not once per witness: two players sleeping through one night are one
	 * SLEPT; one disc 13 jukebox is one DISC_13_UNDERGROUND however many hear it; daylight is one world tally.
	 * LOW_RENDER_DISTANCE is per player and once per session.
	 */
	@GameTest
	public void triggersCountOncePerOccasion(GameTestHelper helper) {
		WorldMemory world = new WorldMemory();
		// Ana lies down, then Ben the same night: one SLEPT, with or without the once-per-day rule.
		helper.assertTrue(DirectorTriggers.sleptRule(world, 5, false, true), "the first sleeper did not count");
		helper.assertFalse(DirectorTriggers.sleptRule(world, 5, true, true), "the second sleeper of the night counted");
		helper.assertFalse(DirectorTriggers.sleptRule(world, 5, false, true), "the same night counted twice");
		WorldMemory loose = new WorldMemory();
		helper.assertTrue(DirectorTriggers.sleptRule(loose, 5, false, false) && !DirectorTriggers.sleptRule(loose, 5, true, false),
				"without once-per-day, joining someone already asleep is still the same sleep");
		helper.assertTrue(DirectorTriggers.sleptRule(world, 6, false, true), "the next night did not count");

		// One jukebox start: one count, then the world cooldown, whoever hears it.
		long cooldown = 12_000;
		helper.assertTrue(DirectorTriggers.disc13Rule(world, 100_000, true, cooldown), "disc 13 heard did not count");
		helper.assertFalse(DirectorTriggers.disc13Rule(world, 100_000 + cooldown - 1, true, cooldown), "a second jukebox inside the cooldown counted");
		helper.assertFalse(DirectorTriggers.disc13Rule(world, 200_000, false, cooldown), "disc 13 nobody heard counted");
		helper.assertTrue(DirectorTriggers.disc13Rule(world, 200_000, true, cooldown), "disc 13 after the cooldown did not count");

		// Earshot: anyone alive, in that level, close enough; never per listener.
		ServerLevel level = helper.getLevel();
		BlockPos jukebox = helper.absolutePos(new BlockPos(1, 1, 1));
		Stranger near = new Stranger(level, "near", Vec3.atCenterOf(jukebox).add(3, 0, 0));
		Stranger alsoNear = new Stranger(level, "alsoNear", Vec3.atCenterOf(jukebox).add(0, 0, 5));
		Stranger far = new Stranger(level, "far", Vec3.atCenterOf(jukebox).add(200, 0, 0));
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);
		helper.assertTrue(DirectorTriggers.anyoneInEarshot(List.of(near, alsoNear), level, jukebox, 64), "two listeners: nobody heard it");
		helper.assertFalse(DirectorTriggers.anyoneInEarshot(List.of(far), level, jukebox, 64), "heard from 200 blocks");
		if (nether != null) {
			Stranger elsewhere = new Stranger(nether, "elsewhere", Vec3.atCenterOf(jukebox));
			helper.assertFalse(DirectorTriggers.anyoneInEarshot(List.of(elsewhere), level, jukebox, 64), "heard from another dimension");
		}
		alsoNear.setHealth(0.0F);
		helper.assertFalse(DirectorTriggers.anyoneInEarshot(List.of(alsoNear, far), level, jukebox, 64), "a dead player heard it");

		// Daylight: the world tally moves once per world step, however many are in the open.
		WorldMemory sunny = new WorldMemory();
		int counts = 0;
		for (int i = 0; i < 40; i++) {
			counts += DirectorTriggers.daylightRule(sunny, true, 600, 12_000) ? 1 : 0;
		}
		helper.assertTrue(counts == 2, "daylight counted " + counts + " times in 40 world steps of 600 ticks");

		// Low render distance: Ana's own, once per session; Ben's normal view never counts; a new session counts again.
		PacingMemory ana = new PacingMemory();
		PacingMemory ben = new PacingMemory();
		int anaCounts = 0;
		int benCounts = 0;
		for (int i = 0; i < 100; i++) {
			anaCounts += DirectorTriggers.lowRenderRule(ana, true, 600, 12_000) ? 1 : 0;
			benCounts += DirectorTriggers.lowRenderRule(ben, false, 600, 12_000) ? 1 : 0;
		}
		helper.assertTrue(anaCounts == 1 && benCounts == 0, "low render counted " + anaCounts + " for Ana, " + benCounts + " for Ben");
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		new DirectorBrain(rules, List.of(), 10).onJoin(new WorldMemory(), ana, new DirectorBrain.Clock(0, 0), new PlayerEnv(new SharedStage(Stage.ALONE)),
				RandomSource.create(1), DirectorBrain.Recorder.NONE);
		for (int i = 0; i < 20; i++) {
			anaCounts += DirectorTriggers.lowRenderRule(ana, true, 600, 12_000) ? 1 : 0;
		}
		helper.assertTrue(anaCounts == 2, "a new session did not count again: " + anaCounts);

		// OBEYED_AFTER_STOP is the group's: anyone's telling starts the wait over for everyone.
		HerobrineState state = new HerobrineState();
		state.setStopFired(true);
		WorldMemory obey = new WorldMemory();
		helper.assertFalse(DirectorTriggers.obeyRule(state, obey, 10, 3), "fired the day Stop. was seen");
		new DirectorBrain(rules, List.of(), 10).onTelling(obey, new DirectorBrain.Clock(0, 12 * DirectorBrain.DAY_TICKS), new PlayerEnv(
				new SharedStage(Stage.TELLING)), false, DirectorBrain.Recorder.NONE);
		helper.assertFalse(DirectorTriggers.obeyRule(state, obey, 14, 3), "someone told on day 12, yet day 14 counted as obeying");
		helper.assertTrue(DirectorTriggers.obeyRule(state, obey, 15, 3), "three quiet days after the telling did not count");
		helper.succeed();
	}
}
