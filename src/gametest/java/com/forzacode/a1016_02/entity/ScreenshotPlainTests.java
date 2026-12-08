package com.forzacode.a1016_02.entity;

import java.util.Optional;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.atmosphere.Curves;
import com.forzacode.a1016_02.atmosphere.WeatherFog;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.ModConfig;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/**
 * FIX-PLAIN, from Mariano's playtest of v1.3: {@code /a1016 fire the_screenshot} answered FIRED and F2 saved a plain
 * picture, twice, on a clear Proximity night at 16 chunks. Two things kept him out. On the server, the arm was paused
 * all along: that in-game day (day 14) already had 12 sightings (the {@code /a1016 entity spawn} tries a few minutes
 * before), and nothing said so. On the client, a normal night's fog is too far out for the old band: the dusk fog at 16
 * chunks ends about 142 blocks out, 0.6 of it is 85, and in a 1080-pixel frame at 70 degrees he is 24 pixels tall only
 * up to about 80 blocks, so the band was empty and the arm waited forever. Now the band slides in to his reach, the
 * pause carries its reason, and an armed F2 that stays plain says why. The drawn fog here is atmosphere's own math on
 * vanilla's overworld fog, as {@code ClientAtmosphere.applyFog} draws it.
 */
public class ScreenshotPlainTests {
	private static final long DAY = 24000L;
	/**
	 * The fog the client draws for a dusk fog level at this time of day and render distance, no spell, no surge: vanilla's
	 * overworld fog (environmental 0 to 1024, the render-distance fog over the last tenth of the render distance) shaped
	 * by atmosphere's {@code WeatherFog.shape} with the dusk amount and its haze ({@code DuskLevel}: the level over
	 * {@code duskHazeFullLevel}, at most 1), as {@code ClientAtmosphere.applyFog} does once the level has eased in.
	 */
	static ScreenshotSpot.Fog drawnDuskFog(float level, long timeOfDay, int chunks) {
		AtmosphereConfig cfg = AtmosphereConfig.get();
		FogLimits.Shape shape = cfg.fogShape();
		double blocks = chunks * 16.0;
		double span = Math.clamp(blocks / 10.0, 4.0, 64.0);
		Curves.Fog f = new Curves.Fog().set(0.0, 1024.0, blocks - span, blocks, blocks, 2048.0);
		double presence = cfg.duskHazeFullLevel > 0.0 ? Math.min(1.0, level / cfg.duskHazeFullLevel) : 1.0;
		WeatherFog.shape(f, Curves.duskAmount(level, timeOfDay, shape), Curves.duskHaze(timeOfDay, shape) * presence, 0.0, 0.0, cfg);
		// The client hands the shader floats.
		return new ScreenshotSpot.Fog((float) f.environmentalStart, (float) f.environmentalEnd, (float) f.renderDistanceStart, (float) f.renderDistanceEnd);
	}

	/**
	 * The playtest's server side: 12 sightings on day 14 (the debug spawns), then {@code /a1016 fire the_screenshot}
	 * arms the player FIRED but paused, and the state carries why ("today (day 14) already had 12 sightings ... it waits
	 * for day 15"); a report that day is not taken; on day 15 the state says ready, with no reason. He being out says so
	 * too, and comes first.
	 */
	@GameTest
	public void aPausedArmSaysWhy(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer a = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ScreenshotGameTests.Hooks hooks = new ScreenshotGameTests.Hooks().with(a);
		hooks.fog = true;
		hooks.dayTicks = 14 * DAY + 12000;
		for (int i = 0; i < 12; i++) {
			hooks.data.recordSighting(i % 2 == 0 ? "between_trunks" : "cow", GlobalPos.of(Level.OVERWORLD, new BlockPos(i * 40, 64, 0)), 14);
		}
		TheScreenshot shot = new TheScreenshot(hooks);
		helper.assertTrue(shot.arm(a) == FireResult.FIRED, "the arm");
		ScreenshotStatePayload told = shot.told(a.getUUID()).orElseThrow();
		int max = ModConfig.pacing().sightingsPerDayMax;
		String expected = ScreenshotRules.paused(false, 14, 14, 12, max).orElseThrow();
		helper.assertTrue(!told.armed() && told.paused().equals(expected) && expected.contains("day 14") && expected.contains("12 sightings")
				&& expected.contains("day 15"), "told " + told);
		helper.assertTrue(shot.paused(server).equals(Optional.of(expected)), "the command's reason: " + shot.paused(server));
		helper.assertTrue(TheScreenshot.describe(told).startsWith("paused: today (day 14)"), "described: " + TheScreenshot.describe(told));
		helper.assertTrue(ScreenshotRules.plainLine("paused by the server: " + told.paused()).startsWith("[a1016] screenshot armed but plain: paused"),
				"the client's line");
		hooks.out = true;
		shot.check(server);
		helper.assertTrue(shot.told(a.getUUID()).map(s -> s.paused().startsWith("he is out")).orElse(false), "he is out first: " + shot.told(a.getUUID()));
		hooks.out = false;
		helper.assertTrue(shot.report(a) == TheScreenshot.Report.IGNORED && !hooks.data.screenshotTaken(), "a report on day 14 was taken");

		TheScreenshot next = new TheScreenshot(hooks);
		next.arm(a);
		hooks.dayTicks = 15 * DAY + 100;
		next.check(server);
		ScreenshotStatePayload ready = next.told(a.getUUID()).orElseThrow();
		helper.assertTrue(ready.armed() && ready.paused().isEmpty() && TheScreenshot.describe(ready).startsWith("ready"), "day 15: " + ready);
		helper.assertTrue(ScreenshotRules.paused(false, 15, 14, 12, max).isEmpty() && ScreenshotRules.paused(false, 14, 14, 0, max).isEmpty(),
				"a day with room is paused");
		helper.assertTrue(ScreenshotRules.plainLine("").equals(ScreenshotRules.PLAIN + "no reason given"), "an empty reason");
		helper.succeed();
	}

}
