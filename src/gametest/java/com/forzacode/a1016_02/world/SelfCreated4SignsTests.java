package com.forzacode.a1016_02.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.world.sc2.kit.Fault;
import com.forzacode.a1016_02.world.sc2.kit.Live;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s16.PyramidShape;
import com.forzacode.a1016_02.world.sc2.s16.S16;
import com.forzacode.a1016_02.world.sc2.s18.HollowShape;
import com.forzacode.a1016_02.world.sc2.s18.S18;
import com.forzacode.a1016_02.world.sc2.s18.Sc18Config;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.LineShape;
import com.forzacode.a1016_02.world.sc2.s19.S19;
import com.forzacode.a1016_02.world.sc2.s20.FloorAnswers;
import com.forzacode.a1016_02.world.sc2.s20.FloorShape;
import com.forzacode.a1016_02.world.sc2.s20.FloorSiting;
import com.forzacode.a1016_02.world.sc2.s20.S20;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Round 4's quiet signs in a live level (docs/SELF_CREATED_2_R4.md, D-132, R4-S): each kind's new version built with
 * {@code Live.place}, its light settled, then measured. Every light of its sign outside its interior stands in the one
 * chunk-aligned 16 x 16 at its way in ({@link Shape#quietSquare}) at {@link Fault#QUIET} (a light at another level is
 * inside: 17's galleries, 18's piece); over the land of the columns round its lights the block light is
 * {@value #LIT_LEAST} or more (the median), nowhere in the square over {@link Fault#QUIET}; four out from the square at
 * most {@value #RING4_MOST}, eight out at most {@value #RING8_MOST} (cells within 15 of another light, a torch or the
 * inside's, not counted). World-free halves (the cells, every other block as the old version, the apex by class):
 * {@code SelfCreated4SignsTestsUnit}.
 */
public class SelfCreated4SignsTests {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** The flat test world's grass. */
	private static final int GRASS = -61;
	/** This run's patches (chunk-aligned, far out, random: the test world is kept between runs). */
	private static final int BASE_X = 16 * ThreadLocalRandom.current().nextInt(180_000, 200_000);
	private static final int BASE_Z = -16 * ThreadLocalRandom.current().nextInt(180_000, 200_000);

	/** The block light over the land round the lights (the median of the columns within one of a light's). */
	static final int LIT_LEAST = Fault.QUIET - 3;
	/** The most block light four and eight out from the square. */
	static final int RING4_MOST = Fault.QUIET - 4;
	static final int RING8_MOST = Fault.QUIET - 8;

	private static int slotX(int k) {
		return BASE_X + k * 2048;
	}

	/** What a built place's sign measures (block light over the land's top cells). */
	record Sign(int quiet, int inside, int columns, int near, int median, int max, int ring4, int ring8, List<String> wrong) {
		String text() {
			return String.format(Locale.ROOT, "%d lights (%d inside at their own level), square: %d columns, %d round the lights at median %d, max %d; 4 out max %d, 8 out max %d",
					quiet, inside, columns, near, median, max, ring4, ring8);
		}

		void check(GameTestHelper helper, String kind) {
			A1016_02.LOGGER.info("[a1016] sc4 sign {}: {}", kind, text());
			helper.assertTrue(wrong.isEmpty(), kind + ": " + wrong.subList(0, Math.min(8, wrong.size())));
			helper.assertTrue(quiet >= 4 && near > 0, kind + ": " + text());
			helper.assertTrue(median >= LIT_LEAST && max <= Fault.QUIET, kind + ": the square's light: " + text());
			helper.assertTrue(ring4 <= RING4_MOST && ring8 <= RING8_MOST, kind + ": the light round it: " + text());
		}
	}

	/** Measures {@code shape}'s sign as built in {@code box} (its chunks and the land round its square loaded). */
	static Sign measure(ServerLevel level, Shape shape, BoundingBox box) {
		List<String> wrong = new ArrayList<>();
		BoundingBox square = shape.quietSquare();
		if (square == null || !Fault.chunkAligned(square)) {
			wrong.add("the square " + square);
			return new Sign(0, 0, 0, 0, 0, 0, 0, 0, wrong);
		}
		BoundingBox scan = new BoundingBox(Math.min(box.minX(), square.minX() - 8), box.minY(), Math.min(box.minZ(), square.minZ() - 8),
				Math.max(box.maxX(), square.maxX() + 8), box.maxY(), Math.max(box.maxZ(), square.maxZ() + 8));
		TestChunks.load(level, scan);
		Live.settleLight(level, scan);
		List<BlockPos> lights = new ArrayList<>();
		List<BlockPos> others = new ArrayList<>();
		int inside = 0;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = scan.minX(); x <= scan.maxX(); x++) {
			for (int z = scan.minZ(); z <= scan.maxZ(); z++) {
				for (int y = scan.minY(); y <= scan.maxY(); y++) {
					BlockState state = level.getBlockState(at.set(x, y, z));
					if (Fault.isLight(state)) {
						if (state.getValue(LightBlock.LEVEL) == Fault.QUIET) {
							lights.add(at.immutable());
							if (x < square.minX() || x > square.maxX() || z < square.minZ() || z > square.maxZ()) {
								wrong.add("a light out of the square at " + at.toShortString());
							}
							BlockState under = level.getBlockState(at.below());
							// Open to the sky, the cell over the land stays free (worldgen's snow comes after the place); under the
							// wall or a roof no snow falls (19's opening).
							if (level.canSeeSky(at) && !(under.isAir() || Fault.isLight(under) || under.is(Blocks.WATER)
									|| under.canBeReplaced() && under.getFluidState().isEmpty())) {
								wrong.add("a light right over the land at " + at.toShortString() + " (" + under + ")");
							}
						} else if (shape.interior().contains(x, y, z)) {
							inside++;
							others.add(at.immutable());
						} else {
							wrong.add("a light of " + state.getValue(LightBlock.LEVEL) + " outside at " + at.toShortString());
						}
					} else if (state.getLightEmission() > 0) {
						others.add(at.immutable());
					}
				}
			}
		}
		// The square's columns: the light over their land (Edges.top: never a light, a plant or leaves).
		List<Integer> near = new ArrayList<>();
		int columns = 0;
		int max = 0;
		for (int x = square.minX(); x <= square.maxX(); x++) {
			for (int z = square.minZ(); z <= square.maxZ(); z++) {
				BlockPos over = new BlockPos(x, Edges.top(level, x, z) + 1, z);
				if (nearOther(others, over)) {
					continue;
				}
				int light = level.getBrightness(LightLayer.BLOCK, over);
				columns++;
				max = Math.max(max, light);
				for (BlockPos l : lights) {
					if (Math.abs(l.getX() - x) <= 1 && Math.abs(l.getZ() - z) <= 1) {
						near.add(light);
						break;
					}
				}
			}
		}
		near.sort(null);
		int median = near.isEmpty() ? 0 : near.get(near.size() / 2);
		return new Sign(lights.size(), inside, columns, near.size(), median, max, ring(level, square, 4, others), ring(level, square, 8, others), wrong);
	}

	/** The most block light over the land of the columns {@code d} out from the square (Chebyshev), others' light left out. */
	private static int ring(ServerLevel level, BoundingBox square, int d, List<BlockPos> others) {
		int most = 0;
		for (int x = square.minX() - d; x <= square.maxX() + d; x++) {
			for (int z = square.minZ() - d; z <= square.maxZ() + d; z++) {
				if (x > square.minX() - d && x < square.maxX() + d && z > square.minZ() - d && z < square.maxZ() + d) {
					continue;
				}
				BlockPos over = new BlockPos(x, Edges.top(level, x, z) + 1, z);
				if (!nearOther(others, over)) {
					most = Math.max(most, level.getBrightness(LightLayer.BLOCK, over));
				}
			}
		}
		return most;
	}

	/** True within 15 (by steps) of a light that is not the quiet fault's. */
	private static boolean nearOther(List<BlockPos> others, BlockPos at) {
		for (BlockPos o : others) {
			if (o.distManhattan(at) <= 15) {
				return true;
			}
		}
		return false;
	}

	private static void fill(ServerLevel level, BoundingBox box, BlockState state) {
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			level.setBlock(pos, state, FLAGS);
		}
	}

	/** Back to the flat test world in this box (air over the grass), only what differs set. */
	private static void flat(ServerLevel level, BoundingBox box) {
		TestChunks.load(level, box);
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState dirt = Blocks.DIRT.defaultBlockState();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = box.minX(); x <= box.maxX(); x++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				for (int y = GRASS - 2; y <= box.maxY(); y++) {
					BlockState want = y > GRASS ? air : y == GRASS ? grass : dirt;
					if (level.getBlockState(at.set(x, y, z)) != want) {
						level.setBlock(at, want, FLAGS);
					}
				}
			}
		}
	}

	/**
	 * 16 v7 (a lit 63: small): its sign is the one quiet square at the way in (the face's lowest courses and the land in
	 * front, the mouth dark); its apex plain (D-132: only the large and huge keep the light). Built 40 over the flat world
	 * on rock under its footprint and a pad of land under its square and round it (the flat world is thin).
	 */
	@GameTest(maxTicks = 600)
	public void the16sSignIsOneQuietSquareAtTheWayInAndASmallOnesApexIsDark(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x = slotX(0) + 8;
		int z = BASE_Z + 8;
		int ground = Terrains.noise(level).ground(x, z);
		Start start = new Start(new BlockPos(x, ground + 40, z), Direction.EAST, PyramidShape.variant(0, false, true, false, 1), 0x4516L);
		PyramidShape probe = (PyramidShape) S16.KIND.shapes().create(start, Terrains.noise(level));
		BoundingBox square = probe.quietSquare();
		helper.assertTrue(probe.version() == PyramidShape.VERSION && PyramidShape.VERSION == PyramidShape.QUIET_FROM && square != null, "version " + probe.version());
		int r = probe.halfWidth();
		BlockPos o = start.origin();
		TestChunks.load(level, probe.box().inflatedBy(12));
		// Rock under the footprint past the pit's floor; land (stone, grass on top) under the square and 12 round it.
		fill(level, new BoundingBox(o.getX() - r, o.getY() - PyramidShape.pitDepth(0) - 6, o.getZ() - r, o.getX() + r, o.getY() - 1, o.getZ() + r),
				Blocks.STONE.defaultBlockState());
		BoundingBox pad = new BoundingBox(square.minX() - 12, o.getY() - 6, square.minZ() - 12, square.maxX() + 12, o.getY() - 2, square.maxZ() + 12);
		fill(level, pad, Blocks.STONE.defaultBlockState());
		fill(level, new BoundingBox(pad.minX(), o.getY() - 1, pad.minZ(), pad.maxX(), o.getY() - 1, pad.maxZ()), Blocks.GRASS_BLOCK.defaultBlockState());
		Live.Result built = Live.place(level, S16.KIND, start);
		PyramidShape shape = (PyramidShape) built.shape();
		Live.settleLight(level, built.box());
		BlockPos apex = shape.apex().orElseThrow();
		helper.assertTrue(!shape.apexLit() && !level.getBlockState(apex).is(Blocks.GLOWSTONE), "a small one's apex: " + level.getBlockState(apex));
		measure(level, shape, built.box()).check(helper, "16");
		helper.succeed();
	}

	/** 17 v5: the quiet lights on the well's front face in the chunk in front of the crack only; the galleries' own inside. */
	@GameTest(environment = "a1016_02:world/s17", maxTicks = 2400)
	public void the17sSignIsOneQuietSquareInFrontOfTheCrack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Live.Result built = com.forzacode.a1016_02.world.sc2.s17.ArchiveV3TestKit.buildForSigns(level, 0, 5);
		helper.assertTrue(built.shape().quietSquare() != null, "no square: not version 5");
		Sign sign = measure(level, built.shape(), built.box());
		sign.check(helper, "17");
		helper.assertTrue(sign.inside() > 0, "the galleries' lights inside: " + sign.text());
		helper.succeed();
	}

	/** 18 v5: the quiet square in the foot's chunk holding the mouth; nothing lit on the bite; the piece's light inside. */
	@GameTest(maxTicks = 900)
	public void the18sSignIsOneQuietSquareAtTheMouthAndTheBiteIsDark(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x = slotX(1) + 8;
		int z = BASE_Z + 8;
		SelfCreated2HollowTests.Hill hill = SelfCreated2HollowTests.hill(level, x, z, Direction.EAST, 104, 112, 14, false);
		Sc18Config config = new Sc18Config();
		long seed = 0x4518L;
		Start start = new Start(hill.middle().above(2), Direction.EAST,
				HollowShape.variant(false, true, config.shellTop, config.shellSide, config.pillarEvery, 11, config.summitCutFor(seed)), seed);
		Terrains.Frozen frozen = Live.terrain(level);
		HollowShape shape = new HollowShape(start, frozen);
		frozen.freeze(shape.box());
		Live.Result built = Live.place(level, S18.KIND, shape, frozen, start);
		Live.settleLight(level, built.box());
		helper.assertTrue(shape.valid() && shape.version() == HollowShape.QUIET_FROM && shape.foot() != null && shape.quietSquare() != null,
				"valid " + shape.valid() + ", version " + shape.version() + ", foot " + shape.foot());
		Sign sign = measure(level, shape, built.box());
		sign.check(helper, "18");
		helper.succeed();
	}

	/** 19 v5: the lights at the way in's opening only, in its chunk; every other opening dark (its stone ring kept). */
	@GameTest(maxTicks = 600)
	public void the19sSignIsOneQuietSquareAtTheWayInsOpeningOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int px = slotX(2) + 8;
		LinePlan.Segment s = LinePlan.cut(LinePlan.Arm.SOUTH, px, BASE_Z, 512, 0x19B0L, 48, 9, level.getMinY() + 6, level.getMaxY() - 6);
		flat(level, new BoundingBox(px - 6, GRASS, s.t0() - 4, px + 6, s.top(), s.t1() + 4));
		Terrains.Frozen terrain = Live.terrain(level);
		LineShape shape = new LineShape(s, terrain, LineShape.QUIET_FROM);
		helper.assertTrue(shape.version() == LineShape.VERSION && s.holes().size() >= 3, "version " + shape.version() + ", openings " + s.holes());
		Live.Result built = Live.place(level, S19.KIND, shape, terrain, s.start());
		Live.settleLight(level, built.box());
		int stone = 0;
		for (int hole : s.holes()) {
			int low = shape.opening(terrain, hole)[0];
			for (BlockPos cell : shape.ring(hole, low)) {
				stone += level.getBlockState(cell).is(Blocks.STONE) ? 1 : 0;
			}
		}
		helper.assertTrue(stone >= 8 * s.holes().size(), "the openings' stone rings: " + stone);
		measure(level, shape, built.box()).check(helper, "19");
		helper.succeed();
	}

	/**
	 * 20 v4: the quiet square on the chunk holding the doorway's outside cell (facing west: not the building's own chunk);
	 * 20b v2 still reads the floor as lit and finds its lights in that chunk alone.
	 */
	@GameTest(maxTicks = 600)
	public void the20sSignIsOneQuietSquareAtTheDoorwayAndTheFloorStillReadsLit(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int cx = (slotX(3) + 64) & ~15;
		int cz = (BASE_Z + 64) & ~15;
		flat(level, new BoundingBox(cx - 56, GRASS, cz - 56, cx + 56, GRASS + 40, cz + 56));
		FloorSiting.Fit fit = FloorSiting.fit(Live.terrain(level), cx, cz, 64);
		int floor = fit != null ? fit.floor() : GRASS;
		Live.Result built = Live.place(level, S20.KIND, new Start(new BlockPos(cx, floor, cz), Direction.WEST, FloorShape.variant(64), 0x4520L));
		Live.settleLight(level, built.box());
		FloorShape shape = (FloorShape) built.shape();
		Remains.Place place = built.place();
		ChunkPos door = FloorShape.wayInChunk(place);
		helper.assertTrue(shape.version() == FloorShape.QUIET_FROM && !door.equals(ChunkPos.containing(place.anchor())),
				"version " + shape.version() + ", the doorway's chunk " + door + " is the building's");
		Sign sign = measure(level, shape, built.box());
		sign.check(helper, "20");
		helper.assertTrue(FloorAnswers.litFloor(level, place), "20b reads the floor dark");
		BoundingBox sq = shape.square();
		int elsewhere = 0;
		for (int x = sq.minX() >> 4; x <= sq.maxX() >> 4; x++) {
			for (int z = sq.minZ() >> 4; z <= sq.maxZ() >> 4; z++) {
				ChunkPos c = new ChunkPos(x, z);
				if (!c.equals(door)) {
					elsewhere += FloorAnswers.chunkLights(level, place, c).size();
				}
			}
		}
		helper.assertTrue(FloorAnswers.chunkLights(level, place, door).size() == sign.quiet() && elsewhere == 0,
				"20b's lights: " + FloorAnswers.chunkLights(level, place, door).size() + " in the doorway's chunk of " + sign.quiet() + ", " + elsewhere + " elsewhere");
		// A cold floor: worldgen's freeze lays snow after the place is built, on every open cell over the grass. On the lit
		// square every such cell is free (no light in it: no bare spot by day), and the snow stays (under 12: nothing melts).
		BoundingBox lit = shape.quietSquare();
		int open = 0;
		int stayed = 0;
		for (int x = lit.minX(); x <= lit.maxX(); x++) {
			for (int z = lit.minZ(); z <= lit.maxZ(); z++) {
				BlockPos cell = new BlockPos(x, floor + 1, z);
				if (!level.getBlockState(cell.below()).is(Blocks.GRASS_BLOCK)) {
					continue;
				}
				if (!level.getBlockState(cell).isAir()) {
					helper.fail("the cell over the floor at " + cell.toShortString() + " is " + level.getBlockState(cell));
				}
				open++;
				level.setBlock(cell, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.getBlockState(cell).randomTick(level, cell, level.getRandom());
				stayed += level.getBlockState(cell).is(Blocks.SNOW) ? 1 : 0;
			}
		}
		helper.assertTrue(open > 150 && stayed == open, "snow on the lit square: " + stayed + " of " + open + " stayed");
		helper.succeed();
	}
}
