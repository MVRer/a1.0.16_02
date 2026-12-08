package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.entity.sc.HisViewConfig;
import com.forzacode.a1016_02.entity.sc.HisViewPayload;
import com.forzacode.a1016_02.entity.sc.HisViewRules;
import com.forzacode.a1016_02.entity.sc.NamelessConfig;
import com.forzacode.a1016_02.entity.sc.NamelessPayload;
import com.forzacode.a1016_02.entity.sc.NamelessRules;
import com.forzacode.a1016_02.entity.sc.ScGates;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedEntityTests} (no world needed). */
class SelfCreatedEntityTestsUnit {
	private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		try {
			codec.encode(buf, value);
			return codec.decode(buf);
		} finally {
			buf.release();
		}
	}

	/** A friend this far east of the camera, at its height. */
	private static Vec3 east(double distance) {
		return new Vec3(distance, 0.0, 0.0);
	}

	/**
	 * The client's capture loop ({@code HisViewClient.shoot} and {@code clean}) on a clock: each frame takes {@code frameMs},
	 * each wait its whole allowed time. {milliseconds in all, frames}.
	 */
	private static long[] captureRun(long frameMs, boolean drawn) {
		long now = 1_000L;
		HisViewRules.Settle settle = new HisViewRules.Settle(now);
		int frames = 0;
		do {
			if (frames > 0) {
				now += settle.frameWait(now, HisViewRules.Settle.GRAPH_WAIT_MS);
				now += settle.frameWait(now, HisViewRules.Settle.SECTIONS_WAIT_MS);
			}
			now += frameMs;
			frames++;
		} while (settle.another(frames, drawn, now));
		now += frameMs; // the frame back to the player's camera
		now += settle.cleanWait(now, HisViewRules.Settle.GRAPH_WAIT_MS);
		return new long[] {now - settle.start(), frames};
	}

	/**
	 * The client's rule: 24 to 64 blocks, the drawn fog covering half of them (each fog on its own), still 1.5 s; armed; any
	 * change and the name is back. Nobody else may stand near the viewer.
	 */
	@Test
	void namelessHidesOnlyStillFriendsInTheBandPastTheFogShare() {
		NamelessConfig config = new NamelessConfig();
		long still = config.stillTicks();
		assertTrue(still == 30L, "1.5 s is " + still + " ticks");
		// A fog from the camera to 75 (a fog night): half fogged past 37.5, inside 24 to 64.
		ScreenshotSpot.Fog night = ScreenshotSpot.Fog.fromCamera(75.0);
		assertTrue(NamelessRules.hides(east(40.0), night, still, true, config), "40 blocks into a 75-block fog, still");
		assertFalse(NamelessRules.hides(east(40.0), night, still, false, config), "not armed");
		assertFalse(NamelessRules.hides(east(40.0), night, still - 1, true, config), "still for less than 1.5 s");
		assertFalse(NamelessRules.hides(east(30.0), night, still, true, config), "before half the fog");
		assertFalse(NamelessRules.hides(east(20.0), ScreenshotSpot.Fog.fromCamera(30.0), still, true, config), "inside 24");
		assertFalse(NamelessRules.hides(east(66.0), night, still, true, config), "past 64");
		assertTrue(NamelessRules.hides(east(64.0), night, still, true, config)
				&& NamelessRules.hides(east(24.0), ScreenshotSpot.Fog.fromCamera(30.0), still, true, config), "the band's ends");
		// A fog from 40 to 80 covers half of a player from 60 on.
		ScreenshotSpot.Fog late = new ScreenshotSpot.Fog(40.0, 80.0, 40.0, 80.0);
		assertFalse(NamelessRules.hides(east(55.0), late, still, true, config), "before half of a fog that starts at 40");
		assertTrue(NamelessRules.hides(east(61.0), late, still, true, config), "past half of a fog that starts at 40");
		// Each fog on its own (FIX-PLAIN): the environmental fog from the camera to just past the render-distance fog's end
		// covers half at 50, though the visible start (the render-distance fog's, 71.5) put half past 85 (R8 M1).
		ScreenshotSpot.Fog both = new ScreenshotSpot.Fog(0.0, 100.0001, 71.5, 100.0);
		assertTrue(both.visibleStart() > 70.0 && NamelessRules.hides(east(52.0), both, still, true, config), "the environmental fog alone covers half");
		assertTrue(Math.abs(NamelessRules.reach(both, config) - 50.0) < 1.0E-3 && NamelessRules.bandRefusal(NamelessRules.reach(both, config), config).isEmpty(),
				"its report");
		// A clear night at 16 chunks (fog end ~142): half the fog is past 64, so nothing hides, and the card has no band.
		ScreenshotSpot.Fog clear = ScreenshotSpot.Fog.fromCamera(142.0);
		assertFalse(NamelessRules.hides(east(64.0), clear, still, true, config), "a clear night hides a name");
		assertTrue(NamelessRules.bandRefusal(NamelessRules.reach(clear, config), config).isPresent(), "a clear night has a band");
		assertFalse(NamelessRules.hides(east(40.0), new ScreenshotSpot.Fog(Double.NaN, Double.NaN, Double.NaN, Double.NaN), still, true, config)
				|| NamelessRules.hides(east(40.0), null, still, true, config), "an unknown fog hides a name");
		// Someone else within 48 of the viewer would see the name.
		assertTrue(NamelessRules.witnessed(47.9, config) && !NamelessRules.witnessed(48.0, config) && !NamelessRules.witnessed(Double.POSITIVE_INFINITY, config),
				"a witness is someone else within 48");
		assertTrue(NamelessRules.moved(Vec3.ZERO, new Vec3(0.1, 0.0, 0.0)) && !NamelessRules.moved(Vec3.ZERO, new Vec3(0.09, 0.0, 0.0)),
				"moved means 0.1 blocks");
	}

	/** The payload round-trips; OFF is not armed; the card is sc_02, AMBIENT, Traces, FOG and PERSONAL, WATCHER, no fake. */
	@Test
	void namelessPayloadAndCard() {
		Mc.mod();
		NamelessPayload payload = new NamelessPayload(24_000, 600);
		assertTrue(roundTrip(NamelessPayload.CODEC, payload).equals(payload) && payload.armed(), "the payload");
		assertTrue(!NamelessPayload.OFF.armed() && roundTrip(NamelessPayload.CODEC, NamelessPayload.OFF).equals(NamelessPayload.OFF), "OFF");
		assertTrue(NamelessPayload.TYPE.id().toString().equals("a1016_02:entity/sc02"), "id " + NamelessPayload.TYPE.id());
		EventCard card = CardRegistry.get("sc_02").orElseThrow(() -> new AssertionError("sc_02 is not registered"));
		assertTrue(card.tier() == Tier.AMBIENT && card.earliestStage() == Stage.TRACES && card.tags().equals(java.util.Set.of(CardTag.FOG, CardTag.PERSONAL))
				&& card.habits().equals(java.util.Set.of(Habit.WATCHER)) && !card.hasFake(), "the card's shape");
	}

	/** The sections read fresh as version 2 with the design's numbers. */
	@Test
	void theSectionsReadFreshAtVersion1() {
		NamelessConfig n = ModConfig.readSection(new JsonObject(), NamelessConfig.SECTION, NamelessConfig.class, NamelessConfig::new);
		assertTrue(n.version == 2 && n.friendMinAtFire == 48.0 && n.minDistance == 24.0 && n.maxDistance == 64.0 && n.fogShare == 0.5
				&& n.stillSeconds == 1.5 && n.armMinutes == 20.0 && n.hideSecondsTotal == 30.0, "sc02");
		HisViewConfig h = ModConfig.readSection(new JsonObject(), HisViewConfig.SECTION, HisViewConfig.class, HisViewConfig::new);
		assertTrue(h.version == 2 && h.fromStage == 2 && h.maxBaseDistance == 96.0 && h.hostBaseDistance == 48.0 && h.standSeconds == 1.0
				&& h.iconSize == 64 && h.iconSize() == 64, "sc03");
		assertTrue(HisViewConfig.SECTION.equals("sc03") && NamelessConfig.SECTION.equals("sc02"), "the section names");
	}

	/** The common gates: the switch, the overworld, each story flag and 30 s of combat. */
	@Test
	void theCommonGatesHoldTheStoryAndCombat() {
		long combat = ScGates.combatTicks();
		assertTrue(ScGates.refusal(true, true, f -> false, combat, combat).isEmpty(), "nothing holds it");
		assertTrue(ScGates.refusal(false, true, f -> false, combat, combat).isPresent(), "the layer off");
		assertTrue(ScGates.refusal(true, false, f -> false, combat, combat).isPresent(), "the Nether");
		assertTrue(ScGates.refusal(true, true, f -> false, combat - 1, combat).isPresent(), "combat 29 s ago");
		for (String flag : ScGates.STORY_FLAGS) {
			assertTrue(ScGates.refusal(true, true, flag::equals, combat, combat).isPresent(), flag + " does not hold it");
		}
		assertTrue(ScGates.STORY_FLAGS.containsAll(List.of("director:silence_forever", "ending:path=C", "ending:ended", "ending:d_complete",
				"ending:last_minute", "director:obeyed_after_stop")), "a common gate is missing");
	}

	/**
	 * The arm rules: an integrated server, the host, once per world, a surface card variant (not the glimpse, the last one,
	 * the Nether and End ones), the overworld, from Proximity, night or fog, the figure within 96 of the base and the host
	 * within 48; the debug's forced arm skips the stage and the distances only.
	 */
	@Test
	void hisViewArmsOnlyForTheHostNearTheBaseAtNightOrInFog() {
		Mc.boot();
		HisViewConfig c = new HisViewConfig();
		BlockPos base = new BlockPos(0, 64, 0);
		Vec3 him = new Vec3(60.5, 64.0, 0.5);
		Vec3 host = new Vec3(10.5, 64.0, 0.5);
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 18000L, false, c, false).isEmpty(),
				"a night ridge sighting near the base");
		assertTrue(HisViewRules.armRefusal(false, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 18000L, false, c, false).isPresent(),
				"a dedicated server");
		assertTrue(HisViewRules.armRefusal(true, false, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 18000L, false, c, false).isPresent(),
				"a guest");
		assertTrue(HisViewRules.armRefusal(true, true, true, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 18000L, false, c, false).isPresent(),
				"twice in a world");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.TRACES, Variant.RIDGE, true, base, him, host, 18000L, false, c, false).isPresent(),
				"in Traces");
		for (Variant v : List.of(Variant.GLIMPSE, Variant.LAST_ONE, Variant.AMONG_ENDERMEN, Variant.AMONG_PIGLINS)) {
			assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, v, true, base, him, host, 18000L, false, c, true).isPresent(),
					"the " + v.shortName());
		}
		for (Variant v : List.of(Variant.COW, Variant.CLOSE, Variant.BETWEEN_TRUNKS, Variant.ACROSS_WATER, Variant.WALKS_AWAY, Variant.IN_THE_LIGHT)) {
			assertTrue(HisViewRules.variantCounts(v), "the " + v.shortName() + " does not count");
		}
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, false, base, him, host, 18000L, false, c, true).isPresent(),
				"not the overworld");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 6000L, false, c, false).isPresent(),
				"midday, no fog");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, host, 6000L, true, c, false).isEmpty(),
				"midday in a counting fog");
		assertTrue(HisViewRules.night(13000L) && !HisViewRules.night(23000L) && !HisViewRules.night(12999L), "night is 13000 to 23000");
		Vec3 far = new Vec3(97.5, 64.0, 0.5);
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, far, host, 18000L, false, c, false).isPresent(),
				"he is 97 from the base");
		Vec3 away = new Vec3(49.5, 64.0, 0.5);
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, base, him, away, 18000L, false, c, false).isPresent(),
				"the host is 49 from the base");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.PROXIMITY, Variant.RIDGE, true, null, him, host, 18000L, false, c, false).isPresent(),
				"no base");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.TRACES, Variant.RIDGE, true, null, far, away, 18000L, false, c, true).isEmpty(),
				"forced: the stage and the distances skipped");
		assertTrue(HisViewRules.armRefusal(true, true, false, Stage.TRACES, Variant.RIDGE, true, null, far, away, 6000L, false, c, true).isPresent(),
				"forced still needs night or fog");
	}

	/**
	 * FIX-SC-FINAL: the capture keeps to its cap. With every wait running to its bound and nothing ever drawn, the frames,
	 * the waits and the frame back to the player's camera end within {@code CAP_MS} (1.5 s) while a frame renders in up to
	 * 100 ms; a slower frame adds only its own time. At least the minimum of frames, at most the maximum; a world drawn at
	 * once stops at the minimum.
	 */
	@Test
	void hisViewCaptureKeepsToItsCap() {
		for (long frameMs : new long[] {0, 5, 25, 60, 100, 400, 700}) {
			long[] run = captureRun(frameMs, false);
			// Slow frames: the minimum and the frame back are always drawn, so each adds its own time.
			long allowed = frameMs <= 100 ? HisViewRules.Settle.CAP_MS : HisViewRules.Settle.CAP_MS + (HisViewRules.Settle.MIN_FRAMES + 1) * frameMs;
			assertTrue(run[0] <= allowed, frameMs + " ms frames: the capture took " + run[0] + " ms (" + run[1] + " frames), over " + allowed);
			assertTrue(run[1] >= HisViewRules.Settle.MIN_FRAMES && run[1] <= HisViewRules.Settle.MAX_FRAMES, frameMs + " ms frames: " + run[1] + " frames");
		}
		long[] drawn = captureRun(20, true);
		assertTrue(drawn[1] == HisViewRules.Settle.MIN_FRAMES, "a world drawn at once took " + drawn[1] + " frames");
	}

	/** FIX-SC-FINAL: 03's two flags in {@code entity.dat} are read leniently like the layer's other saved parts. */
	@Test
	void entityDataReadsTheLayersFlagsLeniently() {
		Mc.boot();
		EntityData data = new EntityData();
		data.recordGlimpse(4);
		data.setSc03Done(true);
		data.setSc03Restored(true);
		net.minecraft.nbt.CompoundTag tag = (net.minecraft.nbt.CompoundTag) EntityData.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, data).getOrThrow();
		EntityData back = EntityData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(back.sc03Done() && back.sc03Restored() && back.glimpses() == 1, "not round-tripped");
		tag.putString("sc03Done", "yes");
		tag.putIntArray("sc03Restored", new int[] {1, 2});
		var read = EntityData.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag);
		assertTrue(read.isSuccess(), "an unreadable flag failed the file: " + read.error());
		EntityData lenient = read.getOrThrow();
		assertTrue(!lenient.sc03Done() && !lenient.sc03Restored() && lenient.glimpses() == 1, "the rest of the file was not kept");
	}

	/** The camera from his eyes toward the host's, the world icon's crop, and the PNG (opaque RGB, the right pixels). */
	@Test
	void hisViewCameraCropAndPicture() throws Exception {
		Mc.boot();
		float[] south = HisViewRules.look(Vec3.ZERO, new Vec3(0.0, 0.0, 10.0));
		assertTrue(Math.abs(south[0]) < 1.0E-3 && Math.abs(south[1]) < 1.0E-3, "south " + Arrays.toString(south));
		float[] east = HisViewRules.look(Vec3.ZERO, new Vec3(10.0, 0.0, 0.0));
		assertTrue(Math.abs(east[0] + 90.0F) < 1.0E-3, "east " + Arrays.toString(east));
		float[] downWest = HisViewRules.look(new Vec3(0.0, 10.0, 0.0), new Vec3(-10.0, 0.0, 0.0));
		assertTrue(Math.abs(downWest[0] - 90.0F) < 1.0E-3 && Math.abs(downWest[1] - 45.0F) < 1.0E-3, "down west " + Arrays.toString(downWest));
		// The same look the figure's own facing would have toward the host (his yaw rule).
		Vec3 eye = new Vec3(40.5, 66.62, -12.5);
		Vec3 hostEye = new Vec3(2.5, 65.62, 3.5);
		float[] look = HisViewRules.look(eye, hostEye);
		assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(look[0] - HimEntity.yawToward(eye, hostEye))) < 1.0E-3 && look[1] > 0.0F,
				"toward the host " + Arrays.toString(look));

		assertTrue(Arrays.equals(HisViewRules.crop(1920, 1080), new int[] {420, 0, 1080}), "landscape crop");
		assertTrue(Arrays.equals(HisViewRules.crop(800, 1200), new int[] {0, 200, 800}), "portrait crop");
		assertTrue(Arrays.equals(HisViewRules.crop(64, 64), new int[] {0, 0, 64}), "square crop");

		int[] pixels = new int[64 * 64];
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = 0x80000000 | (i * 0x10305) & 0xFFFFFF; // any colours; the alpha is dropped
		}
		byte[] png = HisViewRules.png(64, 64, pixels);
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		assertTrue(image != null && image.getWidth() == 64 && image.getHeight() == 64, "not a 64x64 PNG");
		for (int i = 0; i < pixels.length; i++) {
			int rgb = image.getRGB(i % 64, i / 64);
			assertTrue(rgb == (0xFF000000 | pixels[i] & 0xFFFFFF), "pixel " + i + ": " + Integer.toHexString(rgb) + " for " + Integer.toHexString(pixels[i]));
		}
		assertTrue(HisViewPayload.TYPE.id().toString().equals("a1016_02:entity/sc03")
				&& roundTrip(HisViewPayload.CODEC, new HisViewPayload(1234)).equals(new HisViewPayload(1234)), "the payload");
	}
}
