package com.forzacode.a1016_02.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.DemoKind;
import com.forzacode.a1016_02.world.sc2.kit.Interior;
import com.forzacode.a1016_02.world.sc2.kit.Live;
import com.forzacode.a1016_02.world.sc2.kit.OldSites;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.RaysPlacement;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Structure;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Writer;
import com.forzacode.a1016_02.world.sc2.s16.Sc16Config;
import com.forzacode.a1016_02.world.sc2.s17.Sc17Config;
import com.forzacode.a1016_02.world.sc2.s18.Sc18Config;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.Sc19Config;
import com.forzacode.a1016_02.world.sc2.s20.Sc20Config;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import org.jspecify.annotations.Nullable;

/**
 * R4-0's tests (docs/SELF_CREATED_2_R4.md, "A site's states", "Targets"): a site's state decided on worldgen's own path
 * when its start chunk generates and never when something only asks (always run, cheap), and the find targets F1, F2 and
 * F5 when asked ({@code -Da1016_02.sc4find=true}; a number of default worlds with {@code =N}): worldgen's own decisions
 * over the real noise (SC2-H's path: the placements' own checks, the kit's gates, each kind's siting, the kit's reach,
 * height and class, vanilla's biome check, the sets' weighted order, the archive's avoid list, the spacing rule), round 3's
 * numbers ({@code r3}: the baseline) and round 4's ({@code r4}), over 20 default worlds (the targets' bound) and 2
 * large-biome and 2 amplified ones (reported), and F4 over round 4's sites and their real crumb lines (after wave 1).
 * Trials of other placements with {@code -Da1016_02.sc4try=rays,first,step, s17 spacing,s17 separation,s18 spacing,s18
 * separation,s20 spacing,s20 separation;...}. Writes {@code build/sc4find.txt}; fails if round 4's numbers miss F1, F2,
 * F4 or F5 on the default worlds.
 */
public class SelfCreated4FindTests {
	static final String PROPERTY = "a1016_02.sc4find";
	private static final String ENV = "a1016_02:world/sc2_heights";
	private static final ResourceKey<Structure> K0 = ResourceKey.create(Registries.STRUCTURE, A1016_02.id("world/k0"));
	/** How far round the spawn places are decided: the ring to 3 000 and its neighbours past the spacing rule. */
	static final int REACH = 3_800;

	// --- the live path: decided when the start chunk generates ---

	/** The demo kind's house, of a given class (the demo's own has none). */
	private record Classed(Shape shape, SizeClass size) implements Shape {
		@Override
		public BoundingBox box() {
			return shape.box();
		}

		@Override
		public void fill(Writer w, BoundingBox clip) {
			shape.fill(w, clip);
		}

		@Override
		public BlockPos anchor() {
			return shape.anchor();
		}

		@Override
		public BlockPos entrance() {
			return shape.entrance();
		}

		@Override
		public Direction entranceFacing() {
			return shape.entranceFacing();
		}

		@Override
		public Interior interior() {
			return shape.interior();
		}

		@Override
		public CompoundTag extra() {
			return shape.extra();
		}

		@Override
		public SizeClass sizeClass() {
			return size;
		}
	}

	/** The demo kind with its house of this class (registered in its place for one test's body). */
	private static Sc2Kind classed(SizeClass size) {
		Sc2Kind demo = DemoKind.KIND;
		return new Sc2Kind(DemoKind.ID, demo.remains(), demo.config(), demo.siting(), (start, terrain) -> new Classed(demo.shapes().create(start, terrain), size),
				demo.interiors(), demo.version());
	}

	/** What {@code /locate}'s structure check asks for a chunk not generated yet: the structure's point there, no generation. */
	private static boolean asked(ServerLevel level, Holder<Structure> structure, ChunkPos chunk) {
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		Climate.Sampler sampler = level.getChunkSource().randomState().createClimateSampler(SamplerContext.builder().enableCaches().build());
		Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(), sampler,
				level.getChunkSource().randomState(), level.getServer().getStructureTemplateManager(), level.getSeed(), chunk, level,
				structure.value().biomes()::contains);
		return structure.value().findValidGenerationPoint(context).isPresent();
	}

	private static Start armed(ChunkPos chunk, long seed) {
		Start start = new Start(new BlockPos(chunk.getMinBlockX() + 2, -50, chunk.getMinBlockZ() + 2), Direction.NORTH, 0, seed);
		DemoKind.arm(chunk, start);
		return start;
	}

	private static boolean listed(List<Decided.Decision> deferred, ChunkPos chunk) {
		return deferred.stream().anyMatch(d -> d.kind().equals(DemoKind.ID) && d.chunk().equals(chunk));
	}

	/**
	 * "A site's states" on worldgen's own path in the live world: a site asked first (the structure check's way) is
	 * decided with its class and hour but stays pending and invisible; its start chunk generating with the clock shut defers
	 * it (and a later generation with the clock open keeps it deferred); an arrival builds it (then its start is made again);
	 * one generating with its hour come is built; a huge one deferred is refused for good; the stage under Traces keeps
	 * the clock shut whatever the hours; a pending one refused for good never gets a start; the states and the class and
	 * hour are saved and loaded. In a test environment of its own (FIX-R4-III): it installs a live snapshot and loads the
	 * world's plans again, which wipes every site's state and the hand-over queue in memory for any test beside it.
	 */
	@GameTest(environment = "a1016_02:world/sc4_states", maxTicks = 400)
	public void aSiteIsDecidedWhenItsStartChunkGeneratesNeverWhenAsked(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Sc34Config sites = new Sc34Config();
		Snapshot shut = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, level.getSeed(), 7L, Map.of(DemoKind.ID, DemoKind.CONFIG), true, 0.0, sites);
		Snapshot open = shut.withHours(1_000.0);
		Holder<Structure> k0 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K0);
		ChunkPos a = new ChunkPos(171_001, -171_003);
		ChunkPos b = new ChunkPos(171_001, -171_009);
		ChunkPos c = new ChunkPos(171_001, -171_015);
		ChunkPos d = new ChunkPos(171_001, -171_021);
		ChunkPos e = new ChunkPos(171_001, -171_027);
		try {
			Sc2Kind.register(classed(SizeClass.MEDIUM));
			Snapshot.installLive(shut, server);
			helper.assertTrue(Decided.keeps(level.getChunkSource().getGenerator(), level.getSeed()), "the live generator is not kept");
			// a: asked first, then generated with the clock shut, then with it open, then built by an arrival.
			armed(a, 61L);
			helper.assertFalse(asked(level, k0, a), "a pending site answered the structure check");
			Decided.Decision da = Decided.get(DemoKind.ID, a);
			helper.assertTrue(da != null && da.ruled() && da.size() == SizeClass.MEDIUM && da.arrival() >= sites.earliestHours(SizeClass.MEDIUM)
					&& da.arrival() <= sites.earliestHours(SizeClass.MEDIUM) + sites.spreadHours, "decided: " + da);
			helper.assertTrue(Decided.state(DemoKind.ID, a) == Sites.State.PENDING && !Decided.visible(da) && !Decided.exists(DemoKind.ID, a)
					&& Decided.made().stream().noneMatch(x -> x.chunk().equals(a)), "asking froze or showed it: " + Decided.state(DemoKind.ID, a));
			helper.assertFalse(Live.generate(level, k0, a).isValid(), "a start with the clock shut");
			helper.assertTrue(Decided.state(DemoKind.ID, a) == Sites.State.DEFERRED && listed(Decided.deferred(), a), "not deferred: "
					+ Decided.state(DemoKind.ID, a));
			Snapshot.installLive(open, server);
			helper.assertFalse(Live.generate(level, k0, a).isValid() || Decided.state(DemoKind.ID, a) != Sites.State.DEFERRED,
					"a deferred site was decided again");
			helper.assertTrue(Decided.markBuilt(DemoKind.ID, a) && !Decided.markBuilt(DemoKind.ID, a), "an arrival could not build it once");
			helper.assertTrue(Live.generate(level, k0, a).isValid() && Decided.exists(DemoKind.ID, a) && asked(level, k0, a)
					&& !listed(Decided.deferred(), a) && Decided.made().stream().anyMatch(x -> x.chunk().equals(a)), "built but not shown");
			helper.assertFalse(Decided.refuseForGood(DemoKind.ID, a), "a built site refused");
			// b: asked with the clock open and its hour come, still pending; built when its chunk generates.
			armed(b, 62L);
			helper.assertFalse(asked(level, k0, b), "a pending site answered the structure check with its hour come");
			helper.assertTrue(Decided.state(DemoKind.ID, b) == Sites.State.PENDING, "asking decided it: " + Decided.state(DemoKind.ID, b));
			helper.assertTrue(Live.generate(level, k0, b).isValid() && Decided.state(DemoKind.ID, b) == Sites.State.BUILT, "not built when due");
			// c: a huge one deferred is refused for good (ruling 9: worldgen-only; R4-0 had large here, which may arrive since R4-1).
			Sc2Kind.register(classed(SizeClass.HUGE));
			Snapshot.installLive(shut, server);
			armed(c, 63L);
			helper.assertFalse(Live.generate(level, k0, c).isValid(), "a huge start with the clock shut");
			helper.assertTrue(Decided.state(DemoKind.ID, c) == Sites.State.REFUSED && !listed(Decided.deferred(), c) && !Decided.markBuilt(DemoKind.ID, c),
					"a huge one deferred: " + Decided.state(DemoKind.ID, c));
			// d: in Alone the clock is shut whatever the hours (D-126).
			Sc2Kind.register(classed(SizeClass.SMALL));
			Snapshot.installLive(open.withStage(Stage.ALONE), server);
			armed(d, 64L);
			helper.assertFalse(Live.generate(level, k0, d).isValid(), "a start in Alone");
			helper.assertTrue(Decided.state(DemoKind.ID, d) == Sites.State.DEFERRED, "not deferred in Alone: " + Decided.state(DemoKind.ID, d));
			// e: refused for good while pending: no start when its chunk generates, its hour come.
			Snapshot.installLive(open, server);
			armed(e, 65L);
			helper.assertFalse(asked(level, k0, e), "pending e shown");
			helper.assertTrue(Decided.refuseForGood(DemoKind.ID, e) && !Live.generate(level, k0, e).isValid()
					&& Decided.state(DemoKind.ID, e) == Sites.State.REFUSED, "a refused site was built");

			// Saved and loaded: the states, the class and the hour.
			Sc2Data data = WorldData.get(server).sc2();
			Plans.drain(data);
			Tag saved = Sc2Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
			Sc2Data loaded = Sc2Data.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
			Plans.load(loaded);
			Decided.Decision back = Decided.get(DemoKind.ID, a);
			helper.assertTrue(back != null && back.size() == SizeClass.MEDIUM && back.arrival() == da.arrival() && back.start().equals(da.start())
					&& back.box().equals(da.box()), "loaded: " + back + " / " + da);
			helper.assertTrue(Decided.state(DemoKind.ID, a) == Sites.State.BUILT && Decided.state(DemoKind.ID, b) == Sites.State.BUILT
					&& Decided.state(DemoKind.ID, c) == Sites.State.REFUSED && Decided.state(DemoKind.ID, d) == Sites.State.DEFERRED
					&& Decided.state(DemoKind.ID, e) == Sites.State.REFUSED, "states not loaded");
		} finally {
			for (ChunkPos chunk : List.of(a, b, c, d, e)) {
				DemoKind.disarm(chunk);
			}
			Decided.forget(DemoKind.ID);
			Sc2Kind.register(DemoKind.KIND);
			Snapshot.refresh(server);
		}
		helper.succeed();
	}

	/**
	 * Ruling 7's live answers ({@link OldSites}, what refuses an old world's decision that will never stand): the test's
	 * own chunk is generated (loaded), a far chunk nobody made is not (the chunk store read); a live kit set's candidate
	 * chunk is picked for its kind, not for a kind no set holds, and the chunk beside it is not. The saved-chunk branch (a
	 * chunk on disk, not loaded) is not reached here.
	 */
	@GameTest
	public void oldSitesReadTheLivePlacementsAndTheChunkStore(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ChunkMap chunks = level.getChunkSource().chunkMap;
		ChunkPos here = ChunkPos.containing(helper.absolutePos(BlockPos.ZERO));
		helper.assertTrue(OldSites.generated(chunks, here), "the test's own chunk is not generated");
		ChunkPos far = new ChunkPos(-171_501, 171_503);
		helper.assertFalse(level.getChunkSource().hasChunk(far.x(), far.z()) || OldSites.generated(chunks, far), "a far chunk nobody made is generated");
		ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
		StructurePlacement placement = null;
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
				if (entry.structure().value() instanceof Sc2Structure sc2 && !sc2.marker() && sc2.kind().equals("s17")) {
					placement = set.value().placement();
				}
			}
		}
		helper.assertTrue(placement != null, "no live set holds s17");
		List<ChunkPos> candidates = Decided.candidates(placement, state.getLevelSeed(), 20_000, 20_000, 20_400, 20_400);
		ChunkPos candidate = null;
		for (ChunkPos c : candidates) {
			if (placement.isStructureChunk(state, c.x(), c.z())) {
				candidate = c;
				break;
			}
		}
		helper.assertTrue(candidate != null, "no candidate s17's placement takes in " + candidates.size());
		helper.assertTrue(OldSites.picked(state, "s17", candidate) && !OldSites.picked(state, "u7", candidate), "a live candidate: " + candidate);
		ChunkPos beside = new ChunkPos(candidate.x() + 1, candidate.z());
		if (candidates.contains(beside)) {
			beside = new ChunkPos(candidate.x() - 1, candidate.z());
		}
		helper.assertFalse(OldSites.picked(state, "s17", beside), "the chunk beside a candidate is picked: " + beside);
		helper.succeed();
	}

	// --- the find targets ---

	/**
	 * One site as worldgen decides it: its kind, sign point, box, start chunk, class (null without round 4's rules), hour,
	 * and its start's seed (what its crumb line is chosen and laid out by).
	 */
	record Site(String kind, int x, int z, BoundingBox box, ChunkPos chunk, @Nullable SizeClass size, double arrival, long seed) {
		SelfCreated3FindTests.Place place() {
			return new SelfCreated3FindTests.Place(kind, x, z, box, chunk);
		}
	}

	/**
	 * One era's numbers: each set's placement, the kinds' configs (their R0), round 4's rules on or off, the spacing
	 * rule's distance, the line's numbers.
	 */
	record Era(String name, Map<String, StructurePlacement> placements, Map<String, Object> configs, @Nullable Sc34Config sites, int near, Sc19Config line,
			boolean centres) {
		Era(String name, Map<String, StructurePlacement> placements, Map<String, Object> configs, @Nullable Sc34Config sites, int near, Sc19Config line) {
			this(name, placements, configs, sites, near, line, false);
		}

		/** The same with the spacing rule at {@code near}, between the boxes or (report only) between their centres. */
		Era spacing(String name, int near, boolean centres) {
			return new Era(name, placements, configs, sites, near, line, centres);
		}
	}

	private static Holder<StructureSet> set(ServerLevel level, String id) {
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse(id)));
	}

	private static RandomSpreadStructurePlacement spread(int spacing, int separation, int salt, Optional<AbstractSpreadingStructurePlacement.ExclusionZone> zone) {
		return new RandomSpreadStructurePlacement(net.minecraft.core.Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
				salt, zone, spacing, separation, RandomSpreadType.LINEAR);
	}

	/** Each kind's config as round 3 shipped it (only its R0 and the line's numbers differ from this build's defaults). */
	static Map<String, Object> r3Configs() {
		Map<String, Object> out = new HashMap<>();
		Sc16Config c16 = new Sc16Config();
		c16.minOriginDistance = 352;
		Sc17Config c17 = new Sc17Config();
		c17.minOriginDistance = 384;
		Sc18Config c18 = new Sc18Config();
		c18.minOriginDistance = 416;
		Sc20Config c20 = new Sc20Config();
		c20.minOriginDistance = 416;
		out.put("s16", c16);
		out.put("s16d", c16);
		out.put("s17", c17);
		out.put("s18", c18);
		out.put("s19", r3Line());
		out.put("s20", c20);
		return out;
	}

	static Sc19Config r3Line() {
		Sc19Config c = new Sc19Config();
		c.startMin = 512;
		c.lengthMin = 512;
		c.lengthMax = 1024;
		return c;
	}

	/** Round 3's numbers as shipped at b9e223d (the baseline): the sets, the R0s, the spacing at 96, no class, no clock. */
	static Era r3(ServerLevel level) {
		Map<String, StructurePlacement> p = new LinkedHashMap<>();
		Holder<StructureSet> villages = set(level, "minecraft:villages");
		Holder<StructureSet> chambers = set(level, "minecraft:trial_chambers");
		p.put("s16", new RaysPlacement(160721, 6, 416, 448, 8.0F, 48, 64, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(villages, 4))));
		p.put("s17", spread(14, 5, 1716203, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(chambers, 4))));
		p.put("s18", spread(14, 5, 180457, Optional.empty()));
		p.put("s20", spread(24, 10, 2016220, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(villages, 6))));
		return new Era("r3", p, r3Configs(), null, 96, r3Line());
	}

	/** This build's: the registry's sets, each kind's config, round 4's rules, the spacing rule's distance. */
	static Era r4(ServerLevel level, Map<String, Holder<Structure>> structures) {
		Map<String, StructurePlacement> p = new LinkedHashMap<>();
		for (String id : List.of("s16", "s17", "s18", "s20")) {
			p.put(id, Sc2RealNoise.placement(level, structures.get(id)));
		}
		Map<String, Object> configs = new HashMap<>(Sc2RealNoise.snapshot(0L).configs());
		return new Era("r4", p, configs, new Sc34Config(), Decided.NEAR, new Sc19Config());
	}

	/** A trial of other placements ({@code rays,first,step,s17 spacing,s17 separation,s18 ...,s20 ...}), the rest as {@code r4}. */
	static Era trial(ServerLevel level, Era r4, String spec) {
		String[] n = spec.split(",");
		int[] v = new int[n.length];
		for (int i = 0; i < n.length; i++) {
			v[i] = Integer.parseInt(n[i].trim());
		}
		Map<String, StructurePlacement> p = new LinkedHashMap<>();
		Holder<StructureSet> villages = set(level, "minecraft:villages");
		Holder<StructureSet> chambers = set(level, "minecraft:trial_chambers");
		p.put("s16", new RaysPlacement(160721, v[0], v[1], v[2], 8.0F, 48, 64, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(villages, 4))));
		p.put("s17", spread(v[3], v[4], 1716203, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(chambers, 4))));
		p.put("s18", spread(v[5], v[6], 180457, Optional.empty()));
		p.put("s20", spread(v[7], v[8], 2016220, Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(villages, 6))));
		return new Era("try " + spec.replace(',', '/'), p, r4.configs(), r4.sites(), r4.near(), r4.line());
	}

	@GameTest(environment = ENV, maxTicks = 200)
	public void theFindTargetsWhenAsked(GameTestHelper helper) {
		String asked = System.getProperty(PROPERTY, "");
		if (asked.isEmpty() || asked.equals("false")) {
			helper.succeed();
			return;
		}
		ServerLevel level = helper.getLevel();
		int defaults = asked.equals("true") ? 20 : Integer.parseInt(asked);
		List<String> out = new ArrayList<>();
		Map<String, Holder<Structure>> structures = Sc2RealNoise.structures(level);
		Era r3 = r3(level);
		Era r4 = r4(level, structures);
		List<Era> eras = new ArrayList<>(Boolean.getBoolean("a1016_02.sc4nor3") ? List.of(r4) : List.of(r3, r4));
		// Report only (never held, never the live rule): the spacing rule at R4-0's 640 gap, and at 640 between the centres.
		eras.add(r4.spacing("r4 gap 640", 640, false));
		eras.add(r4.spacing("r4 centres 640", 640, true));
		for (String spec : System.getProperty("a1016_02.sc4try", "").split(";")) {
			if (!spec.isBlank()) {
				eras.add(trial(level, r4, spec));
			}
		}
		Random seeds = new Random(0x5C3F1DL);
		List<String[]> worlds = new ArrayList<>();
		for (int i = 0; i < defaults; i++) {
			worlds.add(new String[] {"normal", Long.toString(seeds.nextLong())});
		}
		for (int i = 0; i < 2 && !Boolean.getBoolean("a1016_02.sc4normal"); i++) {
			worlds.add(new String[] {"large", Long.toString(seeds.nextLong())});
			worlds.add(new String[] {"amplified", Long.toString(seeds.nextLong())});
		}
		Map<String, List<double[]>> table = new LinkedHashMap<>();
		List<String> wrong = new ArrayList<>();
		long[] sprint = new long[F4_TALLIES];
		Snapshot keep = Snapshot.current();
		try {
			for (String[] w : worlds) {
				long seed = Long.parseLong(w[1]);
				Sc2RealNoise.World world = Sc2RealNoise.of(level, w[0], Sc2RealNoise.PRESETS.get(w[0]), seed, -64, 384);
				ChunkPos origin = world.generator().getOrigin(world.random());
				BlockPos spawn = new BlockPos(origin.getMinBlockX() + 8, 64, origin.getMinBlockZ() + 8);
				// The sitings of one rule set are shared by its eras (round 3's have no class: their own).
				Map<String, Optional<Site>> sitedR3 = new ConcurrentHashMap<>();
				Map<String, Optional<Site>> sitedR4 = new ConcurrentHashMap<>();
				for (Era era : eras) {
					Snapshot snapshot = new Snapshot(true, Stage.TRACES, spawn, seed, 7L, era.configs(), true, 0.0, era.sites());
					List<Site> sites = sites(world, structures, era, snapshot, era.sites() == null ? sitedR3 : sitedR4);
					double[] m = measure(world, era, sites, spawn);
					table.computeIfAbsent(w[0] + " " + era.name(), k -> new ArrayList<>()).add(m);
					out.add(String.format(Locale.ROOT, "%s %d %s: %d places; nearest %.0f (with the line %.0f); within 1000 %.0f (by box %.0f); density %.2f "
							+ "(small and medium %.2f); pairs within " + Decided.NEAR + " %.0f; F5 too near %.0f; at h 2 %.0f (within 600 %.0f); line segments %.0f of %.0f "
							+ "(refused for the class's distance %.0f, at %.0f; not clear of the places %.0f); spawn %d %d",
							w[0], seed, era.name(), sites.size(), m[0], m[1], m[2], m[3], m[4], m[5], m[6], m[7], m[8], m[9], m[10], m[11], m[20], m[22], m[21],
							spawn.getX(), spawn.getZ()));
					if (era == r4 && w[0].equals("normal")) {
						f1(level, world, structures, snapshot, sites, wrong);
						f4(world, era, sites, spawn, sprint);
					}
				}
			}
		} finally {
			Snapshot.install(keep);
		}
		out.add("");
		for (Map.Entry<String, List<double[]>> e : table.entrySet()) {
			out.add(summary(e.getKey(), e.getValue()));
		}
		out.addAll(CLASSES_OUT);
		List<double[]> mine = table.get("normal r4");
		if (mine != null) {
			wrong.addAll(targets(mine));
		}
		CLASSES_OUT.clear();
		CLASS_DISTANCES.clear();
		out.addAll(f4Summary(sprint));
		wrong.addAll(f4Targets(sprint));
		out.add(wrong.isEmpty() ? "F1, F2, F4, F5: met" : "missed: " + wrong);
		write(out);
		helper.assertTrue(wrong.isEmpty(), "round 4's targets missed: " + wrong);
		helper.succeed();
	}

	/** Every site of the era within {@link #REACH} of the spawn, as worldgen decides it, the spacing rule applied. */
	static List<Site> sites(Sc2RealNoise.World world, Map<String, Holder<Structure>> structures, Era era, Snapshot snapshot,
			Map<String, Optional<Site>> sited) {
		List<Site> out = Collections.synchronizedList(new ArrayList<>());
		BlockPos spawn = snapshot.spawn();
		for (Map.Entry<String, StructurePlacement> e : era.placements().entrySet()) {
			List<String> kinds = e.getKey().equals("s16") ? List.of("s16", "s16d") : List.of(e.getKey());
			List<ChunkPos> chunks = Sc2RealNoise.candidates(world, e.getValue(), spawn.getX(), spawn.getZ(), REACH, Integer.MAX_VALUE);
			chunks.parallelStream().forEach(chunk -> {
				for (String kind : order(kinds, world.seed(), chunk)) {
					Holder<Structure> structure = structures.get(kind);
					if (structure.value() instanceof Sc2Structure sc2 && Decided.excluded(sc2, world.structures(), List.of(), chunk) != null) {
						continue;
					}
					Optional<Site> site = sited.computeIfAbsent(kind + "/" + chunk.pack(), k -> {
						Sc2Structure.Sited s = SelfCreated2HeightsTests.sited(world, structure, Sc2Kind.get(kind), chunk, snapshot);
						if (!s.made()) {
							return Optional.empty();
						}
						Shape shape = s.shape();
						Decided.Decision d = Sc2Structure.made(kind, chunk, s.start(), shape, 0, snapshot);
						return Optional.of(new Site(kind, shape.sign().getX(), shape.sign().getZ(), shape.box(), chunk, d.size(), d.arrival(), s.start().seed()));
					});
					if (site.isPresent()) {
						out.add(site.get());
						break;
					}
				}
			});
		}
		return spaced(out, world.seed(), era.near(), era.centres());
	}

	/** The kit's spacing rule ({@code Decided.yields}) at {@code near}: in order of precedence, every site no kept one comes within {@code near} of. */
	static List<Site> spaced(List<Site> sites, long seed, int near) {
		return spaced(sites, seed, near, false);
	}

	/** {@link #spaced}, or (report only) {@code near} between the boxes' centres. */
	static List<Site> spaced(List<Site> sites, long seed, int near, boolean centres) {
		List<Site> sorted = new ArrayList<>(sites);
		sorted.sort((a, b) -> Long.compare(Decided.priority(seed, b.kind(), b.chunk(), b.box()), Decided.priority(seed, a.kind(), a.chunk(), a.box())));
		List<Site> kept = new ArrayList<>();
		for (Site s : sorted) {
			boolean close = false;
			for (Site k : kept) {
				if ((centres ? centres(s.box(), k.box()) : gap(s.box(), k.box())) < near) {
					close = true;
					break;
				}
			}
			if (!close) {
				kept.add(s);
			}
		}
		return kept;
	}

	static double centres(BoundingBox a, BoundingBox b) {
		return Math.hypot((a.minX() + a.maxX()) / 2.0 - (b.minX() + b.maxX()) / 2.0, (a.minZ() + a.maxZ()) / 2.0 - (b.minZ() + b.maxZ()) / 2.0);
	}

	static double gap(BoundingBox a, BoundingBox b) {
		int gx = Math.max(0, Math.max(a.minX() - b.maxX(), b.minX() - a.maxX()));
		int gz = Math.max(0, Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ()));
		return Math.hypot(gx, gz);
	}

	/** A multi-structure set's kinds in vanilla's weighted order for this chunk (weights 1). */
	private static List<String> order(List<String> kinds, long seed, ChunkPos chunk) {
		if (kinds.size() == 1) {
			return kinds;
		}
		List<String> left = new ArrayList<>(kinds);
		List<String> out = new ArrayList<>();
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureSeed(seed, chunk.x(), chunk.z());
		while (!left.isEmpty()) {
			out.add(left.remove(random.nextInt(left.size())));
		}
		return out;
	}

	/** Each class's sites' box distances from the spawn, over the run, by era (F5's medians). */
	static final Map<String, List<Double>> CLASS_DISTANCES = new ConcurrentHashMap<>();
	static final List<String> CLASSES_OUT = Collections.synchronizedList(new ArrayList<>());

	/**
	 * One world's numbers: [0] the nearest place's sign to the spawn, [1] the same with the line's points, [2] places whose
	 * sign is within 1 000 of the spawn, [3] places whose box is, [4] places a km2 from 900 to 3 000 (signs), [5] the same of
	 * the small and medium ones only, [6] pairs of boxes nearer than the rule's gap ({@link Decided#NEAR}), [7] F5: sites nearer the spawn or the origin than
	 * their class's distance, [8] sites due at h 2.0 with the clock open, [9] of them within 600, [10] the line's segments
	 * standing (planned, kept clear of the places, far enough), [11] its segments planned, [12] the candidates of every set
	 * within the spacing rule's reach of a place's box (what its decision sites once a world in the live world), on average,
	 * [13..15] sites whose box is within 1 500 of the spawn and whose hour has come at 5, 15 and 30 played hours (every one
	 * built or arrived by then: F3's bound from above), [16..19] the nearest site's box of each class (small to huge) from
	 * the spawn (-1: none), [20] the line's segments refused for the large class's distance (from the spawn or the origin),
	 * [21] its segments with no stretch clear of the places, [22] the least distance of a refused one (-1: none).
	 */
	static double[] measure(Sc2RealNoise.World world, Era era, List<Site> sites, BlockPos spawn) {
		double[] m = new double[23];
		java.util.Arrays.fill(m, 16, 20, -1);
		m[22] = -1;
		int sx = spawn.getX();
		int sz = spawn.getZ();
		double nearest = Double.MAX_VALUE;
		int ring = 0;
		int ringSmall = 0;
		for (Site s : sites) {
			double d = Math.hypot(s.x() - sx, s.z() - sz);
			nearest = Math.min(nearest, d);
			m[2] += d <= 1000 ? 1 : 0;
			m[3] += Sites.distance(s.box(), sx, sz) <= 1000 ? 1 : 0;
			if (d >= 900 && d <= 3000) {
				ring++;
				ringSmall += s.size() == null || !s.size().big() ? 1 : 0;
			}
			if (s.size() != null) {
				double reach = Sites.distance(s.box(), spawn);
				if (reach < era.sites().minDistance(s.size())) {
					m[7]++;
				}
				CLASS_DISTANCES.computeIfAbsent(world.name() + " " + era.name() + " " + s.size(), k -> Collections.synchronizedList(new ArrayList<>())).add(
						Sites.distance(s.box(), sx, sz));
				Snapshot two = new Snapshot(true, Stage.TRACES, spawn, world.seed(), 7L, Map.of(), true, 2.0, era.sites());
				if (two.due(s.arrival())) {
					m[8]++;
					m[9] += Sites.distance(s.box(), sx, sz) < 600 ? 1 : 0;
				}
			}
		}
		for (int i = 0; i < sites.size(); i++) {
			for (int j = i + 1; j < sites.size(); j++) {
				if (gap(sites.get(i).box(), sites.get(j).box()) < Decided.NEAR) {
					m[6]++;
				}
			}
		}
		double area = Math.PI * (3000.0 * 3000 - 900.0 * 900) / 1e6;
		m[4] = ring / area;
		m[5] = ringSmall / area;
		// The line: planned, kept clear of the places, and (round 4) far enough for the large class.
		List<SelfCreated3FindTests.Place> places = sites.stream().map(Site::place).toList();
		List<LinePlan.Segment> planned = LinePlan.of(world.seed(), 7L, era.line(), world.minY(), world.maxY());
		double nearestLine = Double.MAX_VALUE;
		List<LinePlan.Segment> clear = SelfCreated2LineTests.clearOf(planned, places, era.line());
		m[21] = planned.size() - clear.size();
		for (LinePlan.Segment s : clear) {
			if (era.sites() != null && !com.forzacode.a1016_02.world.sc2.s19.LineFeature.farEnough(era.sites(), s.box(), spawn)) {
				m[20]++;
				double d = Sites.distance(s.box(), spawn);
				m[22] = m[22] < 0 ? d : Math.min(m[22], d);
				continue;
			}
			m[10]++;
			for (int t = Math.min(s.t0(), s.t1()); t <= Math.max(s.t0(), s.t1()); t += 48) {
				nearestLine = Math.min(nearestLine, Math.hypot(s.x(t) - sx, s.z(t) - sz));
			}
		}
		m[11] = planned.size();
		int pad = era.near() + Sc2Structure.MAX_REACH * 16 + 16;
		long candidates = 0;
		for (Site s : sites) {
			for (StructurePlacement placement : era.placements().values()) {
				for (ChunkPos chunk : Decided.candidates(placement, world.seed(), (s.box().minX() - pad) >> 4, (s.box().minZ() - pad) >> 4,
						(s.box().maxX() + pad) >> 4, (s.box().maxZ() + pad) >> 4)) {
					candidates += placement.isStructureChunk(world.structures(), chunk.x(), chunk.z()) ? 1 : 0;
				}
			}
		}
		m[12] = sites.isEmpty() ? 0 : (double) candidates / sites.size();
		for (Site s : sites) {
			if (s.size() != null) {
				double d = Sites.distance(s.box(), sx, sz);
				int i = 16 + s.size().ordinal();
				m[i] = m[i] < 0 ? d : Math.min(m[i], d);
			}
			if (s.size() != null && Sites.distance(s.box(), sx, sz) <= 1500) {
				m[13] += s.arrival() <= 5 ? 1 : 0;
				m[14] += s.arrival() <= 15 ? 1 : 0;
				m[15] += s.arrival() <= 30 ? 1 : 0;
			}
		}
		m[0] = nearest;
		m[1] = Math.min(nearest, nearestLine);
		return m;
	}

	// --- F4: the three minute sprint, over the real sites and their real lines ---

	/** F4's runs a world (as R4-C's model: 20 worlds, 4 000 runs). */
	static final int F4_RUNS = 200;
	/**
	 * F4's tallies over the run: [0] runs, [1] runs within 96 of a box standing at h 10, [2] runs within 48 of 2 or more
	 * crumbs of the lines of places standing at h 10, [3] and [4] the same with every site arrived, [5] lines planned of the
	 * places standing at h 10, [6] their crumbs, [7] lines of every site, [8] their crumbs, [9] places standing at h 10,
	 * [10] sites, [11] sites their seed's share gives a line (the rest of those lost it to the plan: too short past the
	 * other places, the villages and the footing).
	 */
	static final int F4_TALLIES = 12;
	/** F4's hour (a site with its hour come by then is taken as standing: built or arrived, an upper bound). */
	static final double F4_HOUR = 10.0;

	/**
	 * F4 over one world's round 4 sites (docs/SELF_CREATED_2_R4.md, Targets): each site's quiet line as the kit plans it
	 * ({@code CrumbLines.plan} from its sign toward the spawn, its seed's share, stopped short of every other site's box,
	 * the standing segments of 19 and the villages, cut over the noise's footing), each crumb where its footing over the
	 * noise puts it; then {@value #F4_RUNS} straight 1 000-block runs from a random point 600 to 3 000 out (uniform in
	 * distance and heading, as R4-C's model): how many pass within 96 of a box, how many within 48 of 2 or more crumbs. At
	 * {@value #F4_HOUR} played hours only the sites whose hour has come stand (and only their lines); "every site" is the
	 * same with every site arrived.
	 */
	static void f4(Sc2RealNoise.World world, Era era, List<Site> sites, BlockPos spawn, long[] tally) {
		com.forzacode.a1016_02.world.sc2.s32.Sc32Config c = new com.forzacode.a1016_02.world.sc2.s32.Sc32Config();
		com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Ground ground = com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Ground.noise(world.terrain());
		List<SelfCreated3FindTests.Place> places = sites.stream().map(Site::place).toList();
		List<LinePlan.Segment> standing = new ArrayList<>();
		for (LinePlan.Segment s : SelfCreated2LineTests.clearOf(LinePlan.of(world.seed(), 7L, era.line(), world.minY(), world.maxY()), places, era.line())) {
			// 19's segments stand from the clock's opening when far enough (no hour of their own since FIX-R4-III): at h 10, all of those.
			if (com.forzacode.a1016_02.world.sc2.s19.LineFeature.farEnough(era.sites(), s.box(), spawn)) {
				standing.add(s);
			}
		}
		// Each site's crumbs (x, z), by the site's index; planned on the common pool (the noise is read per thread).
		List<List<int[]>> crumbs = java.util.stream.IntStream.range(0, sites.size()).parallel().mapToObj(i -> {
			Site site = sites.get(i);
			if (!com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.KINDS.contains(site.kind())) {
				return List.<int[]>of();
			}
			String id = site.kind() + "@" + site.chunk().x() + "," + site.chunk().z();
			com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From from = new com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From(site.kind(), id, site.x(),
					site.z(), site.box(), site.seed(), null);
			List<com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box> others = new ArrayList<>();
			for (Site o : sites) {
				if (o != site && Math.abs(o.x() - site.x()) < 1_000 && Math.abs(o.z() - site.z()) < 1_000) {
					others.add(com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box.of(o.box()));
				}
			}
			for (LinePlan.Segment s : standing) {
				others.add(com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box.of(s.box()));
			}
			others.addAll(com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.villages(world.terrain(), world.structures(), site.x(), site.z(),
					c.lineMax + com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.VILLAGE_REACH));
			Map<Long, Optional<com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Found>> memo = new HashMap<>();
			java.util.function.Function<com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot, Optional<com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Found>> foot =
					spot -> memo.computeIfAbsent(ChunkPos.pack(spot.x(), spot.z()), k -> Optional.ofNullable(
							com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.find(ground, spot, new ChunkPos(spot.x() >> 4, spot.z() >> 4))));
			List<int[]> out = new ArrayList<>();
			for (com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Line line : com.forzacode.a1016_02.world.sc2.s32.CrumbLines.plan(from, others, spawn.getX(),
					spawn.getZ(), c, world.seed(), 7L, spot -> foot.apply(spot).isPresent())) {
				// [0] a line's row: -1 then its crumbs' points.
				out.add(new int[] {-1});
				for (com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot spot : line.spots()) {
					foot.apply(spot).ifPresent(f -> out.add(new int[] {f.x(), f.z()}));
				}
			}
			return out;
		}).toList();
		List<int[]> early = new ArrayList<>();
		List<int[]> every = new ArrayList<>();
		List<BoundingBox> earlyBoxes = new ArrayList<>();
		List<BoundingBox> everyBoxes = new ArrayList<>();
		com.forzacode.a1016_02.world.sc2.s32.Sc32Config share = new com.forzacode.a1016_02.world.sc2.s32.Sc32Config();
		for (int i = 0; i < sites.size(); i++) {
			Site site = sites.get(i);
			tally[10]++;
			tally[11] += com.forzacode.a1016_02.world.sc2.s32.CrumbLines.chosen(site.seed(), share.lineShare) ? 1 : 0;
			boolean standsEarly = site.size() == null || site.arrival() <= F4_HOUR;
			everyBoxes.add(site.box());
			if (standsEarly) {
				earlyBoxes.add(site.box());
				tally[9]++;
			}
			for (int[] p : crumbs.get(i)) {
				if (p.length == 1) {
					tally[7]++;
					tally[5] += standsEarly ? 1 : 0;
					continue;
				}
				every.add(p);
				tally[8]++;
				if (standsEarly) {
					early.add(p);
					tally[6]++;
				}
			}
		}
		Random r = new Random(world.seed() ^ 0xF45L);
		for (int run = 0; run < F4_RUNS; run++) {
			double a = r.nextDouble() * Math.PI * 2;
			double d = 600 + r.nextDouble() * 2_400;
			double x0 = spawn.getX() + Math.cos(a) * d;
			double z0 = spawn.getZ() + Math.sin(a) * d;
			double h = r.nextDouble() * Math.PI * 2;
			double x1 = x0 + Math.cos(h) * 1_000;
			double z1 = z0 + Math.sin(h) * 1_000;
			tally[0]++;
			tally[1] += passes(earlyBoxes, x0, z0, x1, z1, 96) ? 1 : 0;
			tally[2] += within(early, x0, z0, x1, z1, 48) >= 2 ? 1 : 0;
			tally[3] += passes(everyBoxes, x0, z0, x1, z1, 96) ? 1 : 0;
			tally[4] += within(every, x0, z0, x1, z1, 48) >= 2 ? 1 : 0;
		}
	}

	/** True if the run from (x0, z0) to (x1, z1) comes within {@code r} of a box (sampled every 2 blocks). */
	static boolean passes(List<BoundingBox> boxes, double x0, double z0, double x1, double z1, int r) {
		double minX = Math.min(x0, x1) - r;
		double maxX = Math.max(x0, x1) + r;
		double minZ = Math.min(z0, z1) - r;
		double maxZ = Math.max(z0, z1) + r;
		double length = Math.hypot(x1 - x0, z1 - z0);
		for (BoundingBox box : boxes) {
			if (box.maxX() < minX || box.minX() > maxX || box.maxZ() < minZ || box.minZ() > maxZ) {
				continue;
			}
			for (double t = 0; t <= length; t += 2) {
				double f = length == 0 ? 0 : t / length;
				if (Sites.distance(box, (int) Math.round(x0 + (x1 - x0) * f), (int) Math.round(z0 + (z1 - z0) * f)) <= r) {
					return true;
				}
			}
		}
		return false;
	}

	/** How many points lie within {@code r} of the run from (x0, z0) to (x1, z1). */
	static int within(List<int[]> points, double x0, double z0, double x1, double z1, double r) {
		double dx = x1 - x0;
		double dz = z1 - z0;
		double len2 = dx * dx + dz * dz;
		int n = 0;
		for (int[] p : points) {
			double t = len2 == 0 ? 0 : Math.clamp(((p[0] - x0) * dx + (p[1] - z0) * dz) / len2, 0, 1);
			double ex = x0 + t * dx - p[0];
			double ez = z0 + t * dz - p[1];
			n += ex * ex + ez * ez <= r * r ? 1 : 0;
		}
		return n;
	}

	static List<String> f4Summary(long[] t) {
		if (t[0] == 0) {
			return List.of();
		}
		return List.of(String.format(Locale.ROOT, "F4 (normal r4, %d runs of 1000 from 600 to 3000 out): at h %.0f (%d places standing, %d lines, %.1f "
				+ "crumbs a line) within 96 of a box %.1f %%, within 48 of 2 or more crumbs %.1f %%; every site arrived (%d lines, %.1f crumbs a line): "
				+ "box %.1f %%, crumbs %.1f %%; lines: %d sites, %d given one by the share, %d planned", t[0], F4_HOUR, t[9], t[5],
				t[5] == 0 ? 0.0 : (double) t[6] / t[5], 100.0 * t[1] / t[0], 100.0 * t[2] / t[0], t[7], t[7] == 0 ? 0.0 : (double) t[8] / t[7],
				100.0 * t[3] / t[0], 100.0 * t[4] / t[0], t[10], t[11], t[7]));
	}

	/** F4's bounds at {@value #F4_HOUR} h: within 96 of a box in at most 20 % of runs, within 48 of 2 or more crumbs in at most 15 %. */
	static List<String> f4Targets(long[] t) {
		List<String> wrong = new ArrayList<>();
		if (t[0] == 0) {
			return wrong;
		}
		if (t[1] > 0.20 * t[0]) {
			wrong.add(String.format(Locale.ROOT, "F4: %.1f %% of runs within 96 of a box", 100.0 * t[1] / t[0]));
		}
		if (t[2] > 0.15 * t[0]) {
			wrong.add(String.format(Locale.ROOT, "F4: %.1f %% of runs within 48 of 2 or more crumbs", 100.0 * t[2] / t[0]));
		}
		return wrong;
	}

	/**
	 * F1 on worldgen's own path ({@code Structure.generate}, the start chunk generating) for the nearest sites of one world:
	 * none gets a start with the clock shut (a new world, Alone, or Traces before hour 2), none within 600 of the spawn
	 * with it open at hour 2.0, every one with its hour long come.
	 */
	static void f1(ServerLevel level, Sc2RealNoise.World world, Map<String, Holder<Structure>> structures, Snapshot ruled, List<Site> sites,
			List<String> wrong) {
		List<Site> nearest = new ArrayList<>(sites);
		nearest.sort((a, b) -> Double.compare(Sites.distance(a.box(), ruled.spawn()), Sites.distance(b.box(), ruled.spawn())));
		for (Site s : nearest.subList(0, Math.min(4, nearest.size()))) {
			Holder<Structure> structure = structures.get(s.kind());
			for (Snapshot shut : List.of(ruled.withStage(Stage.ALONE).withHours(0.0), ruled.withStage(Stage.ALONE).withHours(1_000.0), ruled.withHours(1.99))) {
				if (Sc2RealNoise.generate(level, world, structure, s.chunk(), shut) != null) {
					wrong.add("F1: " + s.kind() + " at " + s.chunk() + " started with the clock shut (" + shut.stage() + ", h " + shut.hours() + ")");
				}
			}
			boolean early = Sc2RealNoise.generate(level, world, structure, s.chunk(), ruled.withHours(2.0)) != null;
			if (early && Sites.distance(s.box(), ruled.spawn().getX(), ruled.spawn().getZ()) < 600) {
				wrong.add("F1: " + s.kind() + " at " + s.chunk() + " within 600 at hour 2");
			}
			if (Sc2RealNoise.generate(level, world, structure, s.chunk(), ruled.withHours(1_000.0)) == null) {
				wrong.add("F1: " + s.kind() + " at " + s.chunk() + " not built with its hour long come");
			}
		}
	}

	/** One era's line over its worlds. */
	static String summary(String name, List<double[]> rows) {
		int n = rows.size();
		List<Double> nearest = new ArrayList<>();
		List<Double> withLine = new ArrayList<>();
		double within = 0;
		double withinBox = 0;
		int atMostTwo = 0;
		double density = 0;
		double small = 0;
		double pairs = 0;
		double tooNear = 0;
		double early = 0;
		double earlyNear = 0;
		double segments = 0;
		double planned = 0;
		double reach = 0;
		double byClass = 0;
		double notClear = 0;
		List<Double> by5 = new ArrayList<>();
		List<Double> by15 = new ArrayList<>();
		List<Double> by30 = new ArrayList<>();
		for (double[] m : rows) {
			reach += m[12];
			byClass += m[20];
			notClear += m[21];
			by5.add(m[13]);
			by15.add(m[14]);
			by30.add(m[15]);
			nearest.add(m[0]);
			withLine.add(m[1]);
			within += m[2];
			withinBox += m[3];
			atMostTwo += m[3] <= 2 ? 1 : 0;
			density += m[4];
			small += m[5];
			pairs += m[6];
			tooNear += m[7];
			early += m[8];
			earlyNear += m[9];
			segments += m[10];
			planned += m[11];
		}
		Collections.sort(nearest);
		Collections.sort(withLine);
		Collections.sort(by5);
		Collections.sort(by15);
		Collections.sort(by30);
		String line = String.format(Locale.ROOT, "%s (%d worlds): density %.3f a km2 from 900 to 3000 (small and medium %.3f); nearest median %.0f, min %.0f "
				+ "(with the line %.0f); within 1000: %.1f a world by sign, %.1f by box, at most 2 in %.0f %%; pairs within " + Decided.NEAR + " %.1f a world; F5 too near %.0f; "
				+ "due at h 2.0 %.1f a world (within 600 %.0f); line segments standing %.1f of %.1f (in all %.0f refused for the class's distance, %.0f not clear "
				+ "of the places); candidates in a place's spacing reach %.1f; due within 1500 at h 5 / 15 / 30: median %.0f / %.0f / %.0f", name, n, density / n,
				small / n, nearest.get(n / 2), nearest.getFirst(), withLine.get(n / 2), within / n, withinBox / n, 100.0 * atMostTwo / n, pairs / n, tooNear,
				early / n, earlyNear, segments / n, planned / n, byClass, notClear, reach / n, by5.get(n / 2), by15.get(n / 2), by30.get(n / 2));
		if (name.startsWith("normal ")) {
			StringBuilder first = new StringBuilder(name + " the nearest of each class (box from the spawn), median over the worlds that have one:");
			for (SizeClass size : SizeClass.values()) {
				double median = nearestMedian(rows, size);
				if (median >= 0) {
					first.append(String.format(Locale.ROOT, " %s %.0f;", size.name().toLowerCase(Locale.ROOT), median));
				}
			}
			CLASSES_OUT.add(first.toString());
			StringBuilder classes = new StringBuilder(name + " every site within " + REACH + " (box distance from the spawn, median / min / count, share within " + F5_NEAR + "):");
			for (SizeClass size : SizeClass.values()) {
				List<Double> d = CLASS_DISTANCES.get(name + " " + size);
				if (d != null && !d.isEmpty()) {
					List<Double> sorted = new ArrayList<>(d);
					Collections.sort(sorted);
					classes.append(String.format(Locale.ROOT, " %s %.0f / %.0f / %d, within %d %.3f;", size.name().toLowerCase(Locale.ROOT),
							sorted.get(sorted.size() / 2), sorted.getFirst(), sorted.size(), F5_NEAR, share(sorted)));
				}
			}
			CLASSES_OUT.add(classes.toString());
		}
		return line;
	}

	/** The median over the worlds that have one of the nearest site of this class (-1 if none has). */
	static double nearestMedian(List<double[]> rows, SizeClass size) {
		List<Double> d = new ArrayList<>();
		for (double[] m : rows) {
			if (m[16 + size.ordinal()] >= 0) {
				d.add(m[16 + size.ordinal()]);
			}
		}
		Collections.sort(d);
		return d.isEmpty() ? -1 : d.get(d.size() / 2);
	}

	/**
	 * F2 and F5 over round 4's default worlds (F1's own checks are {@link #f1}'s and [7], [9] here). F5 as the orchestrator
	 * ruled after wave 1: no site nearer than its class's minimum ([7]), and the share of a class's sites standing within
	 * {@value #F5_NEAR} of the spawn (box distance) falls from small to medium to large to huge, zero for large and huge
	 * ({@link #f5}). The medians are reported, not held (in a bounded disc they follow area, not the rule).
	 */
	static List<String> targets(List<double[]> rows) {
		List<String> wrong = new ArrayList<>();
		int n = rows.size();
		double density = 0;
		int atMostTwo = 0;
		for (double[] m : rows) {
			density += m[4];
			atMostTwo += m[3] <= 2 ? 1 : 0;
			if (m[6] > 0) {
				wrong.add("F2: " + (int) m[6] + " pairs within " + Decided.NEAR);
			}
			if (m[7] > 0) {
				wrong.add("F5: " + (int) m[7] + " sites nearer than their class allows");
			}
			if (m[9] > 0) {
				wrong.add("F1: " + (int) m[9] + " due at hour 2 within 600");
			}
		}
		density /= n;
		if (density < 0.7 || density > 1.3) {
			wrong.add(String.format(Locale.ROOT, "F2: density %.3f a km2", density));
		}
		if (atMostTwo < Math.ceil(0.95 * n)) {
			wrong.add("F2: at most 2 within 1000 in only " + atMostTwo + " of " + n + " worlds");
		}
		Map<SizeClass, List<Double>> byClass = new java.util.EnumMap<>(SizeClass.class);
		for (SizeClass size : SizeClass.values()) {
			byClass.put(size, CLASS_DISTANCES.getOrDefault("normal r4 " + size, List.of()));
		}
		wrong.addAll(f5(byClass));
		return wrong;
	}

	/** F5's "near home" (blocks, a box's distance from the spawn). */
	static final int F5_NEAR = 1_500;

	/** The share of each class's sites whose box stands within {@link #F5_NEAR} of the spawn (NaN: no site of the class). */
	static double share(List<Double> distances) {
		if (distances.isEmpty()) {
			return Double.NaN;
		}
		long near = distances.stream().filter(d -> d <= F5_NEAR).count();
		return (double) near / distances.size();
	}

	/**
	 * F5's share rule over every site's box distance from the spawn, by class: the share within {@link #F5_NEAR} falls
	 * from small to medium to large to huge (strictly while it is above zero), and is zero for large and huge. A class
	 * with no site is passed over.
	 */
	static List<String> f5(Map<SizeClass, List<Double>> byClass) {
		List<String> wrong = new ArrayList<>();
		double before = Double.NaN;
		SizeClass previous = null;
		for (SizeClass size : SizeClass.values()) {
			double share = share(byClass.getOrDefault(size, List.of()));
			if (Double.isNaN(share)) {
				continue;
			}
			if (size.big() && share > 0) {
				wrong.add(String.format(Locale.ROOT, "F5: %.3f of %s within %d", share, size, F5_NEAR));
			}
			if (!Double.isNaN(before) && (share > before || (share == before && before > 0))) {
				wrong.add(String.format(Locale.ROOT, "F5: the share within %d of %s %.3f does not fall from %s's %.3f", F5_NEAR, size, share, previous, before));
			}
			before = share;
			previous = size;
		}
		return wrong;
	}

	private static void write(List<String> lines) {
		try {
			java.nio.file.Files.createDirectories(java.nio.file.Path.of("build"));
			java.nio.file.Files.write(java.nio.file.Path.of("build", "sc4find.txt"), lines);
		} catch (java.io.IOException e) {
			Sc2RealNoise.log("sc4find: not written: " + e);
		}
		for (String line : lines) {
			Sc2RealNoise.log(line);
		}
	}
}
