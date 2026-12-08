package com.forzacode.a1016_02.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.FogWeatherRules;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.director.DirectorApi;
import com.forzacode.a1016_02.director.DirectorData;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Game tests of the debug workstream: the scripted playthrough (20 h, every tempo, every hard 4b limit asserted,
 * the rates only reported), the limit checks themselves, and the dev overlay's text, payload and read-only snapshot.
 */
public class DebugGameTests {
	/**
	 * The overlay's fog row (D-071) is the world's spell as /a1016 fog names it: none, or its level, from and until on
	 * the clock, the fog it gives now and "quiet"; the ladder row (D-072) is every participant's rung, the viewer's
	 * marked.
	 */
	@GameTest
	public void overlayFogAndLadderRows(GameTestHelper helper) {
		FogWeatherRules.Settings d = FogWeatherRules.Settings.DEFAULT;
		long day = 24_000L;
		helper.assertTrue(DebugOverlay.fog(Optional.empty(), 5 * day, d).equals("none"), "no spell: " + DebugOverlay.fog(Optional.empty(), 5 * day, d));
		FogSpell night = new FogSpell(4 * day + 11_500, 5 * day + 5_500, 0.65F, false);
		String full = DebugOverlay.fog(Optional.of(night), 4 * day + 18_000, d);
		helper.assertTrue(full.equals("level 0.65, day 4 11500 to day 5 5500 | fog now 0.65"), "a full fog night with its morning: " + full);
		String before = DebugOverlay.fog(Optional.of(night), 4 * day + 10_000, d);
		helper.assertTrue(before.endsWith("fog now 0.00"), "a spell not started yet gives no fog: " + before);
		String quiet = DebugOverlay.fog(Optional.of(new FogSpell(night.fromClock(), night.untilClock(), 0.65F, true)), 4 * day + 18_000, d);
		helper.assertTrue(quiet.endsWith(" | quiet"), "a quiet spell: " + quiet);
		helper.assertTrue(DebugOverlay.ladder(List.of()).equals("nobody taking part"), "nobody: " + DebugOverlay.ladder(List.of()));
		String ladder = DebugOverlay.ladder(List.of(new DebugOverlay.Rung("Ben", false, 3), new DebugOverlay.Rung("Ana", true, 0)));
		helper.assertTrue(ladder.equals("Ben rung 3, Ana rung 0 (you)"), "the ladder row: " + ladder);
		// Live: nobody takes part on the test server.
		MinecraftServer server = helper.getLevel().getServer();
		helper.assertTrue(DebugOverlay.ladder(server, UUID.randomUUID()).equals("nobody taking part"), "live ladder " + DebugOverlay.ladder(server, UUID.randomUUID()));
		helper.succeed();
	}

	/**
	 * v1.3's overlay rows (INT-2): the blind row is every participant's blind moment (D-077, server ticks and seconds)
	 * and the newest echo or blind card that fired for them (D-076), the viewer's marked; the screenshot row (D-078) is
	 * who is armed, with the in-game days left and whether their arm is paused or has fog, and the day it happened.
	 */
	@GameTest
	public void overlayBlindAndScreenshotRows(GameTestHelper helper) {
		long hour = 72_000;
		helper.assertTrue(DebugOverlay.blind(List.of(), hour).equals("nobody taking part"), "nobody: " + DebugOverlay.blind(List.of(), hour));
		String blind = DebugOverlay.blind(List.of(new DebugOverlay.Blind("Ana", false, 0, "echo_mining", 12 * 1_200),
				new DebugOverlay.Blind("Ben", true, 31, null, 0)), hour);
		helper.assertTrue(blind.equals("Ana not blind, last echo_mining 12m00s ago | Ben (you) blind 31t (1.6 s)"), "the blind row: " + blind);
		helper.assertTrue(DebugOverlay.echoOrBlind("echo_mining") && DebugOverlay.echoOrBlind("echo_door") && DebugOverlay.echoOrBlind("blind_step")
				&& DebugOverlay.echoOrBlind("blind_torch") && DebugOverlay.echoOrBlind("blind_door") && !DebugOverlay.echoOrBlind("chest_opens")
				&& !DebugOverlay.echoOrBlind("steps_behind_once"), "the echo and blind cards");
		helper.assertTrue(DebugOverlay.screenshot(List.of(), -1, null).equals("not armed"), "nobody armed: " + DebugOverlay.screenshot(List.of(), -1, null));
		String shot = DebugOverlay.screenshot(List.of(new DebugOverlay.ShotArm("Ana", 12_000, true, true), new DebugOverlay.ShotArm("Ben", 48_000, false, false)),
				-1, null);
		helper.assertTrue(shot.equals("armed: Ana (0.50 d left, paused), Ben (2.00 d left)"), "the screenshot row: " + shot);
		String taken = DebugOverlay.screenshot(List.of(), 12, "Ben");
		helper.assertTrue(taken.equals("not armed | taken day 12 by Ben"), "after the screenshot: " + taken);
		// Live: nobody takes part on the test server; the row reads the screenshot's state and changes nothing.
		MinecraftServer server = helper.getLevel().getServer();
		helper.assertTrue(DebugOverlay.blind(server, UUID.randomUUID(), hour).equals("nobody taking part"), "live blind " + DebugOverlay.blind(server, UUID.randomUUID(), hour));
		String live = DebugOverlay.screenshot(server);
		helper.assertTrue(live.startsWith("not armed") || live.startsWith("armed: "), "live screenshot " + live);
		helper.succeed();
	}

	@GameTest
	public void liveSnapshotOnlyReads(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		String memoryBefore = DirectorData.get(server).memory().toTag().toString();
		HerobrineState state = HerobrineState.get(server);
		// A viewer the director has never paced (nobody takes part on the test server): nothing is created for them.
		UUID viewer = UUID.randomUUID();
		DirectorApi.Snapshot snapshot = DirectorApi.snapshot(server, viewer);
		OverlayPayload payload = DebugOverlay.build(server, viewer);
		helper.assertTrue(snapshot.stage() == state.stage(), "snapshot stage " + snapshot.stage() + ", state " + state.stage());
		helper.assertTrue(!snapshot.participating() && snapshot.tension() == 0 && snapshot.sessionTicks() == -1, "a stranger's pacing: " + snapshot);
		helper.assertTrue(payload.on() && payload.rows().size() >= 10, "overlay rows " + payload.rows());
		helper.assertTrue(payload.rows().stream().noneMatch(row -> row.startsWith("error")), "overlay error " + payload.rows());
		helper.assertTrue(DirectorData.get(server).memory().find(viewer).isEmpty(), "the snapshot made a pacing for its viewer");
		helper.assertTrue(DirectorData.get(server).memory().toTag().toString().equals(memoryBefore), "the snapshot changed the director's memory");
		helper.assertTrue(state.tension(viewer) == 0, "the snapshot changed tension");
		helper.succeed();
	}

	/** A console that writes down what it is told (successes and failures alike). */
	private static CommandSource capture(List<String> said) {
		return new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				said.add(message.getString());
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
	}

	/**
	 * Why {@code ./gradlew runServer} answered "unexpected error" to every console line piped in through stdin, vanilla
	 * {@code stop} included (WIRE-1). A dedicated server makes each console line's source on its console thread as it
	 * reads the line ({@code createCommandSourceStack()}). Lines piped in at once are read while the server is still
	 * starting, before any level exists, so their source has no level, and vanilla's
	 * {@code Commands.executeCommandInContext} reads that level's game rules before running anything: every such line
	 * fails, whatever the command, before any mod code runs. The same lines read once the world is up run normally.
	 * Shown with a vanilla command beside ours, on a source made exactly as the console thread makes it then.
	 */
	@GameTest
	public void consoleLinesReadBeforeTheWorldLoadsFailInVanillaToo(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> said = new ArrayList<>();
		CommandSourceStack early = new CommandSourceStack(capture(said), Vec3.ZERO, Vec2.ZERO, null, LevelBasedPermissionSet.OWNER,
				Component.literal("Server"), server);
		CommandSourceStack late = server.createCommandSourceStack().withSource(capture(said));
		for (String command : List.of("list", "a1016 state")) {
			said.clear();
			server.getCommands().performPrefixedCommand(early, command);
			String before = String.join("\n", said);
			helper.assertTrue(before.contains("unexpected error"), "'" + command + "' read before the world loaded said:\n" + before);
			said.clear();
			server.getCommands().performPrefixedCommand(late, command);
			String after = String.join("\n", said);
			helper.assertTrue(!said.isEmpty() && !after.contains("unexpected error"), "'" + command + "' once the world is up said:\n" + after);
		}
		// What throws (vanilla logs it only at debug level): the missing level, read by Commands itself before any node runs.
		NullPointerException thrown = null;
		try {
			Commands.executeCommandInContext(early, context -> {
			});
		} catch (NullPointerException e) {
			thrown = e;
		}
		helper.assertTrue(thrown != null && thrown.getStackTrace()[0].getClassName().equals(Commands.class.getName())
				&& thrown.getStackTrace()[0].getMethodName().equals("executeCommandInContext"), "not vanilla's missing level: " + thrown);
		StackTraceElement[] trace = thrown.getStackTrace();
		A1016_02.LOGGER.info("[a1016] a console line read before the world loads: {} at {}, {}", thrown.getMessage(), trace[0], trace[1]);
		helper.succeed();
	}

	/**
	 * D-062.9 from the console with nobody taking part (the game test server): the read-only commands show the world
	 * part, the ones that act on a player say nobody takes part instead of failing, and every form with a player
	 * argument parses. Nothing here changes the world or the director (no timewarp, no fire lands).
	 */
	@GameTest
	public void consoleCommandsActOnTheFirstParticipantOrSaySoWhenNobodyTakesPart(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		List<String> said = new ArrayList<>();
		CommandSourceStack console = server.createCommandSourceStack().withSource(capture(said));
		String memoryBefore = DirectorData.get(server).memory().toTag().toString();
		for (String command : List.of("a1016 state", "a1016 director", "a1016 fire debug_ping", "a1016 fire debug_ping fake", "a1016 director tick",
				"a1016 director quiet clear")) {
			said.clear();
			server.getCommands().performPrefixedCommand(console, command);
			String text = String.join("\n", said);
			helper.assertTrue(!said.isEmpty() && !text.contains("unexpected error"), "'" + command + "' said:\n" + text);
			if (command.contains("fire") || command.contains("tick")) {
				helper.assertTrue(text.contains("nobody takes part right now"), "'" + command + "' did not say nobody takes part:\n" + text);
			}
			if (command.equals("a1016 state") || command.equals("a1016 director")) {
				helper.assertTrue(text.contains("director: world stage clock"), "'" + command + "' lacks the world part:\n" + text);
			}
		}
		helper.assertTrue(DirectorData.get(server).memory().toTag().toString().equals(memoryBefore), "a console command changed the director's memory");
		for (String command : List.of("a1016 fire debug_ping Ana", "a1016 fire debug_ping fake Ana", "a1016 director Ana", "a1016 director tick Ana",
				"a1016 director quiet clear Ana", "a1016 director sim 3 Ana", "a1016 director sim 3 synthetic telling 1.5 Ana", "a1016 director timewarp 2 Ana")) {
			var parse = server.getCommands().getDispatcher().parse(command, console);
			helper.assertTrue(parse.getExceptions().isEmpty() && !parse.getReader().canRead() && parse.getContext().getCommand() != null,
					"'" + command + "' does not parse: " + parse.getExceptions());
		}
		helper.succeed();
	}

}
