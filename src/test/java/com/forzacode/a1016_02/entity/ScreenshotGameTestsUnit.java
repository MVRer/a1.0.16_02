package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link ScreenshotGameTests} (no world needed). */
class ScreenshotGameTestsUnit {
	private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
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

	/** The client's conditions for this camera, the plain case (overworld, no screen, in the air, first person, sky 15) changed by the test. */
	private static Optional<String> conditions(boolean overworld, boolean screen, boolean fluid, boolean firstPerson, int sky, boolean shaders,
			boolean blindOrDark, boolean fogOn, double drawn, double weather) {
		return ScreenshotRules.clientConditions(overworld, screen, fluid, firstPerson, sky, 10, shaders, blindOrDark, fogOn, drawn, weather);
	}

	private static final Vec3 EYE = new Vec3(0.5, 65.62, 0.5);

	private static final double FOG = 60.0;

	private static final ScreenshotSpot.Settings S = ScreenshotSpot.Settings.DEFAULT;

	/** Looking south (yaw 0) and level, a 70-degree 16:9 frame, saved 1080 pixels tall. */
	private static ScreenshotSpot.View view(float yaw, float pitch) {
		return view(yaw, pitch, 1080);
	}

	private static ScreenshotSpot.View view(float yaw, float pitch, int imageHeight) {
		return new ScreenshotSpot.View(EYE, yaw, pitch, 70.0, 16.0 / 9.0, imageHeight);
	}

	private static final ScreenshotSpot.Ground FLAT = (x, z) -> OptionalDouble.of(64.0);

	private static final ScreenshotSpot.Sight OPEN = (from, to) -> true;

	/** {@code the_screenshot} is registered: MINOR, Traces, SIGHTING, WATCHER like every sighting, no fake. */
	@Test
	void theScreenshotIsAMinorTracesSightingCard() {
		Mc.mod();
		Optional<EventCard> registered = CardRegistry.get(TheScreenshot.CARD_ID);
		assertTrue(registered.isPresent() && registered.get() instanceof ScreenshotCard, "the_screenshot is not registered");
		EventCard card = registered.get();
		assertTrue(card.tier() == Tier.MINOR && card.earliestStage() == Stage.TRACES, "tier " + card.tier() + ", from " + card.earliestStage());
		assertTrue(card.tags().equals(Set.of(CardTag.SIGHTING)) && card.habits().equals(Set.of(Habit.WATCHER)) && !card.hasFake(),
				"tags " + card.tags() + ", habits " + card.habits() + ", fake " + card.hasFake());
	}

	/**
	 * The gate: the overworld, from Traces, while the story goes on, once per world, nobody armed (one arm in the world
	 * at a time), alive and playing, not in Ending D's last minute.
	 */
	@Test
	void theGateFitsOnlyInTheOverworldFromTracesOncePerWorld() {
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, false, true, false, false, false).isEmpty(), "the plain case is refused");
		assertTrue(ScreenshotRules.gate(true, Stage.REMOVAL, false, false, true, false, false, false).isEmpty(), "Removal is refused");
		assertTrue(ScreenshotRules.gate(false, Stage.TRACES, false, false, true, false, false, false).orElse("").equals("not in the overworld"),
				"the Nether or the End fit");
		assertTrue(ScreenshotRules.gate(true, Stage.ALONE, false, false, true, false, false, false).orElse("").startsWith("before"), "Alone fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, true, false, true, false, false, false).orElse("").contains("already happened"),
				"a second screenshot in the world fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, true, true, false, false, false).orElse("").equals("someone is already armed"),
				"a second arm in the world fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, false, false, false, false, false).isPresent(), "a dead player fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, false, true, true, false, false).isPresent(), "a spectator fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, false, true, false, true, false).isPresent(), "Ending D's last minute fits");
		assertTrue(ScreenshotRules.gate(true, Stage.TRACES, false, false, true, false, false, true).orElse("").equals("the story is over"),
				"a world quiet for good fits");
	}

	/** The story is over for the screenshot once the world is quiet for good or an ending is done: each flag alone, and none. */
	@Test
	void theStoryIsOverWithEveryEndingsFlag() {
		assertFalse(ScreenshotRules.storyOver(flag -> false), "no flag ends the story");
		for (String flag : List.of("director:silence_forever", "ending:path=C", "ending:ended", "ending:d_complete")) {
			assertTrue(ScreenshotRules.storyOver(flag::equals), flag + " does not end the story");
		}
		assertFalse(ScreenshotRules.storyOver(flag -> flag.equals("ending:path=A") || flag.equals("ending:last_minute")),
				"a path under way or the last minute ends the story for good");
	}

	/** The world's screenshot survives a save; a file from before v1.3 loads without one. */
	@Test
	void theRecordSurvivesASave() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		EntityData data = new EntityData();
		UUID player = UUID.fromString("00000000-0000-0000-0000-00000000d078");
		data.recordGlimpse(4);
		Tag before = EntityData.CODEC.encodeStart(ops, data).getOrThrow();
		EntityData old = EntityData.CODEC.parse(ops, before).getOrThrow();
		assertTrue(!old.screenshotTaken() && old.screenshotDay() == -1 && old.screenshotBy().isEmpty() && old.glimpses() == 1,
				"a save without the screenshot");
		assertTrue(data.recordScreenshot(player, 7) && !data.recordScreenshot(UUID.randomUUID(), 9), "recorded twice");
		EntityData loaded = EntityData.CODEC.parse(ops, EntityData.CODEC.encodeStart(ops, data).getOrThrow()).getOrThrow();
		assertTrue(loaded.screenshotTaken() && loaded.screenshotDay() == 7 && loaded.screenshotBy().equals(Optional.of(player)),
				"loaded day " + loaded.screenshotDay() + " by " + loaded.screenshotBy());
		assertFalse(loaded.dayAllows(7, 1), "the loaded day count");
		loaded.forgetScreenshot();
		assertTrue(!loaded.screenshotTaken() && loaded.screenshotBy().isEmpty(), "reset kept the record");
	}

	@Test
	void thePayloadsRoundTrip() {
		for (boolean armed : new boolean[] {false, true}) {
			for (boolean fog : new boolean[] {false, true}) {
				for (float end : new float[] {0.0F, 37.5F, Float.NaN}) {
					ScreenshotStatePayload state = new ScreenshotStatePayload(armed, fog, end, armed ? 300 : 0);
					assertTrue(roundTrip(ScreenshotStatePayload.CODEC, state).equals(state), "state " + state);
				}
			}
		}
		assertTrue(roundTrip(ScreenshotTakenPayload.CODEC, ScreenshotTakenPayload.INSTANCE).equals(ScreenshotTakenPayload.INSTANCE), "taken");
		assertFalse(ScreenshotStatePayload.TYPE.id().equals(ScreenshotTakenPayload.TYPE.id()), "one id for both");
	}

	/**
	 * Weather fog only (D-078, FIX-SHOT): the server's fog flag on and the drawn fog no nearer than the weather's (a
	 * surge or an effect pulls it in), never the render distance alone, never Blindness, Darkness or a shaderpack; and
	 * the camera's own conditions.
	 */
	@Test
	void theClientConditions() {
		assertTrue(conditions(true, false, false, true, 15, false, false, true, 60.0, 60.0).isEmpty(), "a fog night refused");
		assertTrue(conditions(true, false, false, true, 10, false, false, true, 300.0, 300.0).isEmpty(), "sky 10, a thin dusk fog far out refused");
		assertTrue(conditions(true, false, false, true, 15, false, false, false, 90.0, 90.0).orElse("").equals("no fog weather"),
				"a short render distance alone passed");
		assertTrue(conditions(true, false, false, true, 15, false, false, true, 30.0, 60.0).orElse("").startsWith("the fog is pulled in"),
				"a surge passed");
		assertTrue(conditions(true, false, false, true, 15, false, false, true, 52.0, 60.0).isEmpty(), "the client's easing refused");
		assertTrue(conditions(true, false, false, true, 15, false, false, true, 60.0, Double.NaN).isPresent(), "an unknown weather fog end passed");
		assertTrue(conditions(true, false, false, true, 15, false, false, true, Double.NaN, 60.0).isPresent(), "an unknown drawn fog end passed");
		assertTrue(conditions(true, false, false, true, 15, false, true, true, 60.0, 60.0).orElse("").equals("Blindness or Darkness"),
				"Blindness or Darkness passed");
		assertTrue(conditions(true, false, false, true, 15, true, false, true, 60.0, 60.0).orElse("").equals("a shaderpack is in use"),
				"a shaderpack passed");
		assertTrue(conditions(false, false, false, true, 15, false, false, true, 60.0, 60.0).isPresent(), "the Nether passed");
		assertTrue(conditions(true, true, false, true, 15, false, false, true, 60.0, 60.0).isPresent(), "an open screen passed");
		assertTrue(conditions(true, false, true, true, 15, false, false, true, 60.0, 60.0).isPresent(), "under water passed");
		assertTrue(conditions(true, false, false, false, 15, false, false, true, 60.0, 60.0).isPresent(), "third person passed");
		assertTrue(conditions(true, false, false, true, 9, false, false, true, 60.0, 60.0).isPresent(), "sky light 9 passed");
		assertTrue(!ScreenshotRules.pulledIn(51.1, 60.0) && ScreenshotRules.pulledIn(50.9, 60.0), "the pulled-in share is not 0.85");
	}

	/** The fog flag: the dusk fog at its weight for the time, and a spell weighted by the sky at the eyes, as FogLimits combines them. */
	@Test
	void theFogIsOnWithADuskFogOrASpellOutside() {
		FogLimits.Shape shape = FogLimits.Shape.DEFAULT;
		double on = 0.1;
		double noon = ScreenshotRules.fogAmount(0.3F, 6000L, shape, 0.0, 15);
		double night = ScreenshotRules.fogAmount(0.3F, 18000L, shape, 0.0, 15);
		assertTrue(noon == 0.0 && !ScreenshotRules.fogOn(noon, on), "a dusk fog at noon: " + noon);
		assertTrue(Math.abs(night - 0.3F * FogLimits.duskWeight(18000L, shape)) < 1.0E-9 && ScreenshotRules.fogOn(night, on),
				"Traces' dusk fog at night: " + night);
		double spell = ScreenshotRules.fogAmount(0.0F, 6000L, shape, 0.5, 15);
		double cave = ScreenshotRules.fogAmount(0.0F, 6000L, shape, 0.5, 4);
		assertTrue(spell == 0.5 && ScreenshotRules.fogOn(spell, on), "a fog day outside: " + spell);
		assertTrue(cave == 0.0 && !ScreenshotRules.fogOn(cave, on), "a fog day in a cave: " + cave);
		double both = ScreenshotRules.fogAmount(0.3F, 18000L, shape, 0.5, 15);
		assertTrue(Math.abs(both - FogLimits.combine(night, 0.5)) < 1.0E-9, "dusk and spell together: " + both);
		assertFalse(ScreenshotRules.fogOn(0.05, on), "a trace of fog counts");
	}

	/** The plain projection: ahead is the middle, east is on the left looking south, up is up, behind is nowhere. */
	@Test
	void theViewProjectsAsTheCameraDoes() {
		ScreenshotSpot.View south = view(0.0F, 0.0F);
		ScreenshotSpot.Screen ahead = south.project(EYE.add(0, 0, 10));
		assertTrue(ahead != null && Math.abs(ahead.x() - 0.5) < 1.0E-9 && Math.abs(ahead.y() - 0.5) < 1.0E-9, "ahead: " + ahead);
		ScreenshotSpot.Screen east = south.project(EYE.add(3, 0, 10));
		ScreenshotSpot.Screen above = south.project(EYE.add(0, 3, 10));
		assertTrue(east != null && east.x() < 0.5 && above != null && above.y() < 0.5, "east " + east + ", above " + above);
		assertTrue(south.project(EYE.add(0, 0, -10)) == null, "behind the camera is in the frame");
		double tanV = Math.tan(Math.toRadians(35.0));
		ScreenshotSpot.Screen top = south.project(EYE.add(0, 10 * tanV, 10));
		assertTrue(top != null && Math.abs(top.y()) < 1.0E-6, "the top edge: " + top);
		ScreenshotSpot.View west = view(90.0F, 0.0F);
		assertTrue(west.forward().distanceTo(new Vec3(-1, 0, 0)) < 1.0E-9, "yaw 90 looks " + west.forward());
		ScreenshotSpot.View down = view(0.0F, 30.0F);
		ScreenshotSpot.Screen ground = down.project(EYE.add(0, -10 * Math.tan(Math.toRadians(30.0)), 10));
		assertTrue(ground != null && Math.abs(ground.y() - 0.5) < 1.0E-9, "looking 30 down, the ground ahead is not the middle: " + ground);
	}

	/**
	 * On flat ground he always stands in the fog band (0.6 to 0.75 of the fog end to his middle), off the middle (15 to
	 * 35% from an edge), feet and head inside the frame, on the ground, facing the camera; and on both sides over many
	 * screenshots.
	 */
	@Test
	void theSpotIsInTheFogBandAndOffTheMiddle() {
		Mc.boot();
		ScreenshotSpot.Ground flat = (x, z) -> OptionalDouble.of(64.0);
		boolean left = false;
		boolean right = false;
		for (float yaw : new float[] {0.0F, 37.0F, -120.0F, 180.0F}) {
			ScreenshotSpot.View v = view(yaw, 5.0F);
			for (int seed = 0; seed < 40; seed++) {
				Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(v, FOG, S, flat, OPEN, RandomSource.create(seed));
				assertTrue(spot.isPresent(), "no spot on flat ground, yaw " + yaw + " seed " + seed);
				ScreenshotSpot.Spot s = spot.get();
				Vec3 middle = s.feet().add(0, ScreenshotSpot.MIDDLE, 0);
				double d = middle.distanceTo(EYE);
				assertTrue(d >= 0.6 * FOG - 1.0E-6 && d <= 0.75 * FOG + 1.0E-6 && Math.abs(d - s.distance()) < 1.0E-9, "distance " + d);
				ScreenshotSpot.Screen m = v.project(middle);
				double fromEdge = Math.min(m.x(), 1.0 - m.x());
				assertTrue(fromEdge >= 0.15 - 1.0E-9 && fromEdge <= 0.35 + 1.0E-9 && Math.abs(m.x() - s.screenX()) < 1.0E-9, "screen x " + m.x());
				assertTrue(v.project(s.feet()).inside(S.frameMargin()) && v.project(s.feet().add(0, ScreenshotSpot.BODY_HEIGHT, 0)).inside(S.frameMargin()),
						"he is cut by the frame at " + s.feet());
				assertTrue(s.feet().y == 64.0 && s.feet().x == Math.floor(s.feet().x) + 0.5, "not on the ground at a block centre: " + s.feet());
				assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(s.yaw() - HimEntity.yawToward(s.feet(), EYE))) < 1.0E-3,
						"he does not face the camera: " + s.yaw());
				left |= m.x() < 0.5;
				right |= m.x() > 0.5;
			}
		}
		assertTrue(left && right, "always the same side: left " + left + ", right " + right);
	}

	/**
	 * Ground or none: no ground, ground only in the middle of the frame, nothing in sight, the sky in the whole frame, or
	 * no fog end: no spot. Ground only to the right: only right-side spots. A deep valley: measured to his middle in 3D.
	 */
	@Test
	void noGroundNoSpot() {
		Mc.boot();
		ScreenshotSpot.View south = view(0.0F, 5.0F);
		RandomSource random = RandomSource.create(3);
		assertTrue(ScreenshotSpot.find(south, FOG, S, (x, z) -> OptionalDouble.empty(), OPEN, random).isEmpty(), "a spot without ground");
		assertTrue(ScreenshotSpot.find(south, FOG, S, (x, z) -> OptionalDouble.of(64.0), (from, to) -> false, random).isEmpty(),
				"a spot nobody sees");
		assertTrue(ScreenshotSpot.find(view(0.0F, -80.0F), FOG, S, (x, z) -> OptionalDouble.of(64.0), OPEN, random).isEmpty(),
				"a spot while looking at the sky");
		assertTrue(ScreenshotSpot.find(south, Double.NaN, S, (x, z) -> OptionalDouble.of(64.0), OPEN, random).isEmpty(), "a spot without a fog end");
		// Looking south (+z), the frame's middle is the column x = 0; east (+x) is on the left.
		ScreenshotSpot.Ground middleOnly = (x, z) -> Math.abs(x + 0.5 - EYE.x) <= 2.0 ? OptionalDouble.of(64.0) : OptionalDouble.empty();
		assertTrue(ScreenshotSpot.find(south, FOG, S, middleOnly, OPEN, random).isEmpty(), "a spot in the middle of the frame");
		ScreenshotSpot.Ground westOnly = (x, z) -> x < -2 ? OptionalDouble.of(64.0) : OptionalDouble.empty();
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(south, FOG, S, westOnly, OPEN, RandomSource.create(seed));
			assertTrue(spot.isPresent() && spot.get().screenX() > 0.5, "west of the camera is not the right of the frame: " + spot);
		}
		ScreenshotSpot.Ground valley = (x, z) -> OptionalDouble.of(40.0);
		Optional<ScreenshotSpot.Spot> deep = ScreenshotSpot.find(view(0.0F, 25.0F), FOG, S, valley, OPEN, RandomSource.create(9));
		assertTrue(deep.isPresent(), "no spot in the valley below");
		double d = deep.get().feet().add(0, ScreenshotSpot.MIDDLE, 0).distanceTo(EYE);
		double flat = Math.hypot(deep.get().feet().x - EYE.x, deep.get().feet().z - EYE.z);
		assertTrue(d >= 0.6 * FOG - 1.0E-6 && d <= 0.75 * FOG + 1.0E-6 && flat < d - 1.0, "the valley spot is measured flat: 3D " + d + ", level " + flat);
	}

	@Test
	void theBandsAreInclusive() {
		ScreenshotSpot.Band band = ScreenshotSpot.band(view(0.0F, 0.0F), ScreenshotSpot.Fog.fromCamera(60.0), S);
		assertTrue(band.contains(36.0) && band.contains(45.0), "the band's ends: " + band);
		assertFalse(band.contains(35.9) || band.contains(45.1), "outside the band: " + band);
		assertTrue(ScreenshotSpot.offCentre(0.15, S) && ScreenshotSpot.offCentre(0.35, S) && ScreenshotSpot.offCentre(0.65, S)
				&& ScreenshotSpot.offCentre(0.85, S), "the edge bands' ends");
		assertFalse(ScreenshotSpot.offCentre(0.5, S) || ScreenshotSpot.offCentre(0.4, S) || ScreenshotSpot.offCentre(0.1, S)
				|| ScreenshotSpot.offCentre(0.9, S) || ScreenshotSpot.offCentre(-0.2, S) || ScreenshotSpot.offCentre(Double.NaN, S), "the middle or an edge");
		ScreenshotSpot.Settings odd = new ScreenshotSpot.Settings(0.9, 0.2, 0.4, 0.1, Double.NaN, 0, 50.0, 20.0, Double.NaN, 3.0);
		assertTrue(odd.farShare() >= odd.nearShare() && odd.edgeMax() >= odd.edgeMin() && odd.frameMargin() == 0.03 && odd.tries() == 1
				&& odd.maxDistance() == 50.0 && odd.minPixels() == 24.0 && odd.minFog() == 1.0, "settings not normalized: " + odd);
		ScreenshotSpot.Settings configured = EntityConfig.get().screenshotSpot();
		assertTrue(configured.equals(S), "the config's defaults are not D-078's: " + configured);
		assertTrue(S.minDistance() == EntityConfig.get().minDistance() && S.maxDistance() == EntityConfig.get().maxSpawnDistance,
				"the floor and cap are not every sighting's: " + S);
	}

	/**
	 * Never nearer than any sighting (minDistance 12) nor farther (maxSpawnDistance 192): a drawn fog ending at 5, 10 or
	 * 15 blocks has no spot; at 20 every spot is 12 or more away. A thin dusk fog at render distance 32 ends about 310
	 * out: at 1080 pixels he stands nearer, where he is still 24 pixels tall (never a speck), and in an image tall
	 * enough for him far out, never past 192 (FIX-PLAIN: the band ends at the cap and starts at 0.8 of it).
	 */
	@Test
	void theSpotKeepsEverySightingsFloorAndCap() {
		Mc.boot();
		ScreenshotSpot.View level = view(0.0F, 0.0F);
		for (double end : new double[] {5.0, 10.0, 15.0}) {
			assertTrue(ScreenshotSpot.band(level, ScreenshotSpot.Fog.fromCamera(end), S).isEmpty(), "a band inside the floor at fog end " + end);
		}
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(level, 20.0, S, FLAT, OPEN, RandomSource.create(seed));
			assertTrue(spot.map(s -> s.distance() >= S.minDistance() - 1.0E-9).orElse(true), "nearer than the floor: " + spot);
		}
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(level, 310.0, S, FLAT, OPEN, RandomSource.create(seed));
			assertTrue(spot.isPresent() && spot.get().pixels() >= S.minPixels() && spot.get().distance() < 0.6 * 310.0,
					"at 1080 pixels he is a speck or missing: " + spot);
		}
		ScreenshotSpot.View tall = view(0.0F, 0.0F, 4320);
		ScreenshotSpot.Band band = ScreenshotSpot.band(tall, ScreenshotSpot.Fog.fromCamera(310.0), S);
		assertTrue(Math.abs(band.near() - 0.8 * S.maxDistance()) < 1.0E-9 && band.far() == S.maxDistance(), "the band at 4320 pixels: " + band);
		boolean found = false;
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(tall, 310.0, S, FLAT, OPEN, RandomSource.create(seed));
			assertTrue(spot.map(s -> s.distance() <= S.maxDistance() + 1.0E-9 && s.pixels() >= S.minPixels()).orElse(true), "past the cap: " + spot);
			found |= spot.isPresent();
		}
		assertTrue(found, "no spot at 4320 pixels with a fog end of 310");
	}

	/**
	 * At least {@code screenshotMinPixels} (24) tall in the saved image: a fog end of 100 puts him 60 to 75 blocks out,
	 * too small in a 720-pixel image, so there he stands nearer (FIX-PLAIN: under 60 blocks, still 24 pixels, still in
	 * the fog), and in a 2160-pixel one every spot is 24 pixels or more, as projected.
	 */
	@Test
	void theSpotIsTallEnoughInTheSavedImage() {
		Mc.boot();
		ScreenshotSpot.View small = view(0.0F, 0.0F, 720);
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(small, 100.0, S, FLAT, OPEN, RandomSource.create(seed));
			assertTrue(spot.isPresent() && spot.get().distance() < 60.0 && small.pixelsTall(spot.get().feet()) >= S.minPixels()
					&& spot.get().fog() >= S.minFog(), "at 720 pixels: " + spot);
		}
		ScreenshotSpot.View big = view(15.0F, 3.0F, 2160);
		boolean found = false;
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(big, 100.0, S, FLAT, OPEN, RandomSource.create(seed));
			if (spot.isPresent()) {
				double pixels = big.pixelsTall(spot.get().feet());
				assertTrue(pixels >= S.minPixels() && Math.abs(pixels - spot.get().pixels()) < 1.0E-9, "only " + pixels + " pixels tall");
				found = true;
			}
		}
		assertTrue(found, "no spot at 2160 pixels");
	}

	/**
	 * Fogged: he stands past the visible fog start, the drawn fog covering at least {@code screenshotMinFog} (0.1) of him
	 * as the shader draws it (the environmental fog at the spherical distance, the render-distance fog at the
	 * cylindrical one, the larger counts). Vanilla's clear fog at 8 chunks (the render-distance fog from 115 to 128) has
	 * no spot: 0.6 to 0.75 of it is before its start. A fog night's has one, fogged.
	 */
	@Test
	void heStandsPastTheVisibleFogStart() {
		Mc.boot();
		ScreenshotSpot.Fog thin = new ScreenshotSpot.Fog(1000.0, 2000.0, 10.0, 20.0);
		assertTrue(Math.abs(thin.value(new Vec3(15.0, 0.0, 0.0)) - 0.5) < 1.0E-9 && Math.abs(thin.value(new Vec3(0.0, 15.0, 3.0)) - 0.5) < 1.0E-9
				&& thin.value(new Vec3(5.0, 0.0, 0.0)) == 0.0 && thin.value(new Vec3(25.0, 0.0, 0.0)) == 1.0, "the render-distance fog");
		assertTrue(Math.abs(ScreenshotSpot.Fog.fromCamera(60.0).value(new Vec3(0.0, 18.0, 24.0)) - 0.5) < 1.0E-9, "the spherical fog");

		ScreenshotSpot.View level = view(0.0F, 0.0F);
		ScreenshotSpot.Fog clear = new ScreenshotSpot.Fog(0.0, 1024.0, 115.2, 128.0);
		assertTrue(clear.visibleEnd() == 128.0 && clear.visibleStart() == 115.2, "the visible pair: " + clear);
		assertTrue(ScreenshotSpot.find(level, clear, S, FLAT, OPEN, RandomSource.create(2)).isEmpty(), "a spot before vanilla's fog start");
		ScreenshotSpot.Fog late = new ScreenshotSpot.Fog(0.0, 2000.0, 70.0, 80.0);
		assertTrue(ScreenshotSpot.band(level, late, S).isEmpty(), "a band before the fog start: " + ScreenshotSpot.band(level, late, S));

		ScreenshotSpot.Fog night = new ScreenshotSpot.Fog(0.0, 400.0, 22.6, 52.4);
		boolean found = false;
		for (int seed = 0; seed < 20; seed++) {
			Optional<ScreenshotSpot.Spot> spot = ScreenshotSpot.find(level, night, S, FLAT, OPEN, RandomSource.create(seed));
			if (spot.isPresent()) {
				Vec3 offset = spot.get().feet().add(0.0, ScreenshotSpot.MIDDLE, 0.0).subtract(EYE);
				double cylindrical = Math.max(Math.hypot(offset.x, offset.z), Math.abs(offset.y));
				assertTrue(cylindrical > night.visibleStart() && spot.get().fog() >= S.minFog() && night.value(offset) == spot.get().fog(),
						"not fogged: " + spot.get());
				found = true;
			}
		}
		assertTrue(found, "no spot in a fog night's fog");
	}
}
