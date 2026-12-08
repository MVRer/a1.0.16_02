package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Seal;
import com.forzacode.a1016_02.world.sc2.kit.Siting;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s18.HollowShape;
import com.forzacode.a1016_02.world.sc2.s18.HollowSiting;
import com.forzacode.a1016_02.world.sc2.s18.S18;
import com.forzacode.a1016_02.world.sc2.s18.Sc18Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.junit.jupiter.api.Test;

/**
 * Unit tests moved down from {@link SelfCreated2HollowTests}: what the hollow does over the real noise of
 * {@link SelfCreated2HollowTests#REAL_SEED} (the overworld's own noise and height, -64 to 319) is a function of the seed's
 * noise alone, so it is checked here without a server. The kind's biomes are its tag's list as the mod's data pack has it
 * ({@code data/a1016_02/tags/worldgen/biome/world/s18.json}; the unit layer binds no data pack tags), and
 * {@link SelfCreated2HollowTests#realStartsAreTheUnitLayersStarts} checks in a real world, through the real tag, that the
 * server's search finds the starts pinned here.
 */
class SelfCreated2HollowTestsUnit {
	/** The default overworld's height. */
	static final LevelHeightAccessor OVERWORLD = LevelHeightAccessor.create(-64, 384);

	private static boolean tagsBound;

	/**
	 * Binds vanilla's own tags (its data pack's {@code data/minecraft/tags}) to the built-in registries, as a server does at
	 * start: the noise reads block tags (its heightmaps skip leaves), and the unit layer binds none. Vanilla only: the
	 * mod's data pack is not read. Once per test JVM.
	 */
	static synchronized void bindVanillaTags() {
		Mc.mod();
		if (tagsBound) {
			return;
		}
		// Vanilla's data as it lies on the class path (the jar that holds data/.mcassetsroot), read as one pack.
		java.nio.file.Path root;
		try {
			java.net.URI uri = net.minecraft.SharedConstants.class.getResource("/data/.mcassetsroot").toURI();
			java.nio.file.Path marker;
			if (uri.getScheme().equals("jar")) {
				java.nio.file.FileSystem fs;
				try {
					fs = java.nio.file.FileSystems.newFileSystem(uri, Map.of());
				} catch (java.nio.file.FileSystemAlreadyExistsException e) {
					fs = java.nio.file.FileSystems.getFileSystem(uri);
				}
				marker = fs.getPath("/data/.mcassetsroot");
			} else {
				marker = java.nio.file.Path.of(uri);
			}
			root = marker.getParent().getParent();
		} catch (java.net.URISyntaxException | java.io.IOException e) {
			throw new IllegalStateException(e);
		}
		net.minecraft.server.packs.PackResources pack = new net.minecraft.server.packs.PathPackResources(new net.minecraft.server.packs.PackLocationInfo("vanilla",
				net.minecraft.network.chat.Component.literal("vanilla"), net.minecraft.server.packs.repository.PackSource.BUILT_IN, Optional.empty()), root);
		net.minecraft.server.packs.resources.ResourceManager resources = new net.minecraft.server.packs.resources.MultiPackResourceManager(
				net.minecraft.server.packs.PackType.SERVER_DATA, List.of(pack));
		// Each built-in registry gets vanilla's tags: a frozen one as a server's reload binds them, one still open (the unit
		// layer freezes none of the game's) as a registry being built binds them (each entry's tags).
		for (net.minecraft.core.Registry<?> registry : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
			List<net.minecraft.core.Registry.PendingTags<?>> pending;
			try {
				pending = net.minecraft.tags.TagLoader.loadTagsForExistingRegistries(resources,
						new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(List.of(registry)));
			} catch (IllegalStateException open) {
				if (registry instanceof net.minecraft.core.WritableRegistry<?> writable) {
					bindOpen(resources, writable);
				}
				continue;
			}
			pending.forEach(net.minecraft.core.Registry.PendingTags::apply);
		}
		if (!net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState().is(net.minecraft.tags.BlockTags.LEAVES)
				|| net.minecraft.world.level.block.Blocks.STONE.defaultBlockState().is(net.minecraft.tags.BlockTags.LEAVES)) {
			throw new IllegalStateException("vanilla's tags not bound from " + root);
		}
		tagsBound = true;
	}

	/**
	 * An open registry's tags: its tag sets bound, and each entry told its tags (what freezing it would do; the holder's
	 * own binding is not public, so it is called reflectively; every entry is bound, an entry in no tag to none).
	 */
	private static <T> void bindOpen(net.minecraft.server.packs.resources.ResourceManager resources, net.minecraft.core.WritableRegistry<T> registry) {
		Map<net.minecraft.tags.TagKey<T>, List<Holder<T>>> tags = net.minecraft.tags.TagLoader.loadTagsForRegistry(resources, registry.key(),
				net.minecraft.tags.TagLoader.ElementLookup.fromWritableRegistry(registry));
		Map<Holder<T>, List<net.minecraft.tags.TagKey<T>>> byEntry = new java.util.HashMap<>();
		tags.forEach((key, entries) -> entries.forEach(entry -> byEntry.computeIfAbsent(entry, e -> new ArrayList<>()).add(key)));
		try {
			java.lang.reflect.Method bind = Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
			bind.setAccessible(true);
			for (Holder.Reference<T> entry : registry.listElements().toList()) {
				bind.invoke(entry, byEntry.getOrDefault(entry, List.of()));
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The overworld's own terrain for {@code seed} at the default height (nothing generated: the noise only), as the game test's. */
	static Terrain realTerrain(long seed) {
		return realWorld(seed).terrain();
	}

	/**
	 * The default overworld's noise for {@code seed} at its height, as {@code Sc2RealNoise.normal} makes it from a level's
	 * registries, here from the vanilla ones (no structure state: nothing here places structures).
	 */
	static Sc2RealNoise.World realWorld(long seed) {
		bindVanillaTags();
		var registries = Mc.registries();
		HolderGetter<NoiseGeneratorSettings> settingsLookup = registries.lookupOrThrow(Registries.NOISE_SETTINGS);
		Holder<NoiseGeneratorSettings> settings = settingsLookup.getOrThrow(NoiseGeneratorSettings.OVERWORLD);
		HolderGetter<MultiNoiseBiomeSourceParameterList> presets = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
		MultiNoiseBiomeSource biomes = MultiNoiseBiomeSource.createFromPreset(presets.getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomes, settings);
		HolderGetter<NormalNoise> noises = registries.lookupOrThrow(Registries.NOISE);
		RandomState random = RandomState.create(noises, seed, settings.value());
		return new Sc2RealNoise.World("normal", seed, generator, random, OVERWORLD, Terrains.noise(generator, random, OVERWORLD), null);
	}

	private record RealStarts(Terrain terrain, List<Start> starts, List<ChunkPos> chunks, List<Double> millis, int asked) {
	}

	private static RealStarts realStartsFound;

	/** The game test's search ({@code SelfCreated2HollowTests.searchRealStarts}), the same chunks in the same order; once a run. */
	private static synchronized RealStarts realStarts() {
		if (realStartsFound != null) {
			return realStartsFound;
		}
		Mc.mod();
		Terrain terrain = realTerrain(SelfCreated2HollowTests.REAL_SEED);
		Sc18Config config = new Sc18Config();
		Predicate<Holder<Biome>> tagged = SelfCreated2HollowTests.tagged();
		List<Start> starts = new ArrayList<>();
		List<ChunkPos> chunks = new ArrayList<>();
		List<Double> millis = new ArrayList<>();
		int asked = 0;
		for (int cx = 54; cx <= 84 && starts.size() < 3; cx += 3) {
			for (int cz = -72; cz <= -42 && starts.size() < 3; cz += 3) {
				asked++;
				long t0 = System.nanoTime();
				ChunkPos chunk = new ChunkPos(cx, cz);
				Optional<Start> found = find(chunk, terrain, config, tagged);
				double ms = (System.nanoTime() - t0) / 1_000_000.0;
				if (found.isPresent()) {
					starts.add(found.get());
					chunks.add(chunk);
					millis.add(ms);
					HollowSiting.create(found.get(), terrain);
				}
			}
		}
		realStartsFound = new RealStarts(terrain, List.copyOf(starts), List.copyOf(chunks), List.copyOf(millis), asked);
		return realStartsFound;
	}

	/** Siting as the game test asks it (its snapshot, world seed 99, random 1), at the overworld's height. */
	static Optional<Start> find(ChunkPos chunk, Terrain terrain, Sc18Config config, Predicate<Holder<Biome>> biomes) {
		Snapshot snapshot = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 7L, Map.of(S18.ID, config));
		return HollowSiting.INSTANCE.find(new Siting.Query(chunk, terrain, snapshot, 99L, RandomSource.create(1L), OVERWORLD.getMinY(), OVERWORLD.getMaxY()),
				biomes);
	}

	/**
	 * The search finds what it found as a game test (3 starts in 29 chunks), and its first start is the one the game test
	 * finds through the real tag in a real world ({@link SelfCreated2HollowTests#REAL_FIRST}).
	 */
	@Test
	void theRealSearchFindsThePinnedStarts() {
		RealStarts real = realStarts();
		System.out.println("[a1016] s18 real starts (unit): " + real.starts() + " in " + real.chunks() + ", " + real.asked() + " chunks asked");
		assertEquals(3, real.starts().size(), "starts");
		assertEquals(29, real.asked(), "chunks asked");
		assertEquals(SelfCreated2HollowTests.REAL_FIRST_CHUNK, real.chunks().getFirst(), "the first start's chunk");
		assertEquals(SelfCreated2HollowTests.REAL_FIRST, real.starts().getFirst(), "the first start");
	}

	/**
	 * R12-5 over the real noise (moved from {@code aShapeReadFromFewerPointsIsTheSameShape}, whose test mountain stays a
	 * game test): each real start's shape read from fewer points of the land is the same shape as read from every point
	 * (the box, the square and its stems, the way in, the opening and its landing, the extra, every column's inside), from
	 * fewer reads; a start loaded again over the same noise is not built again.
	 */
	@Test
	void aShapeReadFromFewerPointsIsTheSameShapeOverTheRealNoise() {
		RealStarts real = realStarts();
		assertTrue(!real.starts().isEmpty(), "no start in the real mountains");
		List<String> wrong = new ArrayList<>();
		long fewer = 0;
		long every = 0;
		for (Start found : real.starts()) {
			Start start = found.withVersion(2);
			Terrain terrain = real.terrain();
			HollowShape a = new HollowShape(start, terrain);
			HollowShape b = HollowShape.readingEveryPoint(start, terrain);
			fewer += a.samples();
			every += b.samples();
			String at = start.origin().toShortString();
			if (!a.box().equals(b.box()) || a.valid() != b.valid() || !a.groveCenter().equals(b.groveCenter()) || !a.stems().equals(b.stems())
					|| !a.wayIn().equals(b.wayIn()) || !a.windowCells().equals(b.windowCells()) || !a.pool().equals(b.pool())
					|| a.snowLanding() != b.snowLanding() || !a.extra().equals(b.extra())) {
				wrong.add(at + ": the shape differs");
				continue;
			}
			BoundingBox box = a.box();
			for (int x = box.minX(); x <= box.maxX() && wrong.size() < 6; x++) {
				for (int z = box.minZ(); z <= box.maxZ(); z++) {
					if (a.column(x, z) != b.column(x, z)) {
						wrong.add(at + ": the column at " + x + " " + z);
						break;
					}
				}
			}
			assertTrue(a.samples() < b.samples(), at + ": read " + a.samples() + " of " + b.samples());
		}
		assertTrue(wrong.isEmpty(), "read from fewer points: " + wrong);
		Start start = real.starts().getFirst();
		assertTrue(HollowSiting.create(start, real.terrain()) == HollowSiting.create(S18.KIND.resolve(start), real.terrain()),
				"a start loaded again over the same noise was built again");
		System.out.println(String.format(Locale.ROOT, "[a1016] s18 reads (real noise): %d of %d points (%.0f %%) over %d shapes", fewer, every,
				100.0 * fewer / every, real.starts().size()));
	}

	/**
	 * Moved from the game test of the same name. Over the real noise's mountains siting finds starts; for each, every taken
	 * cell stays under the land's own top by the shell (at least 3 over it, and 5 or more but in one column in 200 or fewer:
	 * where a cave of the noise opens the land into a pit over it; the land within 3 to the side over its top: so 3 to a
	 * steep side; the seal's 2 on top of that), the way in runs through rock to land at the floor's height, and the box
	 * stays in the world. Prints how long a start took (the 81 samples and the shape).
	 */
	@Test
	void onTheRealNoiseItsMountainsKeepTheirShell() {
		RealStarts real = realStarts();
		assertTrue(!real.starts().isEmpty(), "no start in the real mountains after " + real.asked() + " chunks");
		Terrain terrain = real.terrain();
		List<String> wrong = new ArrayList<>();
		int thinnest = Integer.MAX_VALUE;
		int thin = 0;
		int all = 0;
		for (Start start : real.starts()) {
			HollowShape shape = new HollowShape(start, terrain);
			assertTrue(shape.valid() && HollowSiting.withinHeight(shape.box(), OVERWORLD.getMinY(), OVERWORLD.getMaxY()), "the start: " + start);
			BoundingBox box = shape.box();
			int checked = 0;
			for (int x = box.minX(); x <= box.maxX(); x += 3) {
				for (int z = box.minZ(); z <= box.maxZ(); z += 3) {
					long range = shape.column(x, z);
					if (range == Seal.NONE) {
						continue;
					}
					checked++;
					int hi = Seal.hi(range);
					int over = terrain.ground(x, z) - hi;
					thinnest = Math.min(thinnest, over);
					thin += over < 5 ? 1 : 0;
					all++;
					if (over < 3 && wrong.size() < 10) {
						wrong.add(start.origin().toShortString() + ": " + over + " over it at " + x + " " + z);
					}
					for (int dx = -3; dx <= 3; dx += 3) {
						for (int dz = -3; dz <= 3; dz += 3) {
							if ((dx != 0 || dz != 0) && terrain.ground(x + dx, z + dz) <= hi && wrong.size() < 10) {
								wrong.add(start.origin().toShortString() + ": the side at " + (x + dx) + " " + (z + dz) + " under the top " + hi);
							}
						}
					}
				}
			}
			assertTrue(checked > 100, "only " + checked + " columns taken at " + start.origin().toShortString());
			BlockPos mouth = shape.entrance();
			assertTrue(terrain.ground(mouth.getX(), mouth.getZ()) >= start.origin().getY() + 2 + HollowShape.LINTEL, "the mouth has no rock over it");
		}
		assertTrue(wrong.isEmpty(), "the shell over the real noise: " + wrong);
		assertTrue(thin * 200 <= all, thin + " of " + all + " columns under 5 of rock");
		System.out.println(String.format(Locale.ROOT, "[a1016] s18 on the real noise: %d starts in %d chunks, a start took %s ms, the thinnest rock over it %d, "
				+ "%d of %d columns under 5", real.starts().size(), real.asked(), real.millis(), thinnest, thin, all));
	}
}
