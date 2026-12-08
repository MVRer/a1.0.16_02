package com.forzacode.a1016_02.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;

import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FireContext;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.Stage;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;

/**
 * The screenshot (D-078), what the game tests reach: the card and its gates, arming and disarming (the time, leaving,
 * pausing, the fog flag and the weather's fog end, one arm at a time, the story's end), the report (once per world, the
 * day, everyone disarmed, only from a ready arm), the record through a save, the payloads, the client's conditions
 * (weather fog only), and the spot's pure math (the fog band with every sighting's floor and cap, his height in the
 * saved image, past the visible fog start, off the middle, inside the frame, ground or none) with the level's ground
 * and sight rules. The frame itself (him in the PNG, never on the screen, the clean frame after it) is the client's:
 * see the dev client check list in the report. Each test makes its own {@link TheScreenshot} on its own {@link Hooks}
 * (a fresh {@link EntityData}, a stage, a clock, the story's end, the players online and a recorder of what was sent),
 * so nothing here reads or changes the shared test server's story. {@link EntityGameTests} extends this (through
 * {@link TwoPlayerFigureGameTests}).
 */
public class ScreenshotGameTests {
	private static final long DAY = 24000L;

	/** What a test's screenshot reads, and every state it sent, in order. */
	static final class Hooks implements TheScreenshot.Hooks {
		record Sent(UUID player, ScreenshotStatePayload payload) {
		}

		final EntityData data = new EntityData();
		final Map<UUID, ServerPlayer> online = new HashMap<>();
		final List<Sent> sent = new ArrayList<>();
		Stage stage = Stage.TRACES;
		boolean lastMinute;
		boolean storyOver;
		boolean out;
		boolean fog;
		float fogEnd = FOG_END;
		boolean canSend = true;
		long dayTicks = 3 * DAY + 1000;

		Hooks with(ServerPlayer... players) {
			for (ServerPlayer player : players) {
				online.put(player.getUUID(), player);
			}
			return this;
		}

		List<ScreenshotStatePayload> to(ServerPlayer player) {
			return sent.stream().filter(s -> s.player().equals(player.getUUID())).map(Sent::payload).toList();
		}

		@Override
		public EntityData data(MinecraftServer server) {
			return data;
		}

		@Override
		public Stage stage(MinecraftServer server) {
			return stage;
		}

		@Override
		public boolean lastMinute(MinecraftServer server) {
			return lastMinute;
		}

		@Override
		public boolean storyOver(MinecraftServer server) {
			return storyOver;
		}

		@Override
		public boolean heIsOut(MinecraftServer server) {
			return out;
		}

		@Override
		public long dayTicks(MinecraftServer server) {
			return dayTicks;
		}

		@Override
		public Optional<ServerPlayer> online(MinecraftServer server, UUID player) {
			return Optional.ofNullable(online.get(player));
		}

		@Override
		public boolean fogOn(ServerPlayer player) {
			return fog;
		}

		@Override
		public float weatherFogEnd(ServerPlayer player) {
			return fogEnd;
		}

		@Override
		public boolean send(ServerPlayer player, ScreenshotStatePayload payload) {
			if (!canSend) {
				return false;
			}
			sent.add(new Sent(player.getUUID(), payload));
			return true;
		}
	}

	private static ServerPlayer mock(GameTestHelper helper) {
		return (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
	}

	private static FireResult fire(EventCard card, ServerPlayer player, ServerLevel level, boolean forced) {
		return card.fire(new FireContext(player, level, false, forced, RandomSource.create(5)));
	}

	/** The weather's fog end a test's hooks send unless it sets another. */
	private static final float FOG_END = 60.0F;

	/** What the client is told: ready or paused, the fog flag, the weather's fog end ({@link #FOG_END}) and the arm's number. */
	private static ScreenshotStatePayload told(boolean ready, boolean fog, int arm) {
		return new ScreenshotStatePayload(ready, fog, FOG_END, arm);
	}

	/** The first arm of a test's screenshot, ready, without fog. */
	private static final ScreenshotStatePayload READY = told(true, false, 1);

	// --- the card ---

	/**
	 * Firing arms the player's client (FIRED, the arm sent) and the card stops fitting, for them and for everyone else
	 * (one arm in the world at a time); it fits for nobody at Alone. A client that cannot take the payload is never
	 * armed (SKIPPED).
	 */
	@GameTest
	public void firingArmsThatPlayersClientOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer a = mock(helper);
		ServerPlayer b = mock(helper);
		Hooks hooks = new Hooks().with(a, b);
		hooks.fog = true;
		TheScreenshot shot = new TheScreenshot(hooks);
		ScreenshotCard card = new ScreenshotCard(shot);
		helper.assertTrue(card.contextFits(a, level), "the card does not fit A: " + shot.gate(a, level));
		helper.assertTrue(fire(card, a, level, false) == FireResult.FIRED, "the card did not fire");
		helper.assertTrue(shot.isArmed(a.getUUID()) && !shot.isArmed(b.getUUID()), "armed " + shot.armed());
		helper.assertTrue(hooks.to(a).equals(List.of(told(true, true, 1))) && hooks.to(b).isEmpty(), "sent " + hooks.sent);
		helper.assertTrue(shot.ticksLeft(level.getServer(), a.getUUID()) == EntityConfig.get().screenshotArmTicks()
				&& EntityConfig.get().screenshotArmTicks() == 2 * DAY, "the arm is not 2 in-game days: " + shot.ticksLeft(level.getServer(), a.getUUID()));
		helper.assertFalse(card.contextFits(a, level), "the card fits A again while armed");
		helper.assertTrue(shot.gate(b, level).orElse("").equals("someone is already armed"), "the card fits B while A is armed: " + shot.gate(b, level));
		helper.assertTrue(fire(card, b, level, false) == FireResult.SKIPPED && !shot.isArmed(b.getUUID()), "B was armed while A is");
		helper.assertTrue(card.fire(new FireContext(b, level, true, false, RandomSource.create(1))) == FireResult.SKIPPED, "a fake fired");

		hooks.stage = Stage.ALONE;
		shot.disarm(level.getServer(), a.getUUID());
		helper.assertFalse(card.contextFits(b, level), "the card fits in Alone");
		helper.assertTrue(fire(card, b, level, false) == FireResult.SKIPPED && !shot.isArmed(b.getUUID()), "the card armed B in Alone");

		Hooks deaf = new Hooks().with(a);
		deaf.canSend = false;
		TheScreenshot unheard = new TheScreenshot(deaf);
		helper.assertTrue(fire(new ScreenshotCard(unheard), a, level, false) == FireResult.SKIPPED && unheard.armed().isEmpty(),
				"a client that cannot take the payload was armed");
		helper.succeed();
	}

	/** The arm runs out after 2 in-game days (sleeping and timewarp count): the client is told, and the card fits again. */
	@GameTest
	public void theArmRunsOutAfterTwoInGameDays(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer a = mock(helper);
		Hooks hooks = new Hooks().with(a);
		TheScreenshot shot = new TheScreenshot(hooks);
		long from = hooks.dayTicks;
		helper.assertTrue(shot.arm(a) == FireResult.FIRED, "not armed");
		hooks.dayTicks = from + 2 * DAY - 1;
		shot.check(server);
		helper.assertTrue(shot.isArmed(a.getUUID()) && hooks.to(a).equals(List.of(READY)), "the arm ended early: " + hooks.sent);
		hooks.dayTicks = from + 2 * DAY;
		shot.check(server);
		helper.assertFalse(shot.isArmed(a.getUUID()), "the arm outlived 2 in-game days");
		helper.assertTrue(hooks.to(a).equals(List.of(READY, ScreenshotStatePayload.OFF)), "the client was not told: " + hooks.sent);
		helper.assertTrue(shot.gate(a, level).isEmpty(), "the card does not fit again: " + shot.gate(a, level));
		helper.assertTrue(hooks.data.screenshotTaken() == false, "running out recorded a screenshot");
		helper.succeed();
	}

	/** Leaving ends the arm (PARTICIPATION false, or gone from the server); turning spectator does, and that client is told. */
	@GameTest
	public void leavingOrSpectatingDisarms(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer a = mock(helper);
		ServerPlayer b = mock(helper);
		TwoPlayerFigureGameTests.TestPlayer c = new TwoPlayerFigureGameTests.TestPlayer(helper.getLevel(), GameType.SURVIVAL);
		Hooks hooks = new Hooks().with(a, b, c);
		TheScreenshot shot = new TheScreenshot(hooks);
		shot.arm(a);
		shot.onParticipation(server, b.getUUID(), false);
		shot.onParticipation(server, a.getUUID(), true);
		helper.assertTrue(shot.isArmed(a.getUUID()), "taking part, or someone else leaving, disarmed");
		shot.onParticipation(server, a.getUUID(), false);
		helper.assertFalse(shot.isArmed(a.getUUID()), "leaving kept the arm");

		shot.arm(b);
		hooks.online.remove(b.getUUID()); // gone without a PARTICIPATION event reaching us
		int sentBefore = hooks.sent.size();
		shot.check(server);
		helper.assertFalse(shot.isArmed(b.getUUID()), "a player gone from the server kept the arm");
		helper.assertTrue(hooks.sent.size() == sentBefore, "something was sent to a player who is gone");

		shot.arm(c);
		c.mode = GameType.SPECTATOR;
		shot.check(server);
		helper.assertFalse(shot.isArmed(c.getUUID()), "a spectator kept the arm");
		helper.assertTrue(hooks.to(c).getLast().equals(ScreenshotStatePayload.OFF), "the spectator's client was not told");
		helper.succeed();
	}

	/**
	 * While armed, the client is told again only when what it may do changes: paused while he is out, the fog flag, and
	 * the weather's fog end once it moved by more than 2 blocks. Nothing is sent when nothing changed.
	 */
	@GameTest
	public void theClientIsToldWhenHeIsOutOrTheFogChanges(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer a = mock(helper);
		Hooks hooks = new Hooks().with(a);
		TheScreenshot shot = new TheScreenshot(hooks);
		shot.arm(a);
		shot.check(server);
		helper.assertTrue(hooks.to(a).equals(List.of(READY)), "sent with nothing changed: " + hooks.sent);
		hooks.fog = true;
		shot.check(server);
		hooks.out = true;
		shot.check(server);
		shot.check(server);
		hooks.out = false;
		hooks.fog = false;
		shot.check(server);
		hooks.fogEnd = FOG_END + 1.9F;
		shot.check(server);
		hooks.fogEnd = FOG_END - 2.1F;
		shot.check(server);
		// The fog came, he went out (paused; nothing new on the second look), then he was gone with the fog; the fog end
		// moved 1.9 blocks (nothing sent), then 2.1 from what the client was told.
		List<ScreenshotStatePayload> told = hooks.to(a);
		ScreenshotStatePayload out = new ScreenshotStatePayload(false, true, FOG_END, 1, ScreenshotRules.paused(true, 3, -1, 0, 1).orElseThrow());
		helper.assertTrue(told.equals(List.of(READY, told(true, true, 1), out, READY, new ScreenshotStatePayload(true, false, FOG_END - 2.1F, 1))),
				"told " + told);
		helper.assertTrue(shot.isArmed(a.getUUID()), "a pause ended the arm");
		helper.assertTrue(shot.gate(a, helper.getLevel()).orElse("").equals("someone is already armed"), "a paused arm can be armed again");
		helper.succeed();
	}

	/**
	 * The story holds no screenshot during Ending D's last minute and once it is over or quiet for good: every arm ends
	 * at the next look (its client told), the gate refuses everyone, and even a debug arm is SKIPPED.
	 */
	@GameTest
	public void everyArmEndsWithTheStory(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer a = mock(helper);
		ServerPlayer b = mock(helper);
		for (boolean lastMinute : new boolean[] {true, false}) {
			Hooks hooks = new Hooks().with(a, b);
			TheScreenshot shot = new TheScreenshot(hooks);
			ScreenshotCard card = new ScreenshotCard(shot);
			helper.assertTrue(fire(card, a, level, false) == FireResult.FIRED, "not armed");
			hooks.lastMinute = lastMinute;
			hooks.storyOver = !lastMinute;
			String why = lastMinute ? "Ending D's last minute" : "the story is over";
			shot.check(server);
			helper.assertTrue(shot.armed().isEmpty() && hooks.to(a).getLast().equals(ScreenshotStatePayload.OFF), why + ": the arm stayed, told " + hooks.sent);
			helper.assertTrue(shot.gate(b, level).orElse("").equals(why), why + ": the gate says " + shot.gate(b, level));
			helper.assertTrue(fire(card, b, level, true) == FireResult.SKIPPED && shot.armed().isEmpty(), why + ": a debug fire armed");
			helper.assertTrue(shot.report(a) == TheScreenshot.Report.IGNORED && !hooks.data.screenshotTaken(), why + ": a report counted");
		}
		helper.succeed();
	}

	/**
	 * One arm in the world at a time: a debug arm for B ends A's (A's client told), with a new arm number; a report
	 * from A is then ignored.
	 */
	@GameTest
	public void aDebugArmEndsTheArmBefore(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer a = mock(helper);
		ServerPlayer b = mock(helper);
		Hooks hooks = new Hooks().with(a, b);
		TheScreenshot shot = new TheScreenshot(hooks);
		ScreenshotCard card = new ScreenshotCard(shot);
		helper.assertTrue(fire(card, a, level, false) == FireResult.FIRED, "A not armed");
		helper.assertTrue(fire(card, b, level, true) == FireResult.FIRED, "the debug arm for B");
		helper.assertTrue(shot.armed().equals(List.of(b.getUUID())), "armed " + shot.armed());
		helper.assertTrue(hooks.to(a).equals(List.of(READY, ScreenshotStatePayload.OFF)) && hooks.to(b).equals(List.of(told(true, false, 2))),
				"sent " + hooks.sent);
		helper.assertTrue(shot.report(a) == TheScreenshot.Report.IGNORED && !hooks.data.screenshotTaken(), "A's report counted");
		helper.assertTrue(shot.report(b) == TheScreenshot.Report.RECORDED, "B's report");
		helper.succeed();
	}

	/**
	 * The report: from a player who is not armed it is ignored; from an armed one it records the world's screenshot
	 * (the day, the player), counts the day as a sighting (no other sighting that day), and disarms everyone. Then the
	 * card fits for nobody; a debug fire arms again, and its report keeps the first record.
	 */
	@GameTest
	public void theReportRecordsOncePerWorldAndDisarmsEveryone(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer a = mock(helper);
		ServerPlayer b = mock(helper);
		ServerPlayer stranger = mock(helper);
		Hooks hooks = new Hooks().with(a, b, stranger);
		TheScreenshot shot = new TheScreenshot(hooks);
		ScreenshotCard card = new ScreenshotCard(shot);
		long today = hooks.dayTicks / DAY;
		helper.assertTrue(fire(card, b, level, false) == FireResult.FIRED, "not armed");
		helper.assertTrue(shot.report(stranger) == TheScreenshot.Report.IGNORED, "a report from a client that was not armed counted");
		helper.assertFalse(hooks.data.screenshotTaken(), "an unarmed report recorded the screenshot");
		helper.assertTrue(hooks.data.dayAllows(today, 1), "an unarmed report counted the day");
		helper.assertTrue(shot.isArmed(b.getUUID()), "an unarmed report disarmed someone");

		helper.assertTrue(shot.report(b) == TheScreenshot.Report.RECORDED, "B's report was not recorded");
		helper.assertTrue(hooks.data.screenshotTaken() && hooks.data.screenshotDay() == today && hooks.data.screenshotBy().equals(Optional.of(b.getUUID())),
				"recorded day " + hooks.data.screenshotDay() + " by " + hooks.data.screenshotBy());
		helper.assertFalse(hooks.data.dayAllows(today, 1), "the screenshot did not count as the day's sighting");
		helper.assertTrue(hooks.data.dayAllows(today + 1, 1), "it counted for the next day");
		helper.assertTrue(hooks.data.lastPos() == null && hooks.data.lastVariant().isEmpty() && hooks.data.sightings() == 0,
				"it counted for the place or the variant rule");
		helper.assertTrue(shot.armed().isEmpty(), "someone is still armed: " + shot.armed());
		helper.assertTrue(hooks.to(b).getLast().equals(ScreenshotStatePayload.OFF), "B was not told: " + hooks.sent);
		helper.assertTrue(shot.report(b) == TheScreenshot.Report.IGNORED, "a second report from B counted");
		helper.assertTrue(shot.gate(a, level).orElse("").contains("already happened") && shot.gate(stranger, level).orElse("").contains("already happened"),
				"the card fits again after the world's screenshot");
		helper.assertTrue(fire(card, a, level, false) == FireResult.SKIPPED, "a real fire armed again");

		helper.assertTrue(fire(card, a, level, true) == FireResult.FIRED && shot.isArmed(a.getUUID()), "a debug fire did not arm");
		hooks.dayTicks += DAY + 500; // a later day, the arm still running
		helper.assertTrue(shot.report(a) == TheScreenshot.Report.ALREADY_RECORDED, "the debug arm's report");
		helper.assertTrue(hooks.data.screenshotDay() == today && hooks.data.screenshotBy().equals(Optional.of(b.getUUID())), "the first record changed");
		helper.assertTrue(shot.armed().isEmpty(), "the debug arm stayed");
		helper.succeed();
	}

	// --- the client's conditions and the fog flag ---

	// --- the spot ---

	/**
	 * The level's ground: on a stone floor, his feet on it; on a snow layer, on the snow; never on water, under leaves,
	 * on a fence; and sight is blocked by stone and leaves, not by glass.
	 */
	@GameTest(skyAccess = true)
	public void theGroundIsTheTerrainAndSightIsTheView(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
			}
		}
		helper.setBlock(1, 1, 1, Blocks.WATER);
		helper.setBlock(2, 2, 2, Blocks.OAK_LEAVES); // where his head would be
		helper.setBlock(6, 3, 6, Blocks.OAK_LEAVES); // over his head: fine
		helper.setBlock(3, 1, 3, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
		helper.setBlock(4, 1, 4, Blocks.OAK_FENCE);
		BlockPos origin = helper.absolutePos(BlockPos.ZERO);
		int floorTop = origin.getY() + 1;
		OptionalDouble stone = ScreenshotSpot.feetY(level, origin.getX() + 6, origin.getZ() + 6);
		helper.assertTrue(stone.isPresent() && stone.getAsDouble() == floorTop, "on stone: " + stone + ", expected " + floorTop);
		helper.assertTrue(ScreenshotSpot.feetY(level, origin.getX() + 1, origin.getZ() + 1).isEmpty(), "he stands on water");
		helper.assertTrue(ScreenshotSpot.feetY(level, origin.getX() + 2, origin.getZ() + 2).isEmpty(), "he stands in leaves");
		OptionalDouble snow = ScreenshotSpot.feetY(level, origin.getX() + 3, origin.getZ() + 3);
		helper.assertTrue(snow.isPresent() && Math.abs(snow.getAsDouble() - (floorTop + 0.25)) < 1.0E-6, "on snow: " + snow);
		helper.assertTrue(ScreenshotSpot.feetY(level, origin.getX() + 4, origin.getZ() + 4).isEmpty(), "he stands on a fence");

		helper.setBlock(5, 1, 2, Blocks.STONE);
		helper.setBlock(5, 2, 2, Blocks.STONE);
		helper.setBlock(5, 1, 4, Blocks.GLASS);
		helper.setBlock(5, 2, 4, Blocks.GLASS);
		helper.setBlock(5, 1, 6, Blocks.OAK_LEAVES);
		helper.setBlock(5, 2, 6, Blocks.OAK_LEAVES);
		for (int z : new int[] {2, 4, 6}) {
			Vec3 from = helper.absoluteVec(new Vec3(3.5, 2.5, z + 0.5));
			Vec3 to = helper.absoluteVec(new Vec3(7.5, 2.5, z + 0.5));
			boolean clear = ScreenshotSpot.clear(level, from, to);
			helper.assertTrue(clear == (z == 4), "sight through " + level.getBlockState(helper.absolutePos(new BlockPos(5, 2, z))) + ": " + clear);
		}
		helper.assertTrue(ScreenshotSpot.clear(level, helper.absoluteVec(new Vec3(0.5, 3.5, 0.5)), helper.absoluteVec(new Vec3(7.5, 3.5, 0.5))),
				"open air blocks the view");
		helper.succeed();
	}
}
