package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Fault;
import com.forzacode.a1016_02.world.sc2.kit.Heights;
import com.forzacode.a1016_02.world.sc2.kit.Overlay;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Writer;
import com.forzacode.a1016_02.world.sc2.s16.PyramidShape;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.LineShape;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.junit.jupiter.api.Test;

/** Round 4's quiet signs (docs/SELF_CREATED_2_R4.md, D-132, R4-S): no world needed. */
class SelfCreated4SignsTestsUnit {
	/**
	 * Round 3's last version of each kind (before R4-S), on SC2-H's world's noise: the start of {@code SelfCreated3KitTests.PINS_R3}
	 * at that version, {@code kind -> origin, facing, variant, seed, version, hash} (the fill hashed as the kit's pins are).
	 * Recorded before R4-S changed anything.
	 */
	static final Map<String, long[]> PINS_R3_LAST = Map.of(
			"s16", new long[] {231172315644007L, 0, 43, 557681789001998997L, 6, -885123911878654892L},
			"s16d", new long[] {345246652268583L, 1, 58, -1863543000281370275L, 6, 6479549455696968510L},
			"s17", new long[] {355417131024410L, 1, 33033232, -3133087234388295187L, 4, -2851985852107071612L},
			"s18", new long[] {279550827724908L, 1, 15095132, 5896614968915553466L, 4, 4813260203152295323L},
			"s20", new long[] {211381105852511L, 0, 12, 1251766057126750657L, 3, 7281246904061496928L});
	/** The line's version 4 (the segment of {@code SelfCreated3HollowFloorTests.PIN3_LINE}). */
	static final long PIN_R3_LAST_LINE = -5174429523691597335L;

	/**
	 * D-117 for round 4: a start made with round 3's last version of each kind (16 and 16d 6, 17 4, 18 4, 19 4, 20 3)
	 * still builds cell for cell as before R4-S, over SC2-H's world's noise.
	 */
	@Test
	void round3sLastVersionsStillBuildAsBefore() {
		// The game's tags with the biomes' (17's piece reads its land's biome) and the items' components, first: the
		// pyramid's own binding then finds them bound.
		Sc2UnitNoise.tags();
		SelfCreated3PyramidTestsUnit.modWithTags();
		Sc2RealNoise.World world = SelfCreated2HollowTestsUnit.realWorld(SelfCreated2HeightsTests.REAL_SEED);
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		List<String> wrong = new ArrayList<>();
		for (String id : List.of("s16", "s16d", "s17", "s18", "s20")) {
			long[] p = PINS_R3_LAST.get(id);
			Start start = new Start(BlockPos.of(p[0]), Direction.from2DDataValue((int) p[1]), (int) p[2], p[3], (int) p[4]);
			long hash = SelfCreated3HollowFloorTestsUnit.fillHash(registries, world, Sc2Kind.get(id).shape(start, world.terrain()));
			if (hash != p[5]) {
				wrong.add(id + " v" + p[4] + " fills to " + hash + "L, pinned " + p[5]);
			}
		}
		Snapshot snapshot = Sc2RealNoise.snapshot(world.seed());
		LinePlan.Segment segment = LinePlan.of(snapshot.seed(), snapshot.salt(), SelfCreated4FindTests.r3Line(), world.minY(), world.maxY()).getFirst();
		long line = SelfCreated3HollowFloorTestsUnit.fillHash(registries, world, new LineShape(segment, world.terrain(), 4));
		if (line != PIN_R3_LAST_LINE) {
			wrong.add("s19 v4 fills to " + line + "L, pinned " + PIN_R3_LAST_LINE);
		}
		assertTrue(wrong.isEmpty(), "pinned versions changed: " + wrong);
	}

	/** Each kind's round 4 version (R4-S): the quiet sign. */
	static final Map<String, Integer> NEW = Map.of("s16", PyramidShape.QUIET_FROM, "s16d", PyramidShape.QUIET_FROM, "s17", 5, "s18", 5, "s20", 4);

	/** A shape filled into an overlay over its window of the noise, every set cell kept, and the noise's own blocks. */
	private record Filled(Shape shape, Overlay overlay, Overlay.Base base) {
	}

	private static Filled fill(Sc2RealNoise.World world, RegistryAccess registries, Shape shape, Overlay.Base base) {
		Overlay overlay = new Overlay(base, true);
		overlay.fill(shape, world.terrain(), registries, Heights.lowest(world.height(), world.generator()), world.maxY(), Optional.empty());
		return new Filled(shape, overlay, base);
	}

	/**
	 * D-132 over SC2-H's world's noise, each kind's round 4 version against its last round 3 version built from the same
	 * start (16 the lit 191, 16d the lit 127 at sea, 17, 18, 19's first segment, 20):
	 * <ul>
	 * <li>every light of the sign stands in the one chunk-aligned 16 x 16 at the way in ({@link Shape#quietSquare}), at
	 * {@link Fault#QUIET}; a light at another level is inside and stands where the old version has the same one (17's
	 * galleries, 18's piece); the square has lights;</li>
	 * <li>no light on the water at sea, none within 3 of 16's mouth, none outside the interior right over the land or in
	 * the water's top cell (worldgen's snow and ice come after the place is built);</li>
	 * <li>every other cell is what the old version builds (the day cuts and the inside), but where the old one's fault
	 * took a plant or snow off the land for a light: the new one leaves the land's own there.</li>
	 * </ul>
	 */
	@Test
	void eachKindsNewVersionLightsOneQuietSquareAtTheWayInAndChangesNothingElse() {
		Sc2UnitNoise.tags();
		SelfCreated3PyramidTestsUnit.modWithTags();
		Sc2RealNoise.World world = SelfCreated2HollowTestsUnit.realWorld(SelfCreated2HeightsTests.REAL_SEED);
		RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
		List<String> wrong = new ArrayList<>();
		List<String> seen = new ArrayList<>();
		for (String id : List.of("s16", "s16d", "s17", "s18", "s20")) {
			long[] p = PINS_R3_LAST.get(id);
			Start old = new Start(BlockPos.of(p[0]), Direction.from2DDataValue((int) p[1]), (int) p[2], p[3], (int) p[4]);
			Shape before = Sc2Kind.get(id).shape(old, world.terrain());
			Shape after = Sc2Kind.get(id).shape(old.withVersion(NEW.get(id)), world.terrain());
			Overlay.Base base = SelfCreated3KitTests.base(world, before);
			compare(id, fill(world, registries, before, base), fill(world, registries, after, base), wrong, seen);
		}
		Snapshot snapshot = Sc2RealNoise.snapshot(world.seed());
		LinePlan.Segment segment = LinePlan.of(snapshot.seed(), snapshot.salt(), SelfCreated4FindTests.r3Line(), world.minY(), world.maxY()).getFirst();
		LineShape line4 = new LineShape(segment, world.terrain(), 4);
		LineShape line5 = new LineShape(segment, world.terrain(), LineShape.QUIET_FROM);
		Overlay.Base base = SelfCreated3KitTests.base(world, line4);
		compare("s19", fill(world, registries, line4, base), fill(world, registries, line5, base), wrong, seen);
		System.out.println("[a1016] sc4 signs: " + seen);
		assertTrue(wrong.isEmpty(), "the new versions: " + wrong.subList(0, Math.min(12, wrong.size())));
	}

	/** {@link #eachKindsNewVersionLightsOneQuietSquareAtTheWayInAndChangesNothingElse} for one kind. */
	private static void compare(String id, Filled old, Filled now, List<String> wrong, List<String> seen) {
		BoundingBox square = now.shape().quietSquare();
		if (old.shape().quietSquare() != null || square == null || !Fault.chunkAligned(square) || square.getXSpan() != 16 || square.getZSpan() != 16) {
			wrong.add(id + ": the square " + square + ", the old one's " + old.shape().quietSquare());
			return;
		}
		LongOpenHashSet keys = new LongOpenHashSet(old.overlay().cells().keySet());
		keys.addAll(now.overlay().cells().keySet());
		List<BlockPos> mouth = now.shape() instanceof PyramidShape pyramid ? pyramid.wayIn() : List.of();
		int quiet = 0;
		int inside = 0;
		int other = 0;
		int oldLights = 0;
		for (long key : keys) {
			int x = BlockPos.getX(key);
			int y = BlockPos.getY(key);
			int z = BlockPos.getZ(key);
			BlockState a = old.overlay().get(x, y, z);
			BlockState b = now.overlay().get(x, y, z);
			oldLights += Fault.isLight(a) ? 1 : 0;
			if (Fault.isLight(b)) {
				int level = b.getValue(LightBlock.LEVEL);
				if (level == Fault.QUIET) {
					quiet++;
					if (x < square.minX() || x > square.maxX() || z < square.minZ() || z > square.maxZ()) {
						wrong.add(id + ": a light out of the square at " + x + " " + y + " " + z);
					}
					if (b.getValue(BlockStateProperties.WATERLOGGED) || id.equals("s16d") && now.overlay().get(x, y - 1, z).is(Blocks.WATER)) {
						wrong.add(id + ": a light in or on the water at " + x + " " + y + " " + z);
					}
					BlockState under = now.overlay().get(x, y - 1, z);
					if (!now.shape().interior().contains(x, y, z) && !(under.isAir() || Fault.isLight(under) || under.is(Blocks.WATER)
							|| under.canBeReplaced() && under.getFluidState().isEmpty())) {
						// The cell over the land stays free (worldgen's snow comes after the place; ice on the water's top cell).
						wrong.add(id + ": a light right over the land at " + x + " " + y + " " + z + " (" + under + ")");
					}
					for (BlockPos m : mouth) {
						if (Math.max(Math.abs(m.getX() - x), Math.max(Math.abs(m.getY() - y), Math.abs(m.getZ() - z))) <= PyramidShape.MOUTH_DARK) {
							wrong.add(id + ": a light by the mouth at " + x + " " + y + " " + z);
							break;
						}
					}
				} else if (now.shape().interior().contains(x, y, z) && a.equals(b)) {
					inside++;
				} else {
					other++;
					if (other <= 3) {
						wrong.add(id + ": a light of " + level + " at " + x + " " + y + " " + z + (now.shape().interior().contains(x, y, z) ? " inside, was " + a : " outside"));
					}
				}
				continue;
			}
			if (a.equals(b) || Fault.isLight(a)) {
				continue;
			}
			BlockState land = old.base().at(x, y, z);
			if (a.isAir() && b.equals(land) && land.canBeReplaced() && land.getFluidState().isEmpty()) {
				continue;
			}
			if (wrong.size() < 40) {
				wrong.add(id + ": " + x + " " + y + " " + z + " was " + a + ", now " + b);
			}
		}
		if (quiet < 4) {
			wrong.add(id + ": " + quiet + " lights in the square");
		}
		seen.add(id + " v" + now.shape().getClass().getSimpleName() + ": " + quiet + " quiet lights (" + oldLights + " before), " + inside + " inside kept");
	}

	// --- the apex (D-132: large and huge only) ---

	/** A flat world's blocks: stone under the ground, grass (sand under water) on it, water up to {@code water}, air over. */
	private static Overlay.Base flatBase(int ground, int water) {
		BlockState stone = Blocks.STONE.defaultBlockState();
		BlockState top = water == Integer.MIN_VALUE ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.SAND.defaultBlockState();
		BlockState wet = Blocks.WATER.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		return (x, y, z) -> y < ground ? stone : y == ground ? top : y <= water ? wet : air;
	}

	/** Flat land at {@code ground} (water to {@code water} over it at sea), plains or ocean. */
	private static Terrain flatTerrain(int ground, int water, boolean ocean) {
		Holder<Biome> biome = Mc.registries().lookupOrThrow(Registries.BIOME).getOrThrow(ocean ? Biomes.OCEAN : Biomes.PLAINS);
		return new Terrain() {
			@Override
			public int seaLevel() {
				return 63;
			}

			@Override
			public int minY() {
				return -64;
			}

			@Override
			public int ground(int x, int z) {
				return ground;
			}

			@Override
			public int surface(int x, int z) {
				return Math.max(ground, water);
			}

			@Override
			public Holder<Biome> biome(int x, int y, int z) {
				return biome;
			}

			@Override
			public BlockState block(int x, int y, int z) {
				return y < ground ? Blocks.STONE.defaultBlockState() : y == ground ? Blocks.GRASS_BLOCK.defaultBlockState()
						: y <= water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
			}
		};
	}

	/**
	 * D-132's apex light: a lit pyramid's 3 x 3 top is glowstone from version 7 only on the large and huge sizes (the 127
	 * and the 191, on land and at sea), plain on the 63 and the 95 (at sea too, medium); version 6 lights every lit one
	 * (old starts keep it); an unlit one never.
	 */
	@Test
	void theApexIsLitOnlyOnTheLargeAndHugeSizes() {
		SelfCreated3PyramidTestsUnit.modWithTags();
		List<String> wrong = new ArrayList<>();
		for (boolean sea : new boolean[] {false, true}) {
			int ground = sea ? 30 : 70;
			int water = sea ? 62 : Integer.MIN_VALUE;
			Terrain terrain = flatTerrain(ground, water, sea);
			for (int size = 0; size < PyramidShape.BASES.length; size++) {
				for (int version : new int[] {6, PyramidShape.QUIET_FROM}) {
					for (boolean light : new boolean[] {true, false}) {
						BlockPos centre = new BlockPos(16 * (200 + 40 * size) + 8, ground + 1, 16 * (sea ? 80 : 40) + 8 + (version == 6 ? 0 : 640) + (light ? 0 : 1280));
						PyramidShape shape = new PyramidShape(new Start(centre, Direction.EAST, PyramidShape.variant(size, false, light, sea, 1), 0xA9E7L + size, version), terrain);
						BlockPos apex = shape.apex().orElseThrow();
						Overlay overlay = new Overlay(flatBase(ground, water));
						overlay.fill(shape, terrain, RegistryAccess.EMPTY, -64, 320, Optional.of(new BoundingBox(apex.getX() - 1, apex.getY() - 1, apex.getZ() - 1,
								apex.getX() + 1, apex.getY() + 1, apex.getZ() + 1)));
						boolean glow = overlay.get(apex.getX(), apex.getY(), apex.getZ()).is(Blocks.GLOWSTONE);
						boolean want = light && (version == 6 || size >= 2);
						if (glow != want || shape.apexLit() != want || (size >= 2) != shape.sizeClass().big()) {
							wrong.add((sea ? "sea " : "land ") + PyramidShape.BASES[size] + " v" + version + (light ? " lit" : " unlit") + ": " + overlay.get(apex.getX(),
									apex.getY(), apex.getZ()) + ", class " + shape.sizeClass());
						}
					}
				}
			}
		}
		assertTrue(wrong.isEmpty(), "the apex: " + wrong);
	}

	// --- the quiet fault itself ---

	/**
	 * {@link Fault#quiet} on a made-up chunk: grass, short grass on some columns, snow on others, a pond, a tree's leaves
	 * over a corner. Lights on the grid ({@value Fault#GRID}, inset {@value Fault#INSET}) at {@link Fault#QUIET}, each two
	 * over its column's land (the plant or the snow in the cell between kept, or the cell left as air for worldgen's snow;
	 * under the leaves too), in the air over the pond only when asked (its water left to freeze); nothing else written; a
	 * second fill over the first changes nothing.
	 */
	@Test
	void theQuietFaultSetsOnlyItsLightsOverThePlantsAndTheSnow() {
		Mc.mod();
		int g = 64;
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState tuft = Blocks.SHORT_GRASS.defaultBlockState();
		BlockState snow = Blocks.SNOW.defaultBlockState();
		BlockState water = Blocks.WATER.defaultBlockState();
		BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState stone = Blocks.STONE.defaultBlockState();
		// x 0..15, z 0..15 of chunk (10, 10): a pond at x 10..15 z 10..15 (its top at g), leaves at y g + 5 over x 0..4 z 0..4.
		Overlay.Base base = (x, y, z) -> {
			int lx = x - 160;
			int lz = z - 160;
			boolean pond = lx >= 10 && lz >= 10;
			if (y < g - (pond ? 2 : 0)) {
				return stone;
			}
			if (pond) {
				return y <= g ? water : air;
			}
			if (y == g) {
				return grass;
			}
			if (y == g + 1) {
				return Math.floorMod(lx, 2) == 0 ? tuft : Math.floorMod(lz, 2) == 0 ? snow : air;
			}
			if (y == g + 5 && lx <= 4 && lz <= 4 && lx >= 0 && lz >= 0) {
				return leaves;
			}
			return air;
		};
		BoundingBox square = Fault.chunkSquare(165, 165, g - 8, g + 16);
		Terrain terrain = flatTerrain(g, Integer.MIN_VALUE, false);
		List<String> wrong = new ArrayList<>();
		for (boolean wet : new boolean[] {false, true}) {
			Overlay overlay = new Overlay(base);
			Writer w = overlay.writer(new BoundingBox(160, -64, 160, 175, 319, 175), terrain, RegistryAccess.EMPTY);
			List<BlockPos> set = Fault.quiet(w, square, g + 16, wet);
			int dry = 0;
			int inWater = 0;
			for (it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<BlockState> e : overlay.cells().long2ObjectEntrySet()) {
				BlockPos pos = BlockPos.of(e.getLongKey());
				BlockState state = e.getValue();
				int lx = pos.getX() - 160;
				int lz = pos.getZ() - 160;
				if (!Fault.isLight(state) || state.getValue(LightBlock.LEVEL) != Fault.QUIET || (lx - Fault.INSET) % Fault.GRID != 0 || (lz - Fault.INSET) % Fault.GRID != 0) {
					wrong.add((wet ? "wet " : "") + "not a light on the grid at " + pos.toShortString() + ": " + state);
					continue;
				}
				BlockState under = overlay.get(pos.getX(), pos.getY() - 1, pos.getZ());
				BlockState land = overlay.get(pos.getX(), pos.getY() - 2, pos.getZ());
				BlockState was = base.at(pos.getX(), pos.getY(), pos.getZ());
				if (state.getValue(BlockStateProperties.WATERLOGGED) || !was.isAir()) {
					wrong.add("a light at " + pos.toShortString() + " in " + was + ": " + state);
				} else if (under.is(Blocks.WATER)) {
					inWater++;
					if (!wet || pos.getY() != g + 1) {
						wrong.add("a light over the water at " + pos.toShortString());
					}
				} else {
					dry++;
					// Over the land's cell (air, the plant or the snow: never the land itself), the land two under.
					if (!(under.isAir() || under.is(Blocks.SHORT_GRASS) || under.is(Blocks.SNOW)) || !land.is(Blocks.GRASS_BLOCK) || pos.getY() != g + 2) {
						wrong.add("a light at " + pos.toShortString() + " over " + under + " over " + land);
					}
				}
			}
			int expectDry = 0;
			int expectWet = 0;
			for (int lx = Fault.INSET; lx <= 15 - Fault.INSET; lx += Fault.GRID) {
				for (int lz = Fault.INSET; lz <= 15 - Fault.INSET; lz += Fault.GRID) {
					if (lx >= 10 && lz >= 10) {
						expectWet += wet ? 1 : 0;
					} else {
						expectDry++;
					}
				}
			}
			if (dry != expectDry || inWater != expectWet || set.size() != dry + inWater) {
				wrong.add((wet ? "wet: " : "dry: ") + dry + " dry and " + inWater + " wet lights, " + set.size() + " set; want " + expectDry + " and " + expectWet);
			}
			Overlay again = new Overlay((x, y, z) -> overlay.get(x, y, z));
			Fault.quiet(again.writer(new BoundingBox(160, -64, 160, 175, 319, 175), terrain, RegistryAccess.EMPTY), square, g + 16, wet);
			if (again.changed() != 0) {
				wrong.add((wet ? "wet: " : "dry: ") + "a second fill changed " + again.changed());
			}
		}
		assertTrue(wrong.isEmpty(), "the quiet fault: " + wrong.subList(0, Math.min(10, wrong.size())));
	}
}
