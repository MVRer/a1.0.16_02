package com.forzacode.a1016_02.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Heights;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Structure;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link SelfCreated2HeightsTests} (no world needed). */
class SelfCreated2HeightsTestsUnit {
	/** The registries, the mod's content and the game's tags (the noise tests read them; the guard's need the bootstrap). */
	@org.junit.jupiter.api.BeforeAll
	static void boot() {
		Sc2UnitNoise.tags();
	}

	/**
	 * A cell a place's fill read or set in a chunk is kept from every other chunk's decoration until its chunk is
	 * finished: a neighbour's write is refused, the chunk's own decoration and the place's own writes pass, other cells
	 * and other dimensions are untouched, and a finished chunk is free again. (The client run with
	 * {@code -Da1016_02.sc2real} generates real places with every feature round them: nothing written into them after.)
	 */
	@Test
	void laterWorldgenCannotWriteIntoAPlacesCells() {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim = net.minecraft.world.level.Level.OVERWORLD;
		BlockPos cell = new BlockPos(-2_600_000 + 5, 70, 2_600_000 + 7);
		ChunkPos home = new ChunkPos(cell.getX() >> 4, cell.getZ() >> 4);
		ChunkPos neighbour = new ChunkPos(home.x() + 1, home.z());
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, cell, -64, 384);
		try {
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell), "a neighbour's decoration wrote into it");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, home, cell), "its own chunk's decoration was refused");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell.above()), "a cell nobody guards");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(net.minecraft.world.level.Level.NETHER, neighbour, cell), "another dimension");
			boolean[] own = {true};
			com.forzacode.a1016_02.world.sc2.kit.Guard.asOwn(() -> own[0] = com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell));
			assertFalse(own[0], "the place's own write was refused");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.guarded(dim, home) == 1, "one cell guarded");
		} finally {
			com.forzacode.a1016_02.world.sc2.kit.Guard.finished(dim, home);
		}
		assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell), "a finished chunk is still guarded");
	}
	/**
	 * R12-13: a chunk's guard holds bits only for the 16-high sections a place touched, so a data pack's 4 064-high level
	 * costs no more than the default one: a cell at the very bottom and one at the very top are two sections, both kept,
	 * the cells between them unguarded.
	 */
	@Test
	void aGuardHoldsOnlyTheSectionsAPlaceTouched() {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim = net.minecraft.world.level.Level.OVERWORLD;
		BlockPos low = new BlockPos(-2_600_112 + 3, -2032, 2_600_096 + 13);
		BlockPos high = new BlockPos(low.getX() + 9, 2031, low.getZ() - 6);
		ChunkPos home = new ChunkPos(low.getX() >> 4, low.getZ() >> 4);
		ChunkPos neighbour = new ChunkPos(home.x(), home.z() + 1);
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, low, -2032, 4064);
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, high, -2032, 4064);
		try {
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home) == 2, "sections held: "
					+ com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home));
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.guarded(dim, home) == 2, "two cells guarded");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, low), "the bottom cell");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, high), "the top cell");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, low.above()), "a cell of the bottom section");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, new BlockPos(low.getX(), 0, low.getZ())),
					"a cell between them");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, high.above()), "over the level's top");
		} finally {
			com.forzacode.a1016_02.world.sc2.kit.Guard.finished(dim, home);
		}
		assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home) == 0, "a finished chunk keeps its sections");
	}

	// --- the noise read in volumes and whole (moved down from the game tests: they read only the vanilla noise) ---

	/**
	 * The kit's volume read of the noise ({@link com.forzacode.a1016_02.world.sc2.kit.NoiseVolume}) gives every block the
	 * generator's own column read gives, and so the same ground and surface: over the default world's mountains, sea and
	 * plains, the amplified and the large-biome presets and a short world.
	 */
	@Test
	void theNoiseReadInVolumesIsTheGeneratorsOwnColumns() {
		Sc2UnitNoise.tags();
		List<Sc2RealNoise.World> worlds = List.of(Sc2UnitNoise.normal(SelfCreated2HeightsTests.REAL_SEED), Sc2UnitNoise.normal(1L),
				Sc2UnitNoise.of("amplified", SelfCreated2HeightsTests.REAL_SEED, -64, 384), Sc2UnitNoise.of("large", 7L, -64, 384),
				Sc2UnitNoise.withHeight(Sc2UnitNoise.normal(SelfCreated2HeightsTests.REAL_SEED), 0, 256));
		List<String> wrong = SelfCreated2HeightsTests.volumesAgainstColumns(worlds, SelfCreated2HeightsTests.VOLUME_CENTRES);
		assertTrue(wrong.isEmpty(), "the volume differs from the columns: " + wrong);
	}

	/**
	 * The kit's noise terrain answers a chunk read whole (once a thread asks about it often) exactly as column by column:
	 * ground, surface and blocks, over 120 chunks of five worlds (mountains, sea, rivers, amplified, large biomes, short).
	 * A shape's terrain must be the same whatever order a thread asks in, or two chunks of one place would disagree.
	 */
	@Test
	void theNoiseTerrainReadWholeAnswersAsColumnByColumn() {
		Sc2UnitNoise.tags();
		List<Sc2RealNoise.World> worlds = List.of(Sc2UnitNoise.normal(SelfCreated2HeightsTests.REAL_SEED), Sc2UnitNoise.normal(20261024L),
				Sc2UnitNoise.of("amplified", 1L, -64, 384), Sc2UnitNoise.of("large", SelfCreated2HeightsTests.REAL_SEED, -64, 384),
				Sc2UnitNoise.withHeight(Sc2UnitNoise.normal(1L), 0, 256));
		List<String> wrong = SelfCreated2HeightsTests.wholeAgainstColumns(worlds, 24);
		assertTrue(wrong.isEmpty(), "read whole differs: " + wrong);
	}

	// --- every shape the same whatever the order of its terrain's reads ---

	/** The generator's own answers the order check asked, recorded on the game test server (see {@link Oracle#read}). */
	static final String ORACLE = "/com/forzacode/a1016_02/world/sc2_heights_order_oracle.txt.gz";

	/**
	 * Every kind's first start on the default world of {@link SelfCreated2HeightsTests#REAL_SEED} (as the server's data
	 * pack places them; recorded with the oracle): the kit sites it again here on the same vanilla noise (the same box as
	 * on the server), and its shape made over the kit's noise terrain (which reads a chunk whole once it is asked often, in
	 * whatever order a thread asks) is the shape made over the generator's own column reads: the same box, the same place,
	 * every cell alike. A shape that depended on the order would build two halves of different places. The generator's
	 * answers are the ones it gave on the server ({@code SelfCreated2HeightsTests.theOrderOracleRecordedWhenAsked}); a read
	 * they never answered fails, and the oracle is recorded again.
	 */
	@Test
	void everyShapeIsTheSameWhateverOrderItsTerrainIsRead() {
		Sc2UnitNoise.tags();
		Sc2RealNoise.World world = Sc2UnitNoise.normal(SelfCreated2HeightsTests.REAL_SEED);
		Oracle oracle = Oracle.read();
		Snapshot snapshot = Sc2RealNoise.snapshot(world.seed());
		int lowest = Heights.lowest(world.height(), world.generator());
		List<String> wrong = new ArrayList<>();
		try {
			for (Oracle.Recorded r : oracle.starts().values()) {
				Sc2Kind kind = Sc2Kind.get(r.kind());
				assertTrue(kind != null && Snapshot.refusal(snapshot, kind, r.chunk()) == null, r.kind() + " at " + r.chunk() + ": no kind, or refused by the gates");
				Sc2Structure.Sited sited = Sc2Structure.site(kind, SelfCreated2HeightsTests.query(world, r.chunk(), snapshot, lowest, world.maxY()));
				assertTrue(sited.made() && sited.shape().box().equals(r.box()), r.kind() + " at " + r.chunk() + " sited here " + sited.why() + " "
						+ (sited.shape() == null ? "" : sited.shape().box()) + ", on the server " + r.box() + ": record the oracle again");
				SelfCreated2HeightsTests.sameWhateverTheOrder(world, kind, sited.shape(), sited.start(), oracle.terrain(world, r), RegistryAccess.EMPTY, wrong);
			}
		} finally {
			Snapshot.install(null);
		}
		assertTrue(oracle.starts().size() >= 5, "starts recorded: " + oracle.starts().keySet());
		// Every kind a structure places (each registered kind but the features and the demo) has its first start recorded:
		// a kind added later is checked once the oracle is recorded again.
		java.util.Set<String> kinds = new java.util.TreeSet<>();
		for (Sc2Kind kind : Sc2Kind.all()) {
			if (!SelfCreated2HeightsTests.FEATURE_KINDS.contains(kind.id()) && !SelfCreated2HeightsTests.NO_NATURAL_START.contains(kind.id())) {
				kinds.add(kind.id());
			}
		}
		assertTrue(kinds.size() >= 5 && oracle.starts().keySet().containsAll(kinds), "kinds without a recorded start: " + kinds + " / " + oracle.starts().keySet()
				+ ": record the oracle again (" + ORACLE + ")");
		assertTrue(wrong.isEmpty(), "shapes differ with the order of the reads: " + wrong);
	}

	/** The recorded generator answers, by start. */
	record Oracle(Map<String, Recorded> starts) {
		/** One start's: its chunk, the box the server's kit gave it, and what its order check asked of the generator. */
		record Recorded(String kind, ChunkPos chunk, BoundingBox box, Map<Long, Integer> grounds, Map<Long, Integer> surfaces, Map<Long, BlockState[]> columns) {
		}

		/**
		 * Reads {@link #ORACLE}. To record it again: {@code ./gradlew runGameTest
		 * -Ptests=SelfCreated2HeightsTests.theOrderOracleRecordedWhenAsked -Pask.sc2oracle=<absolute path of
		 * src/test/resources/com/forzacode/a1016_02/world/sc2_heights_order_oracle.txt.gz>}.
		 */
		static Oracle read() {
			Map<String, Recorded> starts = new LinkedHashMap<>();
			Map<String, BlockState> blocks = new HashMap<>();
			try (InputStream in = SelfCreated2HeightsTestsUnit.class.getResourceAsStream(ORACLE);
					BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8))) {
				Recorded r = null;
				for (String line = reader.readLine(); line != null; line = reader.readLine()) {
					if (line.isEmpty() || line.startsWith("#")) {
						continue;
					}
					String[] t = line.split(" ");
					switch (t[0]) {
						case "start" -> {
							r = new Recorded(t[1], new ChunkPos(Integer.parseInt(t[2]), Integer.parseInt(t[3])), new BoundingBox(Integer.parseInt(t[4]),
									Integer.parseInt(t[5]), Integer.parseInt(t[6]), Integer.parseInt(t[7]), Integer.parseInt(t[8]), Integer.parseInt(t[9])),
									new HashMap<>(), new HashMap<>(), new HashMap<>());
							starts.put(r.kind(), r);
						}
						case "g", "s" -> {
							int x = Integer.parseInt(t[1]);
							int z0 = Integer.parseInt(t[2]);
							Map<Long, Integer> into = t[0].equals("g") ? r.grounds() : r.surfaces();
							for (int i = 3; i < t.length; i++) {
								into.put(ChunkPos.pack(x, z0 + i - 3), Integer.parseInt(t[i]));
							}
						}
						case "c" -> {
							List<BlockState> column = new ArrayList<>();
							for (int i = 3; i < t.length; i++) {
								int star = t[i].lastIndexOf('*');
								BlockState state = blocks.computeIfAbsent(t[i].substring(0, star),
										id -> BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState());
								for (int n = Integer.parseInt(t[i].substring(star + 1)); n > 0; n--) {
									column.add(state);
								}
							}
							r.columns().put(ChunkPos.pack(Integer.parseInt(t[1]), Integer.parseInt(t[2])), column.toArray(BlockState[]::new));
						}
						default -> throw new IllegalStateException("the oracle's line: " + line);
					}
				}
			} catch (IOException e) {
				throw new IllegalStateException("reading " + ORACLE, e);
			}
			return new Oracle(starts);
		}

		/**
		 * The generator's recorded answers for this start as a terrain (its biomes the world's noise terrain's, as on the
		 * server): a read they never answered throws.
		 */
		Terrain terrain(Sc2RealNoise.World world, Recorded r) {
			return new Terrain() {
				@Override
				public int seaLevel() {
					return world.generator().getSeaLevel();
				}

				@Override
				public int minY() {
					return world.minY();
				}

				@Override
				public int ground(int x, int z) {
					return answer(r.grounds(), x, z, "ground");
				}

				@Override
				public int surface(int x, int z) {
					return answer(r.surfaces(), x, z, "surface");
				}

				@Override
				public Holder<Biome> biome(int x, int y, int z) {
					return world.terrain().biome(x, y, z);
				}

				@Override
				public BlockState block(int x, int y, int z) {
					if (y < world.minY() || y > world.maxY()) {
						return Blocks.AIR.defaultBlockState();
					}
					BlockState[] column = r.columns().get(ChunkPos.pack(x, z));
					if (column == null) {
						throw missed(x, z, "column");
					}
					return column[y - world.minY()];
				}

				private int answer(Map<Long, Integer> heights, int x, int z, String what) {
					Integer h = heights.get(ChunkPos.pack(x, z));
					if (h == null) {
						throw missed(x, z, what);
					}
					return h;
				}

				private IllegalStateException missed(int x, int z, String what) {
					return new IllegalStateException(r.kind() + " asked the " + what + " at " + x + " " + z + ", which the recorded oracle never answered "
							+ "(its shape or siting changed): record the oracle again (" + ORACLE + ")");
				}
			};
		}
	}
}
