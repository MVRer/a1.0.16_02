package com.forzacode.a1016_02.world;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.s19.LineFeature;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.LineShape;
import com.forzacode.a1016_02.world.sc2.s19.Sc19Config;
import com.forzacode.a1016_02.world.sc2.s20.FloorShape;
import com.forzacode.a1016_02.world.sc2.s20.FloorSiting;
import com.forzacode.a1016_02.world.sc2.s20.S20;
import com.forzacode.a1016_02.world.sc2.s20.Sc20Config;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static com.forzacode.a1016_02.world.SelfCreated2LineTests.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link SelfCreated2LineTests} (no world needed). */
class SelfCreated2LineTestsUnit {
	/** Every test here reaches the registries (blocks); the class run alone must not depend on another class booting first. */
	@BeforeAll
	static void boot() {
		Mc.boot();
	}

	/**
	 * FIX-R4-III, the review's item 11: a segment decided now stands with the clock open (2.0 played hours and Traces) and its
	 * box far enough for the large class, whatever a large site's hour would have been (8 at the earliest, decided at the first
	 * chunk that touches it: R4-0's rule refused nearly all for good); not with the clock shut, under Traces, or too near.
	 */
	@Test
	void aSegmentStandsFromTheClocksOpeningWithNoHourOfItsOwn() {
		com.forzacode.a1016_02.world.sc2.kit.Sc34Config sites = new com.forzacode.a1016_02.world.sc2.kit.Sc34Config();
		Sc19Config c = new Sc19Config();
		List<LinePlan.Segment> plan = LinePlan.of(42L, 7L, c, -64, 319);
		Snapshot open = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 42L, 7L, Map.of(), true, sites.openHours, sites);
		for (LinePlan.Segment s : plan) {
			assertTrue(LineFeature.farEnough(sites, s.box(), BlockPos.ZERO), s.arm() + " nearer than the large class");
			double hour = com.forzacode.a1016_02.world.sc2.kit.Sites.hour(sites, com.forzacode.a1016_02.world.sc2.kit.SizeClass.LARGE, s.seed(),
					com.forzacode.a1016_02.world.sc2.kit.Sites.distance(s.box(), BlockPos.ZERO));
			assertTrue(hour > open.hours() && LineFeature.stands(open, s), s.arm() + " not standing at the clock's opening (a large site's hour " + hour + ")");
			assertTrue(!LineFeature.stands(open.withHours(sites.openHours - 0.01), s), s.arm() + " standing with the clock shut");
			assertTrue(!LineFeature.stands(new Snapshot(true, Stage.ALONE, BlockPos.ZERO, 42L, 7L, Map.of(), true, 99.0, sites), s),
					s.arm() + " standing under Traces");
			BlockPos near = s.box().getCenter();
			assertTrue(!LineFeature.stands(new Snapshot(true, Stage.TRACES, near, 42L, 7L, Map.of(), true, 99.0, sites), s),
					s.arm() + " standing nearer the spawn than the large class");
		}
	}

	/**
	 * One segment per half-axis, on the axis, from {@code b} plus up to {@code c} out, {@code d} to {@code e} long, the same
	 * for the same seed and salt and not for another salt; laid out on the chunk grid: ribs on every multiple of 16 (heavy
	 * on 128), two to four bare bays at each end, the openings in the middle of every third bay and never near the cut,
	 * the cut nine wide centred on a rib in the middle half; its start remembers its length and height.
	 */
	@Test
	void theSegmentsLieOnTheirHalfAxesLaidOutOnTheChunkGridByTheSeed() {
		Sc19Config c = new Sc19Config();
		List<LinePlan.Segment> a = LinePlan.of(42L, 7L, c, -64, 319);
		assertTrue(a.equals(LinePlan.of(42L, 7L, c, -64, 319)), "the same seed gave another plan");
		assertTrue(!a.equals(LinePlan.of(42L, 8L, c, -64, 319)), "another salt gave the same plan");
		assertTrue(a.size() == 4 && a.stream().map(LinePlan.Segment::arm).distinct().count() == 4, "not one a half-axis: " + a);
		Set<Integer> lengths = new HashSet<>();
		for (long seed = 1; seed <= 40; seed++) {
			for (LinePlan.Segment s : LinePlan.of(seed, 3L, c, -64, 319)) {
				String id = s.arm() + " of seed " + seed;
				assertTrue(s.plane() == 0, id + " off its axis");
				int from = s.arm().sign() > 0 ? s.t0() : -s.t1();
				assertTrue(from >= c.startMin && from <= c.startMin + c.startSpread + 15, id + " begins " + from + " out");
				assertTrue(s.length() >= c.lengthMin - 31 && s.length() <= c.lengthMax, id + " is " + s.length() + " long");
				lengths.add(s.length());
				assertTrue(Math.floorMod(s.t0(), 16) == 0 && Math.floorMod(s.t1(), 16) == 0, id + " does not end on ribs");
				int bare0 = s.p0() - s.t0();
				int bare1 = s.t1() - s.p1();
				assertTrue(bare0 >= 32 && bare0 <= 64 && bare1 >= 32 && bare1 <= 64 && bare0 % 16 == 0 && bare1 % 16 == 0,
						id + " bare ends " + bare0 + ", " + bare1);
				assertTrue(s.ribReach(s.t0()) >= 1 && s.ribReach(s.t0() + 1) == 0 && s.ribReach(s.t0() + 8) == 0, id + " ribs");
				assertTrue(s.gapWidth() == 9 && Math.floorMod(s.gapStart() + 4, 16) == 0, id + " cut " + s.gapStart() + " / " + s.gapWidth());
				int quarter = (s.p1() - s.p0()) / 4;
				assertTrue(s.gapStart() + 4 >= s.p0() + quarter - 16 && s.gapStart() + 4 <= s.p1() - quarter + 16, id + " cut out of the middle half");
				int last = Integer.MIN_VALUE;
				for (int hole : s.holes()) {
					assertTrue(Math.floorMod(hole, 16) == 7 && hole > s.p0() && hole + 1 < s.p1(), id + " opening at " + hole);
					assertTrue(hole + 1 < s.gapStart() - LinePlan.CLEAR || hole > s.gapStart() + s.gapWidth() - 1 + LinePlan.CLEAR, id + " opening by the cut");
					assertTrue(last == Integer.MIN_VALUE || hole - last == 48 || hole - last == 96, id + " openings " + last + " then " + hole);
					last = hole;
				}
				assertTrue(!s.holes().isEmpty(), id + " has no opening");
				BoundingBox box = s.box();
				boolean onX = s.arm().alongX();
				assertTrue(onX ? box.minZ() == 0 && box.maxZ() == 0 : box.minX() == 0 && box.maxX() == 0, id + " box " + box);
				Start start = s.start();
				assertTrue(start.facing() == s.arm().out && (start.variant() & 0xFFFF) == s.length() && (start.variant() >>> 16) == s.height()
						&& start.origin().getY() == s.bottom(), id + " start " + start);
				assertTrue(s.bottom() == -58 && s.top() == 313, id + " from " + s.bottom() + " to " + s.top());
			}
		}
		assertTrue(lengths.size() > 10, "the lengths hardly vary: " + lengths);
	}
	/**
	 * Its height is the level's: six above its lowest block to six under its highest, for the default overworld, a short
	 * custom height and a tall one; a level too short for 64 of it gets none; and the lowest cell it may ever write is one
	 * above the level's lowest (the bedrock's bottom layer is never in reach).
	 */
	@Test
	void itStandsFromSixAboveTheBottomToSixUnderTheTopOfTheLevelsOwnHeight() {
		Sc19Config c = new Sc19Config();
		int[][] levels = {{-64, 319}, {0, 255}, {-2032, 2031}, {64, 191}};
		for (int[] h : levels) {
			List<LinePlan.Segment> segments = LinePlan.of(9L, 9L, c, h[0], h[1]);
			assertTrue(segments.size() == 4, "none in " + h[0] + ".." + h[1]);
			for (LinePlan.Segment s : segments) {
				assertTrue(s.bottom() == h[0] + 6 && s.top() == h[1] - 6, "in " + h[0] + ".." + h[1] + ": " + s.bottom() + ".." + s.top());
				LineShape shape = new LineShape(s, terrain(Mc.registries(), (x, z) -> h[0] + 40, (x, z) -> h[0], new AtomicInteger()));
				assertTrue(shape.box().minY() == h[0] + 1 && shape.box().maxY() == h[1] - 6, "the box " + shape.box() + " in " + h[0] + ".." + h[1]);
			}
		}
		assertTrue(LinePlan.of(9L, 9L, c, 0, 62).isEmpty(), "a level 63 high got some");
		assertTrue(LinePlan.of(9L, 9L, c, 0, 75).size() == 4, "a level 76 high got none");
	}
	/**
	 * FIX-R3-E (the line ran through the real seed's archive): a planned segment no place comes near is the plan itself (a
	 * place beside it farther than the clearance changes nothing); one with a place on its axis (or beside it within the
	 * clearance) keeps its near end and ends on a rib short of the place, its openings and cut laid out again on what is
	 * left; one with a place at its near end begins past it; one with places all along has none; a stretch shorter than
	 * {@code LinePlan.preferred} before a place gives way to a longer one past it, and a stretch too short for a segment
	 * between two places to the one past both. Both ways out on both axes; a segment fixed in a world stays as fixed whatever
	 * stands round it ({@code LineFeature.laidOut}, R12-2), an unfixed one with no stretch left is gone from the layout.
	 */
	@Test
	void theLineEndsShortOfAPlaceInItsWayAndKeepsClearOfIt() {
		Sc19Config c = new Sc19Config();
		int keep = LinePlan.CLEARANCE + LineShape.LIT_REACH;
		List<String> wrong = new ArrayList<>();
		int cases = 0;
		for (long seed : new long[] {3L, 19L, 0x19E5L, -42L}) {
			for (LinePlan.Segment s : LinePlan.of(seed, 7L, c, -64, 319)) {
				int out = s.arm().sign();
				int near = s.near();
				String at = s.arm() + " of " + seed + ": ";
				// Beside it, just past the clearance on either side: the plan itself.
				List<BoundingBox> beside = List.of(placeBox(s, near + out * 300, 96, keep + 1, keep + 96), placeBox(s, near + out * 500, 96, -keep - 96, -keep - 1));
				if (LinePlan.clear(s, beside, c) != s) {
					wrong.add(at + "moved by places beside it");
				}
				// On its axis 400 out (and one beside it within the clearance, 600 out): ends short of the first, its near end kept.
				for (BoundingBox b : List.of(placeBox(s, near + out * 400, 80, -40, 40), placeBox(s, near + out * 400, 80, keep - 2, keep + 60))) {
					LinePlan.Segment clear = LinePlan.clear(s, List.of(b, placeBox(s, near + out * 600, 64, -20, 20)), c);
					String why = clear == null ? "none" : unclear(s, clear, List.of(b));
					if (why == null && clear.near() != near) {
						why = "its near end moved to " + clear.near();
					}
					if (why == null && Math.abs(near - (out > 0 ? clear.t1() : clear.t0())) > 400 - 40 - LinePlan.CLEARANCE) {
						why = "it runs into the place";
					}
					if (why == null && Math.abs(near - (out > 0 ? clear.t1() : clear.t0())) < 400 - 40 - LinePlan.CLEARANCE - LinePlan.BAY) {
						why = "it stops a bay or more short of where it may";
					}
					if (why != null) {
						wrong.add(at + "a place 400 out: " + why);
					}
					cases++;
				}
				// At its near end: it begins past the place.
				BoundingBox first = placeBox(s, near + out * 40, 120, -60, 60);
				LinePlan.Segment past = LinePlan.clear(s, List.of(first), c);
				String why = past == null ? "none" : unclear(s, past, List.of(first));
				if (why == null && (out > 0 ? past.t0() <= near : past.t1() >= near)) {
					why = "it did not begin past the place";
				}
				if (why != null) {
					wrong.add(at + "a place at its near end: " + why);
				}
				// Two places with a short stretch between them near the start and a long one past them: the long one.
				int gap0 = near + out * 220;
				List<BoundingBox> two = List.of(placeBox(s, near + out * 40, 120, -60, 60), placeBox(s, gap0 + out * 30, 60, -30, 30));
				LinePlan.Segment between = LinePlan.clear(s, two, c);
				why = between == null ? "none" : unclear(s, between, two);
				if (why == null && Math.abs(between.near() - near) < 220) {
					why = "it took the stretch too short between the two";
				}
				if (why != null) {
					wrong.add(at + "two places: " + why);
				}
				// A place 200 out leaves eight bays before it, under the preferred length: the longer stretch past it.
				BoundingBox short0 = placeBox(s, near + out * 200, 60, -30, 30);
				LinePlan.Segment longer = LinePlan.clear(s, List.of(short0), c);
				why = longer == null ? "none" : unclear(s, longer, List.of(short0));
				boolean x = s.arm().alongX();
				int beyond = out > 0 ? (x ? short0.maxX() : short0.maxZ()) : (x ? short0.minX() : short0.minZ());
				if (why == null && (out > 0 ? longer.t0() <= beyond : longer.t1() >= beyond)) {
					why = "it kept the short stretch before the place";
				}
				if (why != null) {
					wrong.add(at + "a place 200 out: " + why);
				}
				// Places all along it: none.
				List<BoundingBox> all = new ArrayList<>();
				for (int t = s.t0(); t <= s.t1(); t += 100) {
					all.add(placeBox(s, t, 40, -10, 10));
				}
				if (LinePlan.clear(s, all, c) != null) {
					wrong.add(at + "a line with places all along it");
				}
				cases += 5;
			}
		}
		// A segment fixed in a world stays as fixed; an unfixed one with no stretch left is gone from the layout.
		long seed = 0x19E5L;
		long salt = 0x2207L;
		List<LinePlan.Segment> planned = LinePlan.of(seed, salt, c, -64, 319);
		LinePlan.Places everywhere = (c0x, c0z, c1x, c1z) -> {
			List<BoundingBox> boxes = new ArrayList<>();
			for (int cx = c0x; cx <= c1x; cx += 4) {
				for (int cz = c0z; cz <= c1z; cz += 4) {
					boxes.add(new BoundingBox(cx << 4, 60, cz << 4, (cx << 4) + 15, 120, (cz << 4) + 15));
				}
			}
			return boxes;
		};
		com.forzacode.a1016_02.world.sc2.kit.Plans.forget(LineFeature.planPrefix(seed, salt));
		try {
			LinePlan.Segment east = arm(planned, LinePlan.Arm.EAST);
			com.forzacode.a1016_02.world.sc2.kit.Plans.fix(LineFeature.planKey(seed, salt, LinePlan.Arm.EAST), LinePlan.toTag(east, LineShape.VERSION));
			List<LinePlan.Segment> laid = LineFeature.laidOut(seed, salt, planned, -64, 319, c, everywhere);
			assertTrue(laid.size() == 1 && laid.getFirst().equals(east), "the fixed segment moved or another stayed: " + laid);
			assertTrue(LineFeature.laidOut(seed, salt, planned, -64, 319, c, LinePlan.Places.NONE).equals(planned), "no places changed the layout");
		} finally {
			com.forzacode.a1016_02.world.sc2.kit.Plans.forget(LineFeature.planPrefix(seed, salt));
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " of " + cases + ": " + wrong.subList(0, Math.min(6, wrong.size())));
	}
	/** An opening's lowest cell: one over the highest ground of its six columns when dry; at the water's top when wet. */
	@Test
	void anOpeningIsAtTheGroundOrAtTheWatersTop() {
		LinePlan.Segment s = LinePlan.cut(LinePlan.Arm.SOUTH, 0, 4096, 256, 11L, 48, 9, -58, 313);
		int hole = s.holes().getFirst();
		AtomicInteger samples = new AtomicInteger();
		LineShape dry = new LineShape(s, terrain(Mc.registries(), (x, z) -> z == hole + 1 && x == 1 ? 74 : 70, (x, z) -> 0, samples));
		assertTrue(dry.opening(terrain(Mc.registries(), (x, z) -> z == hole + 1 && x == 1 ? 74 : 70, (x, z) -> 0, samples), hole)[0] == 75,
				"dry: " + dry.opening(null, hole)[0]);
		LineShape wet = new LineShape(s, terrain(Mc.registries(), (x, z) -> 50, (x, z) -> 62, samples));
		int[] w = wet.opening(null, hole);
		assertTrue(w[0] == 62 && w[1] == 62, "wet: " + w[0] + ", water to " + w[1]);
	}
	/**
	 * The square goes only into hills (8 to 32 of relief), only on dry land (at most one wet sample, never its middle), at
	 * the median of its samples, its doorway toward the origin; refused rather than clipped where its box would come
	 * within six of either end of the level's height (the default overworld and a custom one); at most 81 samples; the
	 * kit's gates (the stage, 900 from the origin) hold first.
	 */
	@Test
	void theSquareGoesIntoDryHillsAtTheMedianFacingTheOriginAndIsRefusedNearEitherEndOfTheHeight() {
		Sc20Config config = new Sc20Config();
		config.side = 64;
		// Round 2's sizes (two chunks wider, then the side); version 3's 192 to 64 are SelfCreated3HollowFloorTests'.
		config.sideMax = 96;
		Snapshot snapshot = snapshot(true, Stage.TRACES, new Sc19Config(), config);
		ChunkPos chunk = new ChunkPos(2_000, 3_000);
		int cx = chunk.getMinBlockX();
		int cz = chunk.getMinBlockZ();
		int minX = cx - 32;
		AtomicInteger samples = new AtomicInteger();
		IntBinaryOperator dry = (x, z) -> Integer.MIN_VALUE;
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 70, dry, samples), snapshot, -64, 319)).isEmpty(),
				"on a plain");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 70 + (x - minX), dry, samples), snapshot, -64, 319)).isEmpty(),
				"on a cliff");
		samples.set(0);
		Optional<Start> slope = FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 70 + (x - minX) / 4, dry, samples), snapshot, -64, 319));
		assertTrue(samples.get() <= 81, samples.get() + " samples");
		assertTrue(slope.isPresent(), "not on a slope");
		Start start = slope.get();
		// Two chunks wider than the config's side first, where the land allows (R11-5).
		int wider = 64 + FloorSiting.WIDER;
		FloorSiting.Fit fit = FloorSiting.fit(terrain(Mc.registries(), (x, z) -> 70 + (x - minX) / 4, dry, new AtomicInteger()), cx, cz, wider);
		assertTrue(start.origin().equals(new BlockPos(cx, fit.floor(), cz)) && fit.floor() >= 74 && fit.floor() <= 81, "the floor " + start.origin());
		assertTrue(start.facing() == Direction.NORTH && FloorShape.sideOf(start.variant()) == wider, "facing " + start.facing() + ", side "
				+ FloorShape.sideOf(start.variant()));
		ChunkPos west = new ChunkPos(-3_000, 100);
		Optional<Start> westward = FloorSiting.INSTANCE.find(query(west, terrain(Mc.registries(), (x, z) -> 70 + Math.floorMod(x, 64) / 4, dry, samples), snapshot,
				-64, 319));
		assertTrue(westward.isPresent() && westward.get().facing() == Direction.EAST, "far west, facing " + westward.map(Start::facing));
		// Wet: the middle, or two samples.
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 70 + (x - minX) / 4, (x, z) -> x == cx && z == cz ? 200
				: Integer.MIN_VALUE, samples), snapshot, -64, 319)).isEmpty(), "with its middle wet");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 70 + (x - minX) / 4, (x, z) -> (z == cz - 32 || z == cz - 48) && x < cx
				? 200 : Integer.MIN_VALUE, samples), snapshot, -64, 319)).isEmpty(), "with two wet samples");
		// The ends of the height: the top (trees over the highest ground), the bottom (the bedrock course and the footing).
		IntBinaryOperator high = (x, z) -> 268 + (x - minX) / 4;
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), high, dry, samples), snapshot, -64, 319)).isEmpty(), "under the build limit");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 250 + (x - minX) / 4, dry, samples), snapshot, -64, 319))
				.isPresent(), "refused well under the limit");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> -48 + (x - minX) / 4, dry, samples), snapshot, -64, 319))
				.isEmpty(), "near the bedrock");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 200 + (x - minX) / 4, dry, samples), snapshot, 0, 255))
				.isEmpty(), "under a custom height's top");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 150 + (x - minX) / 4, dry, samples), snapshot, 0, 255))
				.isPresent(), "refused well inside a custom height");
		assertTrue(FloorSiting.INSTANCE.find(query(chunk, terrain(Mc.registries(), (x, z) -> 12 + (x - minX) / 4, dry, samples), snapshot, 0, 255))
				.isEmpty(), "near a custom height's bottom");
		// The kit's gates come first.
		assertTrue(Snapshot.refusal(snapshot, S20.KIND, new ChunkPos(10, 10)) != null, "near the origin");
		assertTrue(Snapshot.refusal(snapshot(true, Stage.ALONE, new Sc19Config(), config), S20.KIND, chunk) == null, "refused in Alone (D-108)");
		assertTrue(Snapshot.refusal(snapshot(false, Stage.TRACES, new Sc19Config(), config), S20.KIND, chunk) != null, "switched off");
		assertTrue(Snapshot.refusal(snapshot, S20.KIND, chunk) == null, "refused far out at Traces");
	}
	/**
	 * FIX-R3-E over the real noise, moved down from {@link SelfCreated2LineTests#theLineKeepsClearOfEveryPlaceOverTheRealNoise}
	 * (which now reads one world live and holds it to the fixture): on every recorded world (SC2-H's seed, seed 1 and one
	 * more; the places worldgen decides in a band round each planned segment), no place reaches farther than
	 * {@code PLACE_REACH} from its start's chunk, and every segment as the live world lays it out keeps the clearance of
	 * every place and is the plan's own where none comes near the plan ({@link SelfCreated2LineTests#checkLine}). The fixture
	 * must hold every world, the four arms of each, and segments that met a place both ways (ending short, beginning past).
	 */
	@Test
	void theLineKeepsClearOfEveryPlaceOverTheRecordedNoise() {
		Map<Long, List<SelfCreated3FindTests.Place>> recorded = recordedPlaces();
		assertTrue(recorded.keySet().equals(new HashSet<>(lineWorldSeeds(3))), "the fixture's worlds: " + recorded.keySet());
		LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
		// The fixture is round 3's places and line (round 4 moved both out; the clearance is the same).
		Sc19Config c = SelfCreated4FindTests.r3Line();
		long[] tally = new long[10];
		List<String> wrong = new ArrayList<>();
		for (long seed : lineWorldSeeds(3)) {
			List<SelfCreated3FindTests.Place> places = recorded.get(seed);
			assertTrue(!places.isEmpty(), "no place recorded for " + seed);
			checkLine(seed, places, c, height.getMinY(), height.getMaxY(), tally, wrong, line -> {
			});
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong.subList(0, Math.min(6, wrong.size())));
		assertTrue(tally[0] == 12, tally[0] + " segments, not four a world");
		assertTrue(tally[5] == recorded.values().stream().mapToInt(List::size).sum(), "places counted " + tally[5]);
		assertTrue(tally[2] > 0 && tally[3] > 0, "the recorded worlds no longer test both ways: " + tally[2] + " end short, " + tally[3] + " begin past");
	}
}
