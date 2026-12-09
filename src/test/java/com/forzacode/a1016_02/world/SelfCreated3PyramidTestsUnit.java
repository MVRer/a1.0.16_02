package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Fault;
import com.forzacode.a1016_02.world.sc2.kit.Overlay;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s16.PyramidShape;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.material.Fluids;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3PyramidTests} (no world needed). */
class SelfCreated3PyramidTestsUnit {
	/**
	 * {@link Mc#mod()}, then what a server binds at start that the noise and the fills need: the vanilla data pack's tags of
	 * the blocks, fluids and items (the noise's heightmaps ask for {@code #minecraft:leaves}; the mod's data pack adds no
	 * tags to these, only biome tags, so they are the game's), and the items' default components (the depths' chest holds
	 * item stacks). Each only if not bound yet (by this or any other test class in the same JVM): asked of the registry
	 * itself, not of a flag here. It leaves those three registries frozen for the JVM's later tests, as in a game.
	 */
	static synchronized void modWithTags() {
		Mc.mod();
		boolean blocks = bound(Blocks.OAK_LEAVES.builtInRegistryHolder());
		boolean fluids = bound(Fluids.WATER.builtInRegistryHolder());
		boolean items = bound(Items.OAK_LOG.builtInRegistryHolder());
		if (!blocks || !fluids || !items) {
			try (MultiPackResourceManager vanilla = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()
					.fullResources()))) {
				if (!blocks) {
					bind(vanilla, BuiltInRegistries.BLOCK);
				}
				if (!fluids) {
					bind(vanilla, BuiltInRegistries.FLUID);
				}
				if (!items) {
					bind(vanilla, BuiltInRegistries.ITEM);
				}
			}
		}
		if (!Items.OAK_LOG.builtInRegistryHolder().areComponentsBound()) {
			// The items' default components (a chest's stock in the depths is item stacks), as a server binds them.
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(Mc.registries()).forEach(DataComponentInitializers.PendingComponents::apply);
		}
	}

	/** True if this holder's registry has its tags bound (asking an unbound one throws). */
	private static boolean bound(Holder.Reference<?> holder) {
		try {
			holder.tags();
			return true;
		} catch (IllegalStateException e) {
			return false;
		}
	}

	/**
	 * Binds the pack's tags of one built-in registry and freezes it, as the game does before a world: the unit layer leaves
	 * the built-in registries open after the mod's initializer (which has registered everything by then), and an open
	 * registry's tags reach its holders when it freezes.
	 */
	@SuppressWarnings("unchecked")
	private static <T> void bind(MultiPackResourceManager pack, Registry<T> registry) {
		MappedRegistry<T> open = (MappedRegistry<T>) registry;
		open.bindTags(TagLoader.loadTagsForRegistry(pack, registry.key(), (TagLoader.ElementLookup<Holder<T>>) TagLoader.ElementLookup.fromFrozenRegistry(
				registry)));
		open.freeze();
	}

	/**
	 * The default overworld's noise for {@code seed}, -64 to 319, from the vanilla registries ({@code Sc2RealNoise.normal}
	 * without a level: the same settings, noises and biome source; no structure placements).
	 */
	static Sc2RealNoise.World normal(long seed) {
		HolderLookup.Provider registries = Mc.registries();
		Holder<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
		HolderGetter<MultiNoiseBiomeSourceParameterList> lists = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
		MultiNoiseBiomeSource biomes = MultiNoiseBiomeSource.createFromPreset(lists.getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomes, settings);
		HolderGetter<NormalNoise> noises = registries.lookupOrThrow(Registries.NOISE);
		RandomState random = RandomState.create(noises, seed, settings.value());
		LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
		// No structure placements: the check never asks them (and their biome tags are not bound here).
		return new Sc2RealNoise.World("normal", seed, generator, random, height, Terrains.noise(generator, random, height), null);
	}

	@Test
	void theSlotFillsAsBeforeWithoutReadingTheChunksInFront() {
		modWithTags();
		List<PyramidSlotCheck.Found> starts = PyramidSlotCheck.fixture();
		assertFalse(starts.isEmpty(), "no starts");
		// The pyramid's fill (its depths too) never reads the registries (books and enchantments are other kinds'): none here.
		PyramidSlotCheck.Tally tally = PyramidSlotCheck.check(RegistryAccess.EMPTY, SelfCreated3PyramidTestsUnit::normal, starts);
		assertTrue(tally.holds(), tally.toString());
		assertTrue(tally.slots() >= PyramidSlotCheck.MAX_SLOTS, "the table covers " + tally.slots() + " slots");
	}

	// --- 16 v4 on flat land, in an overlay (moved down from the game tests: no world needed) ---

	/** Writers keep the registries for books and enchantments; the pyramid never asks them. */
	private static final RegistryAccess NO_REGISTRIES = RegistryAccess.EMPTY;

	/** A flat world's blocks: stone under the ground, grass (sand under water) on it, water up to {@code water}, air over. */
	private static Overlay.Base flatBase(int ground, int water) {
		BlockState stone = Blocks.STONE.defaultBlockState();
		BlockState top = water == Integer.MIN_VALUE ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.SAND.defaultBlockState();
		BlockState wet = Blocks.WATER.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		return (x, y, z) -> y < ground ? stone : y == ground ? top : y <= water ? wet : air;
	}

	/** A terrain of the test's own: the ground and the water's top by column, plains (or an ocean): the game test's, its biome from the vanilla registries. */
	private static Terrain flatTerrain(IntBinaryOperator ground, IntBinaryOperator surface, boolean ocean) {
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
				return ground.applyAsInt(x, z);
			}

			@Override
			public int surface(int x, int z) {
				return Math.max(ground.applyAsInt(x, z), surface.applyAsInt(x, z));
			}

			@Override
			public Holder<Biome> biome(int x, int y, int z) {
				return biome;
			}

			@Override
			public BlockState block(int x, int y, int z) {
				int g = ground.applyAsInt(x, z);
				return y < g ? Blocks.STONE.defaultBlockState() : y == g ? Blocks.GRASS_BLOCK.defaultBlockState()
						: y <= surface.applyAsInt(x, z) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
			}
		};
	}

	/**
	 * 16 v4's sign (D-110) on an open 95 and a sealed one: the chunk-aligned 16-wide strip of the way in's face holding the
	 * mouth stands one back and is laid fresh (plain brick a course under where the face was); the lighting fault over the
	 * strip and the chunk at its foot (lights on the surface, never in the mass, none within 3 of the mouth, which stays
	 * open); outside the strip the face where it was. The sealed one: the same strip and light, no mouth.
	 */
	@Test
	void theStripStandsBackAndIsLitOnOpenAndSealed() {
		modWithTags();
		List<String> wrong = new ArrayList<>();
		for (boolean sealed : new boolean[] {false, true}) {
			BlockPos centre = new BlockPos(16 * 300 + 8, 71, 16 * (sealed ? 60 : 40) + 8);
			Overlay overlay = new Overlay(flatBase(70, Integer.MIN_VALUE));
			Terrain flat = flatTerrain((x, z) -> 70, (x, z) -> 70, false);
			PyramidShape shape = new PyramidShape(new com.forzacode.a1016_02.world.sc2.kit.Start(centre, net.minecraft.core.Direction.EAST,
					PyramidShape.variant(1, sealed, false, false, 1), 0x5791L, 4), flat);
			overlay.fill(shape, flat, NO_REGISTRIES, -64, 320, Optional.empty());
			int r = shape.halfWidth();
			int y0 = shape.baseY();
			BoundingBox band = shape.litBand();
			// The strip: one back, fresh brick under; just outside it, the face where it was (but for his wear).
			int outside = 0;
			int standing = 0;
			for (int f = 12; f <= r - 4; f++) {
				for (int side = -6; side <= 7; side += 13) {
					BlockPos old = shape.local(side, r - f, f);
					if (!shape.inStrip(old.getX(), old.getZ())) {
						wrong.add((sealed ? "sealed: " : "") + "not in the strip " + side + ", " + f);
						continue;
					}
					BlockState was = overlay.get(old.getX(), old.getY(), old.getZ());
					BlockState under = overlay.get(old.getX(), old.getY() - 1, old.getZ());
					if (!(was.isAir() || Fault.isLight(was)) || !under.is(Blocks.BRICKS)) {
						wrong.add((sealed ? "sealed: " : "") + "the strip at " + side + ", " + f + ": " + was + " over " + under);
					}
					for (int more = 2; more <= 4; more++) {
						BlockPos beside = shape.local(side < 0 ? side - more : side + more, r - f, f);
						if (!shape.inStrip(beside.getX(), beside.getZ())) {
							outside++;
							standing += overlay.get(beside.getX(), beside.getY(), beside.getZ()).isAir() ? 0 : 1;
						}
					}
				}
			}
			if (outside == 0 || standing < outside * 0.8) {
				wrong.add((sealed ? "sealed: " : "") + "beside the strip " + standing + " of " + outside + " where the face was");
			}
			int lights = 0;
			List<BlockPos> mouth = shape.wayIn();
			for (BlockPos pos : BlockPos.betweenClosed(band.minX(), y0 - 2, band.minZ(), band.maxX(), y0 + r + 2, band.maxZ())) {
				if (!Fault.isLight(overlay.get(pos.getX(), pos.getY(), pos.getZ()))) {
					continue;
				}
				lights++;
				if (shape.inMass(pos.getX(), pos.getY(), pos.getZ()) && !shape.inStrip(pos.getX(), pos.getZ())) {
					wrong.add("a light in the mass " + pos.toShortString());
				}
				for (BlockPos m : mouth) {
					if (m.distManhattan(pos) <= PyramidShape.MOUTH_DARK) {
						wrong.add("a light by the mouth " + pos.toShortString());
					}
				}
			}
			int columns = (band.maxX() - band.minX() + 1) * (band.maxZ() - band.minZ() + 1);
			if (lights < columns / 9 / 2) {
				wrong.add((sealed ? "sealed: " : "") + lights + " lights over " + columns + " columns");
			}
			for (BlockPos m : mouth) {
				if (!overlay.get(m.getX(), m.getY(), m.getZ()).isAir()) {
					wrong.add("the mouth shut at " + m.toShortString());
				}
			}
			if (sealed != mouth.isEmpty()) {
				wrong.add("the way in: " + mouth.size());
			}
			if (!Fault.chunkAligned(new BoundingBox(band.minX(), 0, band.minZ(), band.maxX(), 0, band.maxZ())) && band.maxZ() - band.minZ() != 15) {
				wrong.add("the band across is not a chunk: " + band);
			}
		}
		assertTrue(wrong.isEmpty(), "the strip: " + wrong);
	}

	/**
	 * 16d v4 (R11-18): its way in at the waterline, a 2 x 2 whose sill is one over the water, into the dry core; from it a
	 * flight 2 wide to the core's floor, every step one down and one in, solid under each, kerbed both sides one higher;
	 * no water anywhere inside; 16b there (the inner mouth open, the bricks beside it whole, none of them opening the core
	 * to the sea if moved); the apex lit; the water at the strip's foot lit (waterlogged lights on the water's top).
	 */
	@Test
	void theSeaFormHasAWayInAtTheWaterline() {
		modWithTags();
		int floor = 40;
		int water = 62;
		BlockPos centre = new BlockPos(16 * 320 + 8, floor + 1, 16 * 40 + 8);
		Overlay overlay = new Overlay(flatBase(floor, water));
		Terrain sea = flatTerrain((x, z) -> floor, (x, z) -> water, true);
		PyramidShape shape = new PyramidShape(new com.forzacode.a1016_02.world.sc2.kit.Start(centre, net.minecraft.core.Direction.EAST,
				PyramidShape.variant(1, false, true, true, 1), 0x5EA1L, 4), sea);
		overlay.fill(shape, sea, NO_REGISTRIES, -64, 320, Optional.empty());
		List<String> wrong = new ArrayList<>();
		int m = shape.wayLayer();
		int r = shape.halfWidth();
		if (m != water + 2 - (floor + 1) || !shape.hasWayIn() || shape.entrance().getY() != water + 2) {
			wrong.add("the way in's course " + m + ", entrance " + shape.entrance());
		}
		for (int side = 0; side <= 1; side++) {
			BlockPos sill = shape.local(side, m - 1, r - m);
			if (sill.getY() != water + 1 || !overlay.get(sill.getX(), sill.getY(), sill.getZ()).is(Blocks.BRICKS)) {
				wrong.add("the sill " + sill.toShortString() + " " + overlay.get(sill.getX(), sill.getY(), sill.getZ()));
			}
		}
		for (BlockPos cell : shape.wayIn()) {
			if (!overlay.get(cell.getX(), cell.getY(), cell.getZ()).isAir()) {
				wrong.add("the way in at " + cell.toShortString());
			}
		}
		// The flight: feet and head open, solid under, the kerbs one higher.
		for (int j = 0; j <= m; j++) {
			int feet = m - j;
			int f = r - m - 2 - j;
			for (int side = 0; side <= 1; side++) {
				BlockPos at = shape.local(side, feet, f);
				if (!overlay.get(at.getX(), at.getY(), at.getZ()).isAir() || !overlay.get(at.getX(), at.getY() + 1, at.getZ()).isAir()) {
					wrong.add("step " + j + " shut at " + at.toShortString());
				}
				BlockState under = overlay.get(at.getX(), at.getY() - 1, at.getZ());
				if (!under.is(Blocks.BRICKS) && !(feet == 0 && under.is(Blocks.SAND))) {
					wrong.add("step " + j + " stands on " + under);
				}
			}
			for (int side : new int[] {-1, 2}) {
				BlockPos kerb = shape.local(side, feet, f);
				if (feet > 0 && j > 0 && !overlay.get(kerb.getX(), kerb.getY(), kerb.getZ()).is(Blocks.BRICKS)) {
					wrong.add("no kerb at step " + j + " side " + side);
				}
			}
		}
		// Dry inside.
		BoundingBox box = shape.box();
		for (int x = centre.getX() - r; x <= centre.getX() + r; x += 2) {
			for (int z = centre.getZ() - r; z <= centre.getZ() + r; z += 2) {
				for (int y = floor; y <= floor + r; y++) {
					if (shape.core(x, y, z) && !overlay.get(x, y, z).getFluidState().isEmpty()) {
						wrong.add("water inside at " + x + ", " + y + ", " + z);
						break;
					}
				}
			}
		}
		// 16b there: the inner mouth open, the bricks beside it whole and each closed to the outside but for the core.
		for (BlockPos cell : shape.innerMouth()) {
			if (!overlay.get(cell.getX(), cell.getY(), cell.getZ()).isAir()) {
				wrong.add("the inner mouth shut");
			}
		}
		for (BlockPos cell : shape.besideMouth()) {
			if (!overlay.get(cell.getX(), cell.getY(), cell.getZ()).is(Blocks.BRICKS)) {
				wrong.add("beside the mouth " + cell.toShortString() + " " + overlay.get(cell.getX(), cell.getY(), cell.getZ()));
			}
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
				BlockPos n = cell.relative(d);
				BlockState state = overlay.get(n.getX(), n.getY(), n.getZ());
				if (!shape.core(n.getX(), n.getY(), n.getZ()) && !state.is(Blocks.BRICKS) && !shape.innerMouth().contains(n)) {
					wrong.add("moving " + cell.toShortString() + " opens to " + state + " at " + n.toShortString());
				}
			}
		}
		BlockPos apex = shape.apex().orElseThrow();
		int wetLights = 0;
		BoundingBox band = shape.litBand();
		for (BlockPos pos : BlockPos.betweenClosed(band.minX(), water, band.minZ(), band.maxX(), water, band.maxZ())) {
			BlockState state = overlay.get(pos.getX(), pos.getY(), pos.getZ());
			wetLights += Fault.isLight(state) && state.getValue(BlockStateProperties.WATERLOGGED) ? 1 : 0;
		}
		if (!overlay.get(apex.getX(), apex.getY(), apex.getZ()).is(Blocks.GLOWSTONE) || wetLights < 4) {
			wrong.add("the lights: apex " + overlay.get(apex.getX(), apex.getY(), apex.getZ()) + ", " + wetLights + " on the water");
		}
		assertTrue(box.minY() <= floor && wrong.isEmpty(), "the sea form's way in: " + wrong);
	}

	/**
	 * FIX-R3-C (version 6; version 7 lights no water, R4-S): 16d's lit water at the strip's foot stays under a fill over itself (what the real run's check does: the
	 * shape filled again over the world it was built into). Every wet light stays waterlogged in the water's top cell and
	 * no light goes into the air over one: with the fault reading its own wet light as a solid top, a second light stood
	 * over each, the real run's "air>light" cells over 16d's water.
	 */
	@Test
	void theSeaFormsLitWaterStaysUnderAFillOverItself() {
		modWithTags();
		int floor = 40;
		int water = 62;
		BlockPos centre = new BlockPos(16 * 350 + 8, floor + 1, 16 * 40 + 8);
		Terrain sea = flatTerrain((x, z) -> floor, (x, z) -> water, true);
		PyramidShape shape = new PyramidShape(new com.forzacode.a1016_02.world.sc2.kit.Start(centre, net.minecraft.core.Direction.EAST, PyramidShape.variant(1, false, true,
				true, 1), 0x5EA1L, 6), sea);
		Overlay first = new Overlay(flatBase(floor, water));
		first.fill(shape, sea, NO_REGISTRIES, -64, 320, Optional.empty());
		Overlay again = new Overlay((x, y, z) -> first.get(x, y, z));
		again.fill(shape, sea, NO_REGISTRIES, -64, 320, Optional.empty());
		BoundingBox band = shape.litBand();
		int wet = 0;
		int lost = 0;
		int over = 0;
		for (BlockPos pos : BlockPos.betweenClosed(band.minX(), water, band.minZ(), band.maxX(), water + 1, band.maxZ())) {
			BlockState a = first.get(pos.getX(), pos.getY(), pos.getZ());
			BlockState b = again.get(pos.getX(), pos.getY(), pos.getZ());
			if (pos.getY() == water && Fault.isLight(a) && a.getValue(BlockStateProperties.WATERLOGGED)) {
				wet++;
				lost += b.equals(a) ? 0 : 1;
			}
			if (pos.getY() == water + 1 && Fault.isLight(b) && !Fault.isLight(a)) {
				over++;
			}
		}
		assertTrue(wet >= 4 && lost == 0 && over == 0, "the lit water under a second fill: " + wet + " wet lights, " + lost + " changed, " + over
				+ " new lights over the water");
	}

	/**
	 * R12-2: a start tied to version 3 (land and sea) still builds version 3: no strip, no light over the face, the sea form
	 * closed with its entrance at its foot (the kit's {@code everyKindsCurrentVersionStillBuildsAsBefore} pins their fills).
	 */
	@Test
	void aVersion3StartStillBuildsVersion3() {
		modWithTags();
		List<String> wrong = new ArrayList<>();
		BlockPos centre = new BlockPos(16 * 340 + 8, 71, 16 * 40 + 8);
		Terrain flat = flatTerrain((x, z) -> 70, (x, z) -> 70, false);
		Overlay overlay = new Overlay(flatBase(70, Integer.MIN_VALUE));
		PyramidShape v3 = new PyramidShape(new com.forzacode.a1016_02.world.sc2.kit.Start(centre, net.minecraft.core.Direction.EAST,
				PyramidShape.variant(1, false, false, false, 1), 0x5791L, 3), flat);
		overlay.fill(v3, flat, NO_REGISTRIES, -64, 320, Optional.empty());
		if (v3.litBand() != null || v3.inStrip(centre.getX() + 20, centre.getZ())) {
			wrong.add("a strip on version 3");
		}
		for (it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<BlockState> e : overlay.cells().long2ObjectEntrySet()) {
			if (Fault.isLight(e.getValue())) {
				wrong.add("a light at " + BlockPos.of(e.getLongKey()).toShortString());
				break;
			}
		}
		Terrain sea = flatTerrain((x, z) -> 40, (x, z) -> 62, true);
		PyramidShape sea3 = new PyramidShape(new com.forzacode.a1016_02.world.sc2.kit.Start(centre.atY(41), net.minecraft.core.Direction.EAST,
				PyramidShape.variant(1, true, true, true), 0x5EA1L, 3), sea);
		if (sea3.hasWayIn() || sea3.wayLayer() != 0 || !sea3.entrance().equals(sea3.local(0, 0, sea3.halfWidth()))) {
			wrong.add("the sea form of version 3: " + sea3.entrance());
		}
		assertTrue(wrong.isEmpty(), "version 3: " + wrong);
	}
}
