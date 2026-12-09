package com.forzacode.a1016_02.world;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.CostBudget;
import com.forzacode.a1016_02.core.CpuClock;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalBuild;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalGuard;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalData;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules;
import com.forzacode.a1016_02.world.sc2.arrive.Arrivals;
import com.forzacode.a1016_02.world.sc2.arrive.Trees;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.DemoKind;
import com.forzacode.a1016_02.world.sc2.kit.Live;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Piece;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Structure;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s20.FloorShape;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * R4-1, the arrivals (docs/SELF_CREATED_2_R4.md, "Arrivals (R4-1)"), in a live server. The choices are
 * {@code SelfCreated4ArrivalTestsUnit}'s; here, one case per wiring, each with a scheduler of its own over the test's own
 * sites (never the live one's):
 * <ul>
 *   <li>on the test world's flat land with the demo kind: nothing arrives near a player or a base, a player's block
 *       refuses a site for good, a site arrives out of view and is known only once complete (its start and references
 *       attached last); a build is finished at once when a player comes near, and one stopped half written is finished
 *       after a restart exactly as one never stopped;</li>
 *   <li>on real land (a level on the default overworld noise with the spike's seed, as R4-X made them): a cold small site
 *       deferred at generation arrives block for block what worldgen builds for the same start (its twin level), snow
 *       and all, no animal left inside a wall, no tick of the arrival over 25 ms of server-thread CPU, its start found by
 *       {@code /locate}'s check, and its start and references back after its chunks are saved and loaded again.</li>
 * </ul>
 */
public class SelfCreated4ArrivalTests {
	private static final String ENV = "a1016_02:world/sc2_heights";
	/**
	 * The flat tests' own kind: the demo's house, small, under an id of its own (its structure in the game tests' data), so
	 * no other test's {@code Decided.forget("k0")} takes their sites away while they build; registered while they run.
	 */
	static final String K4 = "k4";
	private static final ResourceKey<Structure> K4_KEY = ResourceKey.create(Registries.STRUCTURE, A1016_02.id("world/k4"));
	private static int k4Users;

	/** The demo's house, small. */
	private record Small(Shape shape) implements Shape {
		@Override
		public BoundingBox box() {
			return shape.box();
		}

		@Override
		public void fill(com.forzacode.a1016_02.world.sc2.kit.Writer w, BoundingBox clip) {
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
		public com.forzacode.a1016_02.world.sc2.kit.Interior interior() {
			return shape.interior();
		}

		@Override
		public net.minecraft.nbt.CompoundTag extra() {
			return shape.extra();
		}

		@Override
		public SizeClass sizeClass() {
			return SizeClass.SMALL;
		}
	}

	/** Registers {@link #K4} (once for every test using it at a time). */
	static synchronized void useK4() {
		if (k4Users++ == 0) {
			Sc2Kind demo = DemoKind.KIND;
			Sc2Kind.register(new Sc2Kind(K4, demo.remains(), demo.config(), demo.siting(), (start, terrain) -> new Small(demo.shapes().create(start, terrain)),
					demo.interiors(), demo.version()));
		}
	}

	/** Unregisters {@link #K4} once the last test using it is done. */
	static synchronized void doneWithK4() {
		if (--k4Users == 0) {
			Sc2Kind.unregister(K4);
		}
	}
	private static final Sc34Config C = new Sc34Config();
	/** The test's own ticket (never times out); taken off by each test. */
	static final TicketType HOLD = new TicketType(0x35_0000_0000L, TicketType.FLAG_LOADING);

	// --- a test's own scheduler ---

	/** A scheduler's world of the test's own: its level, numbers, data, sites and players. */
	static final class TestEnv implements Arrivals.Env {
		final ServerLevel level;
		final Snapshot snapshot;
		ArrivalData data = new ArrivalData();
		final Sc2Data places = new Sc2Data();
		final List<Decided.Decision> sites = new ArrayList<>();
		/** Players in the overworld now (online: they see, and they start the rush); never standing inside a box. */
		final List<ArrivalRules.Viewer> viewers = new ArrayList<>();
		/** Players as the live world counts them otherwise: offline or elsewhere where last seen, or standing at a height. */
		final List<ArrivalRules.Presence> others = new ArrayList<>();
		final List<BlockPos> bases = new ArrayList<>();
		final List<Remains.Place> arrived = new ArrayList<>();
		double hours = 50.0;
		@Nullable String gate;

		TestEnv(ServerLevel level) {
			this.level = level;
			this.snapshot = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, level.getSeed(), 7L, Map.of(), true, hours, C);
		}

		@Override
		public ServerLevel level(MinecraftServer server) {
			return level;
		}

		@Override
		public Snapshot snapshot() {
			return snapshot;
		}

		@Override
		public @Nullable String gate(MinecraftServer server) {
			return gate;
		}

		@Override
		public double hours(MinecraftServer server) {
			return hours;
		}

		@Override
		public ArrivalData data(MinecraftServer server) {
			return data;
		}

		@Override
		public Sc2Data places(MinecraftServer server) {
			return places;
		}

		@Override
		public List<Decided.Decision> deferred() {
			List<Decided.Decision> out = new ArrayList<>();
			for (Decided.Decision s : sites) {
				Decided.Decision d = Decided.get(s.kind(), s.chunk());
				if (d != null && Decided.state(d) == Sites.State.DEFERRED) {
					out.add(d);
				}
			}
			return out;
		}

		@Override
		public List<ArrivalRules.Presence> present(ServerLevel level) {
			List<ArrivalRules.Presence> out = new ArrayList<>();
			for (ArrivalRules.Viewer v : viewers) {
				out.add(new ArrivalRules.Presence(v.x(), Integer.MIN_VALUE / 2, v.z(), v.viewBlocks(), true));
			}
			out.addAll(others);
			return out;
		}

		@Override
		public Map<UUID, BlockPos> walkers(ServerLevel level) {
			return Map.of();
		}

		@Override
		public List<BlockPos> bases(ServerLevel level) {
			return List.copyOf(bases);
		}

		@Override
		public boolean playerBlocks(ServerLevel level, BoundingBox area) {
			return Services.watch().touchedIn(level, area);
		}

		@Override
		public void arrived(ServerLevel level, Decided.Decision site, Remains.Place place) {
			arrived.add(place);
		}
	}

	/**
	 * Steps run one a tick (each true when done), the test's own cleanup run however it ends. A step that throws fails the
	 * test at once with its message (a game test sequence would retry an assertion until the test times out, and any other
	 * exception would stop the test server).
	 */
	static final class Steps {
		private final Deque<BooleanSupplier> steps = new ArrayDeque<>();
		private final Runnable cleanup;
		private boolean cleaned;
		private volatile @Nullable String failure;

		Steps(Runnable cleanup) {
			this.cleanup = cleanup;
		}

		Steps then(BooleanSupplier step) {
			steps.add(step);
			return this;
		}

		Steps once(Runnable step) {
			steps.add(() -> {
				step.run();
				return true;
			});
			return this;
		}

		/** One tick: true once every step is done. A step that throws ends the test (cleaned up first). */
		boolean tick() {
			if (failure != null) {
				return false;
			}
			try {
				BooleanSupplier step = steps.peekFirst();
				if (step != null && step.getAsBoolean()) {
					steps.pollFirst();
				}
				if (steps.isEmpty()) {
					clean();
					return true;
				}
				return false;
			} catch (RuntimeException | Error e) {
				failure = e.getMessage() != null ? e.getMessage() : e.toString();
				if (!(e instanceof GameTestAssertException)) {
					e.printStackTrace();
				}
				clean();
				return false;
			}
		}

		private void clean() {
			if (!cleaned) {
				cleaned = true;
				cleanup.run();
			}
		}

		void run(GameTestHelper helper) {
			helper.startSequence().thenWaitUntil(() -> helper.assertTrue(failure != null, "no failure")).thenFail(
					() -> helper.assertionException(Component.literal(String.valueOf(failure))));
			helper.succeedWhen(() -> helper.assertTrue(tick(), "still running"));
		}
	}

	static GameTestAssertException wrong(String message) {
		return new GameTestAssertException(Component.literal(message), 0);
	}

	/** A {@link #K4} site, small, deferred at its start chunk's generation (the clock shut), as worldgen leaves it. */
	static Decided.Decision defer(ServerLevel level, Holder<Structure> k4, ChunkPos chunk, long seed) {
		MinecraftServer server = level.getServer();
		Snapshot shut = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, level.getSeed(), 7L, Map.of(K4, DemoKind.CONFIG), true, 0.0, new Sc34Config());
		Start start = new Start(new BlockPos(chunk.getMinBlockX() + 2, -50, chunk.getMinBlockZ() + 2), Direction.NORTH, 0, seed);
		try {
			Snapshot.installLive(shut, server);
			DemoKind.arm(chunk, start);
			if (Live.generate(level, k4, chunk).isValid()) {
				throw wrong("a start with the clock shut");
			}
		} finally {
			DemoKind.disarm(chunk);
			Snapshot.refresh(server);
		}
		Decided.Decision d = Decided.get(K4, chunk);
		if (d == null || Decided.state(d) != Sites.State.DEFERRED || d.size() != SizeClass.SMALL) {
			throw wrong("not deferred: " + d);
		}
		return d;
	}

	static @Nullable StructureStart startOn(ServerLevel level, ChunkPos chunk, Structure structure) {
		LevelChunk c = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
		return c == null ? null : c.getStartForStructure(structure);
	}

	/** True if the start is on its chunk and every chunk of its box refers to it. */
	static boolean attached(ServerLevel level, Decided.Decision site, Structure structure) {
		StructureStart start = startOn(level, site.chunk(), structure);
		if (start == null || !start.isValid() || !start.getBoundingBox().equals(site.box())) {
			return false;
		}
		for (ChunkPos c : ArrivalBuild.chunksOf(site.box())) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(c.x(), c.z());
			if (chunk == null || !chunk.getReferencesForStructure(structure).contains(site.chunk().pack())) {
				return false;
			}
		}
		return true;
	}

	// --- flat land: the wiring ---

	/**
	 * Nothing arrives with a player within 320 or a base within 256; a player's block within 8 of a site's box refuses it for
	 * good; a player coming within 320 before the first chunk is written drops the build (the site waits); with nobody near,
	 * the site is built a chunk a tick and becomes known (the data, {@code Decided}, its start on its chunk with references)
	 * only in the tick it is complete; the pacing hook and the crumbs' call come then. A chunk of a site's box inhabited
	 * over 36 000 ticks refuses it for good while loading; with the layer asleep nothing arrives but what the dev command
	 * forces. An offline player 250 from a box (where he was last seen) keeps it waiting as one online would.
	 */
	@GameTest(maxTicks = 3000)
	public void aSiteArrivesOutOfViewAndIsKnownOnlyOnceComplete(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		Decided.Decision[] holder = new Decided.Decision[1];
		Decided.Decision a;
		TestEnv env = new TestEnv(level);
		Arrivals arrivals = new Arrivals(env);
		BoundingBox box;
		try {
			a = defer(level, k4, new ChunkPos(173_001, -173_003), 81L);
			Decided.Decision b = defer(level, k4, new ChunkPos(173_001, -173_051), 82L);
			env.sites.add(a);
			env.sites.add(b);
			box = a.box();
			// A player 300 from a's box; a player's block 6 from b's.
			env.viewers.add(new ArrivalRules.Viewer(box.maxX() + 300, box.minZ(), 160));
			ServerPlayer mock = (ServerPlayer) helper.makeMockServerPlayer(GameType.SPECTATOR);
			Services.watch().onPlaced(mock, level, new BlockPos(b.box().maxX() + 6, b.box().minY() + 2, b.box().minZ() + 3), Blocks.DIRT.defaultBlockState());
			String did = arrivals.check(server);
			helper.assertTrue(arrivals.running() == null && Decided.state(a) == Sites.State.DEFERRED, "built with a player 300 off: " + did);
			helper.assertTrue(Decided.state(b) == Sites.State.REFUSED, "a player's block did not refuse b for good: " + Decided.state(b));
			env.viewers.clear();
			env.bases.add(new BlockPos(box.minX() - 250, -60, box.minZ()));
			did = arrivals.check(server);
			helper.assertTrue(arrivals.running() == null && Decided.state(a) == Sites.State.DEFERRED, "built with a base 250 off: " + did);
			env.bases.clear();
			did = arrivals.check(server);
			helper.assertTrue(arrivals.running() != null, "not begun with nobody near: " + did);
		} catch (RuntimeException e) {
			stop(arrivals);
			doneWithK4();
			throw e;
		}
		Structure structure = k4.value();
		Steps steps = new Steps(() -> {
			stop(arrivals);
			doneWithK4();
		});
		// A player comes within 320 before its first chunk is written: dropped, nothing written, the site waits.
		env.viewers.add(new ArrivalRules.Viewer(box.maxX() + 300, box.minZ(), 160));
		steps.then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			if (build.writing()) {
				throw wrong("written with a player 300 off");
			}
			return arrivals.running() == null;
		}).once(() -> {
			if (Decided.state(a) != Sites.State.DEFERRED || env.data.build() != null || !arrivals.last().startsWith("dropped before writing")) {
				throw wrong("not dropped: " + arrivals.last() + ", " + Decided.state(a));
			}
			env.viewers.clear();
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("not begun again: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			if (arrivals.running() != null) {
				// Not complete: nothing says a place is there but its blocks.
				if (!env.places.places().isEmpty() || Decided.state(a) != Sites.State.DEFERRED || startOn(level, a.chunk(), structure) != null
						|| !env.arrived.isEmpty()) {
					throw wrong("known before complete at " + build.step() + ": places " + env.places.places().size() + ", " + Decided.state(a));
				}
			}
			return arrivals.running() == null;
		}).once(() -> {
			if (arrivals.arrivedCount() != 1 || env.places.places().size() != 1 || Decided.state(a) != Sites.State.BUILT || env.arrived.size() != 1) {
				throw wrong("not known once complete: " + arrivals.last() + "; places " + env.places.places().size() + ", " + Decided.state(a));
			}
			Remains.Place place = env.places.places().getFirst().place();
			if (!place.box().equals(box) || place.kind() != Remains.Kind.FLOOR || !place.dimension().equals(level.dimension())) {
				throw wrong("the place known " + place);
			}
			loadHeld(level, ArrivalBuild.chunksOf(box));
			if (!attached(level, a, structure)) {
				throw wrong("its start or references are missing");
			}
			// The house stands: the demo's planks inside a stone rim, its walls.
			BlockPos floor = new BlockPos(box.minX() + 5, -50, box.minZ() + 5);
			BlockPos wall = new BlockPos(box.minX(), -49, box.minZ() + 3);
			if (!level.getBlockState(floor).is(Blocks.OAK_PLANKS) || level.getBlockState(wall).isAir()) {
				throw wrong("the house is not there: " + level.getBlockState(floor) + ", " + level.getBlockState(wall));
			}
			releaseHeld(level, ArrivalBuild.chunksOf(box));
			// h: a chunk of its box inhabited over 36 000 ticks (FIX-R4-III: the box only, from 6 000): refused for good while loading.
			Decided.Decision h = defer(level, k4, new ChunkPos(173_001, -173_101), 85L);
			holder[0] = h;
			ChunkPos inhabited = ArrivalBuild.chunksOf(h.box()).getFirst();
			loadHeld(level, List.of(inhabited));
			level.getChunkSource().getChunkNow(inhabited.x(), inhabited.z()).setInhabitedTime(36_001);
			env.sites.clear();
			env.sites.add(h);
			env.data.ration(ArrivalRules.Ration.NONE);
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("h not begun: " + did);
			}
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			return false;
		}).once(() -> {
			Decided.Decision h = holder[0];
			releaseHeld(level, List.of(ArrivalBuild.chunksOf(h.box()).getFirst()));
			if (Decided.state(h) != Sites.State.REFUSED || !arrivals.last().contains("inhabited")) {
				throw wrong("inhabited land not refused: " + arrivals.last() + ", " + Decided.state(h));
			}
			// f: the layer asleep: the scheduler builds nothing, the dev command's force does, out of view still.
			Decided.Decision f = defer(level, k4, new ChunkPos(173_001, -173_151), 86L);
			holder[0] = f;
			env.sites.clear();
			env.sites.add(f);
			env.gate = "asleep";
			String did = arrivals.check(server);
			if (arrivals.running() != null || !did.equals("asleep")) {
				throw wrong("built while asleep: " + did);
			}
			did = arrivals.force(server);
			if (arrivals.running() == null) {
				throw wrong("not forced: " + did);
			}
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			return false;
		}).once(() -> {
			if (Decided.state(holder[0]) != Sites.State.BUILT) {
				throw wrong("the forced one asleep: " + arrivals.last() + ", " + Decided.state(holder[0]));
			}
			// d: a natural block a player dug 5 from its box (the break as Fabric's event reports it): refused for good.
			env.gate = null;
			Decided.Decision d = defer(level, k4, new ChunkPos(173_001, -173_201), 87L);
			env.sites.clear();
			env.sites.add(d);
			env.data.ration(ArrivalRules.Ration.NONE);
			BlockPos dug = new BlockPos(d.box().minX() - 5, d.box().minY() + 1, d.box().minZ() + 2);
			loadHeld(level, List.of(ChunkPos.containing(dug)));
			ServerPlayer digger = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
			BlockState was = level.getBlockState(dug);
			net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, digger, dug, was, null);
			releaseHeld(level, List.of(ChunkPos.containing(dug)));
			String did = arrivals.check(server);
			if (arrivals.running() != null || Decided.state(d) != Sites.State.REFUSED) {
				throw wrong("a dug block did not refuse d for good: " + did + ", " + Decided.state(d));
			}
			// g: a vanilla structure's piece in its box (a swamp hut's, moved into it): refused for good while loading.
			Decided.Decision g = defer(level, k4, new ChunkPos(173_001, -173_251), 88L);
			holder[0] = g;
			vanillaPieceIn(level, g.box());
			env.sites.clear();
			env.sites.add(g);
			env.data.ration(ArrivalRules.Ration.NONE);
			did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("g not begun: " + did);
			}
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			return false;
		}).once(() -> {
			if (Decided.state(holder[0]) != Sites.State.REFUSED || !arrivals.last().contains("a vanilla structure")) {
				throw wrong("a vanilla structure's piece not refused: " + arrivals.last() + ", " + Decided.state(holder[0]));
			}
		});
		steps.run(helper);
	}

	/**
	 * A swamp hut generated by vanilla's own structure, its piece moved into the middle of {@code box}, its start set on its
	 * chunk and a reference on every chunk its box touches, as worldgen leaves them.
	 */
	static void vanillaPieceIn(ServerLevel level, BoundingBox box) {
		Holder<Structure> hut = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
				.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.SWAMP_HUT);
		ChunkPos at = ChunkPos.containing(box.getCenter());
		var generator = level.getChunkSource().getGenerator();
		var randomState = level.getChunkSource().randomState();
		loadHeld(level, ArrivalBuild.chunksOf(box));
		StructureStart made = hut.value().generate(hut, level.dimension(), level.registryAccess(), generator, generator.getBiomeSource(),
				randomState.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.builder().enableCaches().build()), randomState,
				level.getServer().getStructureTemplateManager(), level.getSeed(), at, 0, level, b -> true);
		if (!made.isValid()) {
			releaseHeld(level, ArrivalBuild.chunksOf(box));
			throw wrong("no swamp hut made");
		}
		List<net.minecraft.world.level.levelgen.structure.StructurePiece> pieces = new ArrayList<>(made.getPieces());
		BoundingBox first = pieces.getFirst().getBoundingBox();
		BlockPos c = box.getCenter();
		BlockPos f = first.getCenter();
		for (var piece : pieces) {
			piece.move(c.getX() - f.getX(), c.getY() - f.getY(), c.getZ() - f.getZ());
		}
		StructureStart start = new StructureStart(hut.value(), at, 0, new PiecesContainer(pieces));
		level.getChunk(at.x(), at.z()).setStartForStructure(hut.value(), start);
		for (ChunkPos r : ArrivalBuild.chunksOf(start.getBoundingBox())) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(r.x(), r.z());
			if (chunk != null) {
				chunk.addReferenceForStructure(hut.value(), at.pack());
				chunk.markUnsaved();
			}
		}
		releaseHeld(level, ArrivalBuild.chunksOf(box));
	}

	/**
	 * FIX-R4-III, the review's item 1: what an arrival may discard. Only a plain wild mob (a rabbit, a zombie); never one
	 * named, persistent (a mob that picked up an item is), tamed or owned in any way (a horse is no tamable animal: its own
	 * flag), chested, a villager, a golem, an allay: those, an item, a vehicle, a player's arrow keep a site waiting; a stand,
	 * a frame or a painting refuse it for good; an experience orb is nothing.
	 */
	@GameTest
	public void onlyAPlainWildMobIsDiscarded(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		java.util.function.Function<net.minecraft.world.entity.EntityType<?>, Entity> make = type -> {
			Entity e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			helper.assertTrue(e != null, "no " + type);
			return e;
		};
		List<String> wrong = new ArrayList<>();
		java.util.function.BiConsumer<Entity, ArrivalGuard.Guard> expect = (e, g) -> {
			if (ArrivalGuard.guard(e) != g) {
				wrong.add(e.getType().builtInRegistryHolder().key().identifier().getPath() + (e.hasCustomName() ? " named" : "") + ": " + ArrivalGuard.guard(e)
						+ " (" + g + ")");
			}
		};
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.RABBIT), ArrivalGuard.Guard.DISCARD);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.ZOMBIE), ArrivalGuard.Guard.DISCARD);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.HORSE), ArrivalGuard.Guard.DISCARD);
		Entity named = make.apply(net.minecraft.world.entity.EntityTypes.RABBIT);
		named.setCustomName(Component.literal("Pip"));
		expect.accept(named, ArrivalGuard.Guard.WAIT);
		// A zombie that picks up a player's helmet (vanilla's own equipping of a picked-up item: kept, and persistent).
		Mob kept = (Mob) make.apply(net.minecraft.world.entity.EntityTypes.ZOMBIE);
		kept.equipItemIfPossible(level, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
		expect.accept(kept, ArrivalGuard.Guard.WAIT);
		Mob persistent = (Mob) make.apply(net.minecraft.world.entity.EntityTypes.ZOMBIE);
		persistent.setPersistenceRequired();
		expect.accept(persistent, ArrivalGuard.Guard.WAIT);
		net.minecraft.world.entity.animal.equine.AbstractHorse horse = (net.minecraft.world.entity.animal.equine.AbstractHorse) make.apply(
				net.minecraft.world.entity.EntityTypes.HORSE);
		horse.setTamed(true);
		expect.accept(horse, ArrivalGuard.Guard.WAIT);
		net.minecraft.world.entity.animal.equine.AbstractChestedHorse donkey = (net.minecraft.world.entity.animal.equine.AbstractChestedHorse) make.apply(
				net.minecraft.world.entity.EntityTypes.DONKEY);
		donkey.setChest(true);
		expect.accept(donkey, ArrivalGuard.Guard.WAIT);
		net.minecraft.world.entity.TamableAnimal wolf = (net.minecraft.world.entity.TamableAnimal) make.apply(net.minecraft.world.entity.EntityTypes.WOLF);
		wolf.setTame(true, false);
		expect.accept(wolf, ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.VILLAGER), ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.IRON_GOLEM), ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.ALLAY), ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.ITEM), ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.OAK_BOAT), ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.CHEST_MINECART), ArrivalGuard.Guard.WAIT);
		net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow = (net.minecraft.world.entity.projectile.arrow.AbstractArrow) make.apply(
				net.minecraft.world.entity.EntityTypes.ARROW);
		arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.ALLOWED;
		expect.accept(arrow, ArrivalGuard.Guard.WAIT);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.ARMOR_STAND), ArrivalGuard.Guard.REFUSE);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.ITEM_FRAME), ArrivalGuard.Guard.REFUSE);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.PAINTING), ArrivalGuard.Guard.REFUSE);
		expect.accept(make.apply(net.minecraft.world.entity.EntityTypes.EXPERIENCE_ORB), ArrivalGuard.Guard.IGNORE);
		// Worldgen's own: a mineshaft's chest minecart whose loot was never rolled is left as worldgen leaves it.
		net.minecraft.world.entity.vehicle.ContainerEntity cart = (net.minecraft.world.entity.vehicle.ContainerEntity) make.apply(
				net.minecraft.world.entity.EntityTypes.CHEST_MINECART);
		cart.setContainerLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT);
		expect.accept((Entity) cart, ArrivalGuard.Guard.IGNORE);
		// A fox's pick-up is kept (it never makes it persistent); a drowned spawned with its shell is still wild.
		Mob fox = (Mob) make.apply(net.minecraft.world.entity.EntityTypes.FOX);
		fox.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
		fox.setGuaranteedDrop(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
		expect.accept(fox, ArrivalGuard.Guard.WAIT);
		Mob drowned = (Mob) make.apply(net.minecraft.world.entity.EntityTypes.DROWNED);
		drowned.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NAUTILUS_SHELL));
		drowned.setGuaranteedDrop(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
		expect.accept(drowned, ArrivalGuard.Guard.DISCARD);
		// Mobs as worldgen and the natural spawner leave them (their spawn equipment, variants, babies): wild, but a jockey
		// (riding or ridden: the ruling keeps those waiting). 20 of each kind, each in the test's own spot.
		BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
		List<String> natural = new ArrayList<>();
		for (net.minecraft.world.entity.EntityType<?> type : List.of(net.minecraft.world.entity.EntityTypes.FOX, net.minecraft.world.entity.EntityTypes.SKELETON,
				net.minecraft.world.entity.EntityTypes.ZOMBIE, net.minecraft.world.entity.EntityTypes.DROWNED, net.minecraft.world.entity.EntityTypes.LLAMA,
				net.minecraft.world.entity.EntityTypes.WOLF, net.minecraft.world.entity.EntityTypes.CHICKEN, net.minecraft.world.entity.EntityTypes.HORSE,
				net.minecraft.world.entity.EntityTypes.SPIDER, net.minecraft.world.entity.EntityTypes.PIGLIN, net.minecraft.world.entity.EntityTypes.DOLPHIN)) {
			for (int i = 0; i < 20; i++) {
				for (net.minecraft.world.entity.EntitySpawnReason reason : List.of(net.minecraft.world.entity.EntitySpawnReason.CHUNK_GENERATION,
						net.minecraft.world.entity.EntitySpawnReason.NATURAL)) {
					Mob mob = (Mob) make.apply(type);
					mob.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
					mob.finalizeSpawn(level, level.getCurrentDifficultyAt(at), reason, null);
					if (!mob.isPassenger() && !mob.isVehicle() && ArrivalGuard.guard(mob) != ArrivalGuard.Guard.DISCARD && natural.size() < 6) {
						natural.add(type.builtInRegistryHolder().key().identifier().getPath() + " (" + reason + "): " + ArrivalGuard.guard(mob));
					}
				}
			}
		}
		helper.assertTrue(natural.isEmpty(), "a mob as spawned not wild: " + natural);
		helper.assertTrue(wrong.isEmpty(), "guarded wrong: " + wrong);
		helper.succeed();
	}

	/**
	 * FIX-R4-III, the review's items 1 and 2, on the scheduler's own path: a tamed horse 5 from a box keeps its site waiting
	 * (the build released before its first chunk, its tickets off, no failure counted, the ration untouched, not chosen
	 * again until its wait is over; once the horse is gone it arrives, the wild rabbit in its way discarded); an armor stand
	 * 3 from a box, and a bed 6 from one, refuse their sites for good.
	 */
	@GameTest(maxTicks = 3000)
	public void whatStandsInTheWayIsGuarded(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		TestEnv env = new TestEnv(level);
		Arrivals arrivals = new Arrivals(env);
		List<Entity> made = new ArrayList<>();
		List<ChunkPos> held = new ArrayList<>();
		List<BlockPos> blocks = new ArrayList<>();
		Decided.Decision[] site = {null, null, null};
		Steps steps = new Steps(() -> {
			stop(arrivals);
			made.forEach(Entity::discard);
			blocks.forEach(b -> level.setBlock(b, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
			releaseHeld(level, held);
			doneWithK4();
		});
		java.util.function.BiFunction<net.minecraft.world.entity.EntityType<? extends Entity>, BlockPos, Entity> spawn = (type, at) -> {
			Entity e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			if (e == null) {
				throw wrong("no " + type);
			}
			e.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
			level.addFreshEntity(e);
			made.add(e);
			return e;
		};
		java.util.function.Supplier<Boolean> run = () -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			return false;
		};
		steps.once(() -> {
			Decided.Decision p = defer(level, k4, new ChunkPos(174_001, -173_003), 91L);
			site[0] = p;
			env.sites.add(p);
			BoundingBox box = p.box();
			held.addAll(ArrivalBuild.chunksOf(box.inflatedBy(16)));
			loadHeld(level, held);
			net.minecraft.world.entity.animal.equine.AbstractHorse horse = (net.minecraft.world.entity.animal.equine.AbstractHorse) spawn.apply(
					net.minecraft.world.entity.EntityTypes.HORSE, atBox(box, box.maxX() + 5, box.minZ() + 3));
			horse.setTamed(true);
			spawn.apply(net.minecraft.world.entity.EntityTypes.RABBIT, atBox(box, box.minX() + 3, box.minZ() + 3));
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("p not begun: " + did);
			}
		}).then(run::get).once(() -> {
			Decided.Decision p = site[0];
			if (!arrivals.last().startsWith("waits: horse") || Decided.state(p) != Sites.State.DEFERRED || env.data.build() != null
					|| env.data.failures(p.kind(), p.chunk()) != 0 || env.data.ration().arrivals() != 0 || !arrivals.waiting(p.kind(), p.chunk())) {
				throw wrong("a tamed horse 5 off did not keep p waiting: " + arrivals.last() + ", " + Decided.state(p) + ", failures "
						+ env.data.failures(p.kind(), p.chunk()));
			}
			String did = arrivals.check(server);
			if (arrivals.running() != null) {
				throw wrong("p chosen again while it waits: " + did);
			}
			made.removeIf(e -> {
				if (e instanceof net.minecraft.world.entity.animal.equine.AbstractHorse) {
					e.discard();
					return true;
				}
				return false;
			});
			arrivals.forgetWaits();
			did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("p not begun once the horse is gone: " + did);
			}
		}).then(run::get).once(() -> {
			Decided.Decision p = site[0];
			if (Decided.state(p) != Sites.State.BUILT || arrivals.last().indexOf("arrived") < 0) {
				throw wrong("p did not arrive: " + arrivals.last());
			}
			if (made.stream().anyMatch(Entity::isAlive)) {
				throw wrong("the wild rabbit in its way was not discarded");
			}
			// q: an armor stand 3 from its box; r: a bed 6 from its box: refused for good before writing.
			env.sites.clear();
			env.data.ration(ArrivalRules.Ration.NONE);
			Decided.Decision q = defer(level, k4, new ChunkPos(174_001, -173_053), 92L);
			site[1] = q;
			env.sites.add(q);
			List<ChunkPos> more = ArrivalBuild.chunksOf(q.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			spawn.apply(net.minecraft.world.entity.EntityTypes.ARMOR_STAND, atBox(q.box(), q.box().minX() - 3, q.box().minZ() + 4));
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("q not begun: " + did);
			}
		}).then(run::get).once(() -> {
			if (Decided.state(site[1]) != Sites.State.REFUSED || !arrivals.last().contains("armor_stand")) {
				throw wrong("an armor stand 3 off did not refuse q for good: " + arrivals.last() + ", " + Decided.state(site[1]));
			}
			env.sites.clear();
			Decided.Decision r = defer(level, k4, new ChunkPos(174_001, -173_103), 93L);
			site[2] = r;
			env.sites.add(r);
			List<ChunkPos> more = ArrivalBuild.chunksOf(r.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			BlockPos head = atBox(r.box(), r.box().maxX() + 6, r.box().maxZ() - 2);
			level.setBlock(head, Blocks.BED.white().defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART,
					net.minecraft.world.level.block.state.properties.BedPart.HEAD), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
			blocks.add(head);
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("r not begun: " + did);
			}
		}).then(run::get).once(() -> {
			if (Decided.state(site[2]) != Sites.State.REFUSED || !arrivals.last().contains("a point of interest: home")) {
				throw wrong("a bed 6 off did not refuse r for good: " + arrivals.last() + ", " + Decided.state(site[2]));
			}
		});
		steps.run(helper);
	}

	/** The top of the ground at ({@code x}, {@code z}): where a thing stands. */
	static BlockPos ground(ServerLevel level, int x, int z) {
		return new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	/** A point at ({@code x}, {@code z}) one over the floor of {@code box} (the demo's house stands over the flat land, not on it). */
	static BlockPos atBox(BoundingBox box, int x, int z) {
		return new BlockPos(x, box.minY() + 1, z);
	}

	/**
	 * FIX-R4-III, the review's items 2 and 6: a build begun is always finished. A player (here online; one offline parks the build: FIX-R4-IV)
	 * inside the part of a chunk not yet written keeps that chunk waiting while the others are written, then it is written
	 * once he leaves; a named sheep walked into a chunk not yet written is moved clear of the box, alive; a fix-up that fails
	 * three times in a row is passed over and the place is still finished, attached and known (R4-1 refused a site whose
	 * build failed three times, leaving its blocks with no start). Before its first chunk a failure releases the build, its
	 * site waits and the failure is counted by site and saved; the third refuses it for good.
	 */
	@GameTest(maxTicks = 3000)
	public void aBuildBegunIsAlwaysFinished(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		TestEnv env = new TestEnv(level);
		Arrivals arrivals = new Arrivals(env);
		List<Entity> made = new ArrayList<>();
		List<ChunkPos> held = new ArrayList<>();
		Decided.Decision[] site = {null, null};
		int[] waitedFor = {0};
		Steps steps = new Steps(() -> {
			stop(arrivals);
			made.forEach(Entity::discard);
			releaseHeld(level, held);
			doneWithK4();
		});
		steps.once(() -> {
			Decided.Decision t = defer(level, k4, new ChunkPos(174_101, -173_003), 94L);
			site[0] = t;
			env.sites.add(t);
			held.addAll(ArrivalBuild.chunksOf(t.box().inflatedBy(16)));
			loadHeld(level, held);
			if (ArrivalBuild.chunksOf(t.box()).size() < 3) {
				throw wrong("the demo's box has too few chunks for this test: " + ArrivalBuild.chunksOf(t.box()).size());
			}
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("t not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				throw wrong("t ended early: " + arrivals.last());
			}
			pump(level);
			arrivals.tick(server);
			if (build.written().cardinality() < 1) {
				return false;
			}
			// Its first chunk written: a player (online in the overworld: an offline one parks the build, FIX-R4-IV) in the last chunk's part, a named sheep in the second's;
			// and its finishing made to fail 3 times.
			List<ChunkPos> chunks = build.boxChunks();
			BoundingBox box = site[0].box();
			ArrivalRules.Presence player = new ArrivalRules.Presence(box.maxX(), box.minY() + 1, box.maxZ(), 0, true);
			int taken = 0;
			for (ChunkPos c : chunks) {
				taken += ArrivalRules.occupied(part(box, c), List.of(player)) ? 1 : 0;
			}
			if (taken != 1 || !ArrivalRules.occupied(part(box, chunks.getLast()), List.of(player))) {
				throw wrong("the test's player takes " + taken + " chunks of the box, not its last one alone");
			}
			env.others.add(player);
			int second = build.written().nextClearBit(0);
			BoundingBox secondPart = part(box, chunks.get(second));
			Entity sheep = net.minecraft.world.entity.EntityTypes.SHEEP.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
			BlockPos at = atBox(box, (secondPart.minX() + secondPart.maxX()) / 2, (secondPart.minZ() + secondPart.maxZ()) / 2);
			sheep.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
			sheep.setCustomName(Component.literal("Wool"));
			level.addFreshEntity(sheep);
			made.add(sheep);
			build.failNextAt(ArrivalBuild.Step.FINISHING, 3);
			return true;
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				throw wrong("t ended with a player in it: " + arrivals.last());
			}
			pump(level);
			arrivals.tick(server);
			int left = build.boxChunks().size() - build.written().cardinality();
			if (left > 1) {
				return false;
			}
			if (left == 0 || build.written().get(build.boxChunks().size() - 1)) {
				throw wrong("the chunk with a player in it was written: " + build.describe());
			}
			return ++waitedFor[0] >= 40;
		}).once(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null || build.step() != ArrivalBuild.Step.WRITING || build.occupiedTicks() < 30) {
				throw wrong("not waiting for the player: " + (build == null ? arrivals.last() : build.describe()));
			}
			Entity sheep = made.getFirst();
			if (!sheep.isAlive() || site[0].box().isInside(sheep.blockPosition()) || build.movedClear() < 1) {
				throw wrong("the named sheep was not moved clear: " + sheep.blockPosition().toShortString() + ", " + build.describe());
			}
			env.others.clear();
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			return false;
		}).once(() -> {
			Decided.Decision t = site[0];
			loadHeld(level, ArrivalBuild.chunksOf(t.box()));
			if (Decided.state(t) != Sites.State.BUILT || env.places.places().size() != 1 || !attached(level, t, k4.value())) {
				throw wrong("t not finished, attached and known after its finishing failed: " + arrivals.last() + ", " + Decided.state(t));
			}
			if (env.data.failures(t.kind(), t.chunk()) != 0) {
				throw wrong("its failures not forgotten once it arrived: " + env.data.failures(t.kind(), t.chunk()));
			}
			// v: a failure before its first chunk, its third in all (two saved before): refused for good; the first two wait.
			env.sites.clear();
			env.data.ration(ArrivalRules.Ration.NONE);
			Decided.Decision v = defer(level, k4, new ChunkPos(174_101, -173_053), 95L);
			site[1] = v;
			env.sites.add(v);
			List<ChunkPos> more = ArrivalBuild.chunksOf(v.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("v not begun: " + did);
			}
			arrivals.running().failNextAt(ArrivalBuild.Step.LOADING, 1);
			pump(level);
			arrivals.tick(server);
			if (arrivals.running() != null || Decided.state(v) != Sites.State.DEFERRED || env.data.failures(v.kind(), v.chunk()) != 1
					|| !arrivals.waiting(v.kind(), v.chunk()) || env.data.build() != null) {
				throw wrong("a failure before writing: " + arrivals.last() + ", " + Decided.state(v) + ", failures " + env.data.failures(v.kind(), v.chunk()));
			}
			ArrivalData back = env.data.reloaded();
			if (back.failures(v.kind(), v.chunk()) != 1) {
				throw wrong("the failures not saved: " + back.failures(v.kind(), v.chunk()));
			}
			env.data.failed(v.kind(), v.chunk());
			arrivals.forgetWaits();
			did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("v not begun again: " + did);
			}
			arrivals.running().failNextAt(ArrivalBuild.Step.LOADING, 1);
			pump(level);
			arrivals.tick(server);
			if (arrivals.running() != null || Decided.state(v) != Sites.State.REFUSED || !arrivals.last().contains("refused for good")) {
				throw wrong("a third failure before writing did not refuse v for good: " + arrivals.last() + ", " + Decided.state(v));
			}
		});
		steps.run(helper);
	}

	/**
	 * FIX-R4-IV: a build begun whose last chunk is held only by an offline player's saved position is parked (its tickets off,
	 * its progress kept, its site not chosen as a new one); the scheduler then builds another site, the ration still applying;
	 * once the player's position is gone the parked build is resumed first and finished. A second one parked for 3 played hours
	 * is written through the chunk the offline player holds, and he is named to be moved out (a safe spot just outside its box).
	 */
	@GameTest(maxTicks = 6000)
	public void aBuildHeldByAnAbsentPlayerIsParkedAnotherSiteBuildsAndItResumes(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		TestEnv env = new TestEnv(level);
		Arrivals arrivals = new Arrivals(env);
		List<ChunkPos> held = new ArrayList<>();
		Decided.Decision[] site = {null, null, null};
		ArrivalRules.Presence[] player = {null};
		int[] ticks = {0};
		java.util.UUID who = new java.util.UUID(0xA1016L, 4L);
		Steps steps = new Steps(() -> {
			stop(arrivals);
			releaseHeld(level, held);
			doneWithK4();
		});
		steps.once(() -> {
			Decided.Decision t = defer(level, k4, new ChunkPos(174_101, -173_203), 96L);
			site[0] = t;
			env.sites.add(t);
			List<ChunkPos> more = ArrivalBuild.chunksOf(t.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			if (ArrivalBuild.chunksOf(t.box()).size() < 3) {
				throw wrong("the demo's box has too few chunks for this test: " + ArrivalBuild.chunksOf(t.box()).size());
			}
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("t not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				throw wrong("t ended early: " + arrivals.last());
			}
			pump(level);
			arrivals.tick(server);
			if (build.written().cardinality() < 1) {
				return false;
			}
			BoundingBox box = site[0].box();
			player[0] = new ArrivalRules.Presence(box.maxX(), box.minY() + 1, box.maxZ(), 0, false, who);
			env.others.add(player[0]);
			return true;
		}).then(() -> {
			// Everything but the chunk the offline player holds is written, then the build is parked.
			pump(level);
			arrivals.tick(server);
			if (++ticks[0] > 2500) {
				throw wrong("not parked: " + arrivals.last() + ", " + (arrivals.running() == null ? "" : arrivals.running().describe()));
			}
			return arrivals.running() == null;
		}).once(() -> {
			Decided.Decision t = site[0];
			ArrivalData.Build b = env.data.build();
			if (!arrivals.last().startsWith("parked") || b != null || env.data.parked().size() != 1 || !env.data.isParked(t.kind(), t.chunk())
					|| Decided.state(t) != Sites.State.DEFERRED || env.data.parked().getFirst().build().written().isEmpty()) {
				throw wrong("t not parked with its progress: " + arrivals.last() + ", " + env.data.parked() + ", " + Decided.state(t));
			}
			if (env.data.parked().getFirst().build().written().cardinality() != ArrivalBuild.chunksOf(t.box()).size() - 1) {
				throw wrong("t parked with more than its last chunk left: " + env.data.parked().getFirst().build().written());
			}
			// Another site: chosen and built while t is parked (t itself is not chosen again).
			Decided.Decision v = defer(level, k4, new ChunkPos(174_101, -173_253), 97L);
			site[1] = v;
			env.sites.add(v);
			List<ChunkPos> more = ArrivalBuild.chunksOf(v.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			String did = arrivals.check(server);
			if (arrivals.running() == null || !did.contains(v.kind()) || !arrivals.running().site().chunk().equals(v.chunk())) {
				throw wrong("another site not begun while t is parked: " + did);
			}
			ticks[0] = 0;
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			if (++ticks[0] > 2500) {
				throw wrong("v not finished: " + arrivals.last());
			}
			return false;
		}).once(() -> {
			Decided.Decision v = site[1];
			loadHeld(level, ArrivalBuild.chunksOf(v.box()));
			if (Decided.state(v) != Sites.State.BUILT || !attached(level, v, k4.value()) || env.data.parked().size() != 1 || env.data.ration().arrivals() != 1) {
				throw wrong("v not built beside the parked t: " + arrivals.last() + ", " + Decided.state(v) + ", ration " + env.data.ration());
			}
			// The player's saved position is gone: t is resumed first and finished.
			env.others.clear();
			env.data.ration(ArrivalRules.Ration.NONE);
			String did = arrivals.check(server);
			if (arrivals.running() == null || !did.startsWith("resumed") || !env.data.parked().isEmpty()
					|| !arrivals.running().site().chunk().equals(site[0].chunk())) {
				throw wrong("t not resumed first: " + did + ", " + env.data.parked());
			}
			ticks[0] = 0;
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			if (++ticks[0] > 2500) {
				throw wrong("t not finished after resuming: " + arrivals.last());
			}
			return false;
		}).once(() -> {
			Decided.Decision t = site[0];
			loadHeld(level, ArrivalBuild.chunksOf(t.box()));
			if (Decided.state(t) != Sites.State.BUILT || !attached(level, t, k4.value()) || env.data.build() != null || env.places.places().size() != 2) {
				throw wrong("t not finished and known after it resumed: " + arrivals.last() + ", " + Decided.state(t));
			}
			// u: parked again for a player offline; after 3 played hours it is written through and he is named to be moved out.
			env.sites.clear();
			env.data.ration(ArrivalRules.Ration.NONE);
			Decided.Decision u = defer(level, k4, new ChunkPos(174_101, -173_303), 98L);
			site[2] = u;
			env.sites.add(u);
			List<ChunkPos> more = ArrivalBuild.chunksOf(u.box().inflatedBy(16));
			held.addAll(more);
			loadHeld(level, more);
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("u not begun: " + did);
			}
			ticks[0] = 0;
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				throw wrong("u ended early: " + arrivals.last());
			}
			pump(level);
			arrivals.tick(server);
			if (build.written().cardinality() < 1) {
				return false;
			}
			BoundingBox box = site[2].box();
			player[0] = new ArrivalRules.Presence(box.maxX(), box.minY() + 1, box.maxZ(), 0, false, who);
			env.others.add(player[0]);
			return true;
		}).then(() -> {
			pump(level);
			arrivals.tick(server);
			if (++ticks[0] > 2500) {
				throw wrong("u not parked: " + arrivals.last());
			}
			return arrivals.running() == null;
		}).once(() -> {
			env.hours += 2.9;
			arrivals.forgetWaits();
			String did = arrivals.check(server);
			if (arrivals.running() != null || env.data.parked().size() != 1) {
				throw wrong("u resumed before 3 hours with the player still there: " + did);
			}
			env.hours += 0.2;
			did = arrivals.check(server);
			if (arrivals.running() == null || !did.startsWith("resumed") || !env.data.through() || env.data.moveOf(who) == null
					|| !env.data.moveOf(who).equals(site[2].box())) {
				throw wrong("u not written through after 3 hours: " + did + ", through " + env.data.through() + ", move " + env.data.moveOf(who));
			}
			ticks[0] = 0;
		}).then(() -> {
			if (arrivals.running() == null) {
				return true;
			}
			pump(level);
			arrivals.tick(server);
			if (++ticks[0] > 2500) {
				throw wrong("u not finished through the held chunk: " + arrivals.last());
			}
			return false;
		}).once(() -> {
			Decided.Decision u = site[2];
			loadHeld(level, ArrivalBuild.chunksOf(u.box()));
			if (Decided.state(u) != Sites.State.BUILT || !attached(level, u, k4.value()) || env.data.through() || env.data.moveOf(who) == null) {
				throw wrong("u not finished through, or its move lost: " + arrivals.last() + ", " + Decided.state(u) + ", through " + env.data.through());
			}
			BoundingBox box = u.box();
			BlockPos spot = com.forzacode.a1016_02.world.sc2.arrive.ArrivalGuard.safeSpot(level, box, box.maxX(), box.maxZ());
			if (spot == null || ArrivalRules.insideBox(box, spot.getX(), spot.getY(), spot.getZ()) || !level.getBlockState(spot).getCollisionShape(level, spot).isEmpty()) {
				throw wrong("no safe spot just outside u's box: " + spot);
			}
		});
		steps.run(helper);
	}

	/** The part of {@code box} in a chunk's column. */
	static BoundingBox part(BoundingBox box, ChunkPos c) {
		return new BoundingBox(Math.max(box.minX(), c.getMinBlockX()), box.minY(), Math.max(box.minZ(), c.getMinBlockZ()), Math.min(box.maxX(), c.getMaxBlockX()),
				box.maxY(), Math.min(box.maxZ(), c.getMaxBlockZ()));
	}

	/**
	 * FIX-R4-III, the review's item 4, on the live world's chunks ({@code OldSites.settle} at load): a pending site whose
	 * start chunk generated with no start is deferred; one whose start chunk holds a start of its kind is built; one whose
	 * start chunk never generated stays pending.
	 */
	@GameTest
	public void aPendingSiteWhoseStartChunkGeneratedIsSettled(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		ChunkPos a = new ChunkPos(174_201, -173_003);
		ChunkPos b = new ChunkPos(174_201, -173_013);
		ChunkPos c = new ChunkPos(9_174_201, -9_173_023);
		List<ChunkPos> held = List.of(a, b);
		Decided.Decision[] d = new Decided.Decision[3];
		try {
			loadHeld(level, held);
			Snapshot ruled = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, level.getSeed(), 7L, Map.of(K4, DemoKind.CONFIG), true, 0.0, C);
			ChunkPos[] chunks = {a, b, c};
			for (int i = 0; i < 3; i++) {
				Start start = new Start(new BlockPos(chunks[i].getMinBlockX() + 2, -50, chunks[i].getMinBlockZ() + 2), Direction.NORTH, 0, 96L + i);
				Shape shape = Sc2Kind.get(K4).shape(Sc2Kind.resolved(K4, start), Terrains.noise(level));
				d[i] = Sc2Structure.made(K4, chunks[i], Sc2Kind.resolved(K4, start), shape, -61, ruled);
				Decided.put(d[i]);
			}
			// b's start chunk holds a start of its kind (as worldgen made it before the stop lost its state).
			StructureStart start = new StructureStart(k4.value(), b, 0, new PiecesContainer(List.of(Sc2Piece.held(K4, d[1].start(),
					Sc2Kind.get(K4).shape(d[1].start(), Terrains.noise(level))))));
			level.getChunk(b.x(), b.z()).setStartForStructure(k4.value(), start);
			int moved = com.forzacode.a1016_02.world.sc2.kit.OldSites.settle(level, C, List.of(d));
			helper.assertTrue(Decided.state(d[0]) == Sites.State.DEFERRED && Decided.state(d[1]) == Sites.State.BUILT && Decided.state(d[2]) == Sites.State.PENDING
					&& moved == 2, "settled: " + Decided.state(d[0]) + ", " + Decided.state(d[1]) + ", " + Decided.state(d[2]) + " (" + moved + ")");
		} finally {
			level.getChunk(b.x(), b.z()).setStartForStructure(k4.value(), StructureStart.INVALID_START);
			for (Decided.Decision x : d) {
				if (x != null) {
					Decided.forget(x.kind(), x.chunk());
				}
			}
			releaseHeld(level, held);
			doneWithK4();
		}
		helper.succeed();
	}

	/**
	 * Once writing, a player within 192 gets the rest written as fast as the rush's budget a tick lets (here in a tick or
	 * two); a build stopped with two chunks written (a restart as near as a game test comes: its data saved and loaded, its
	 * tickets off, every chunk of its land unloaded for 40 ticks, a new scheduler) is finished first, from its third chunk,
	 * its land loaded back from disk, and is block for block a build never stopped (the same start 128 blocks east, written
	 * uninterrupted). The site's state in {@code Decided} stays in memory (a real restart reads it from the world's data:
	 * {@code SelfCreated4ArrivalTestsUnit}).
	 */
	@GameTest(maxTicks = 3000)
	public void aBuildIsRushedNearAPlayerAndResumedAfterARestart(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Holder<Structure> k4 = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(K4_KEY);
		useK4();
		ChunkPos cChunk = new ChunkPos(173_101, -173_003);
		ChunkPos eChunk = new ChunkPos(173_201, -173_003);
		Decided.Decision[] sites = new Decided.Decision[2];
		TestEnv env = new TestEnv(level);
		Arrivals first = new Arrivals(env);
		Arrivals[] now = {first};
		int[] rushedAt = {0};
		int[] unloaded = {0};
		ArrivalData.Build[] stopped = {null};
		Steps steps = new Steps(() -> {
			stop(now[0]);
			stop(first);
			doneWithK4();
		});
		steps.once(() -> {
			// Each site deferred in the tick its scheduler looks (the live one never sees it deferred).
			sites[0] = defer(level, k4, cChunk, 83L);
			env.sites.add(sites[0]);
			String did = first.check(server);
			if (first.running() == null) {
				throw wrong("c not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = first.running();
			if (build == null) {
				throw wrong("c ended early: " + first.last());
			}
			pump(level);
			first.tick(server);
			if (build.written().cardinality() >= 1) {
				// A player comes within 192: the rest at once, in the next tick.
				env.viewers.add(new ArrivalRules.Viewer(sites[0].box().maxX() + 100, sites[0].box().minZ(), 160));
				return true;
			}
			return false;
		}).then(() -> {
			// The rest as fast as the rush's budget a tick lets: a few chunks of flat land in one or two ticks.
			ArrivalBuild build = first.running();
			if (build == null) {
				throw wrong("c ended while rushed");
			}
			pump(level);
			first.tick(server);
			rushedAt[0]++;
			if (build.written().cardinality() < build.boxChunks().size()) {
				if (rushedAt[0] > 3) {
					throw wrong("not rushed: " + build.written().cardinality() + " of " + build.boxChunks().size() + " after " + rushedAt[0] + " ticks");
				}
				return false;
			}
			if (!build.rushed() || build.rushTicks() > 3) {
				throw wrong("not rushed: " + build.describe());
			}
			return true;
		}).then(() -> {
			if (first.running() == null) {
				return true;
			}
			pump(level);
			first.tick(server);
			return false;
		}).once(() -> {
			if (Decided.state(sites[0]) != Sites.State.BUILT || env.places.places().size() != 1) {
				throw wrong("the rushed build did not end known: " + first.last());
			}
			env.viewers.clear();
			env.sites.clear();
			sites[1] = defer(level, k4, eChunk, 84L);
			env.sites.add(sites[1]);
			// The ration was spent by c: a test's clock does not move, so it is given back.
			env.data.ration(ArrivalRules.Ration.NONE);
			String did = first.check(server);
			if (first.running() == null) {
				throw wrong("e not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = first.running();
			if (build == null) {
				throw wrong("e ended early");
			}
			pump(level);
			first.tick(server);
			if (build.written().cardinality() < 2) {
				return false;
			}
			// The server stops: the build's tickets go, what is saved is read back by a new scheduler.
			ArrivalData.Build saved = env.data.build();
			if (saved == null || saved.phase() != ArrivalData.Phase.WRITING || saved.written().cardinality() != 2) {
				throw wrong("its progress not saved: " + saved);
			}
			stop(first);
			env.data = env.data.reloaded();
			stopped[0] = saved;
			return true;
		}).then(() -> {
			// As at a restart: every chunk of its land unloaded (saved, nothing holds them) for 40 ticks before it goes on.
			pump(level);
			boolean none = true;
			for (ChunkPos c : ArrivalBuild.chunksOf(sites[1].box().inflatedBy(16))) {
				none &= level.getChunkSource().getChunkNow(c.x(), c.z()) == null;
			}
			unloaded[0] = none ? unloaded[0] + 1 : 0;
			return unloaded[0] >= 40;
		}).once(() -> {
			Arrivals second = new Arrivals(env);
			now[0] = second;
			String did = second.check(server);
			ArrivalBuild resumed = second.running();
			if (resumed == null || !resumed.written().equals(stopped[0].written())) {
				throw wrong("not resumed: " + did);
			}
		}).then(() -> {
			if (now[0].running() == null) {
				return true;
			}
			pump(level);
			now[0].tick(server);
			return false;
		}).once(() -> {
			Decided.Decision e = sites[1];
			if (Decided.state(e) != Sites.State.BUILT || env.places.places().size() != 2 || env.data.build() != null) {
				throw wrong("the resumed build did not end known: " + now[0].last() + ", " + Decided.state(e));
			}
			// The same start 128 east, built in one go: block for block the same.
			Start twin = new Start(e.start().origin().east(128), e.start().facing(), e.start().variant(), e.start().seed(), e.start().version());
			StructureStart start = Live.startOf(level, k4, twin);
			Live.placeStart(level, start);
			BoundingBox box = e.box();
			loadHeld(level, ArrivalBuild.chunksOf(box));
			int differ = 0;
			String first1 = "";
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
			for (int x = box.minX(); x <= box.maxX(); x++) {
				for (int z = box.minZ(); z <= box.maxZ(); z++) {
					for (int y = box.minY(); y <= box.maxY(); y++) {
						BlockState s = level.getBlockState(p.set(x, y, z));
						BlockState t = level.getBlockState(q.set(x + 128, y, z));
						if (s != t) {
							if (differ++ == 0) {
								first1 = p.toShortString() + " " + s + " / " + t;
							}
						}
					}
				}
			}
			releaseHeld(level, ArrivalBuild.chunksOf(box));
			if (differ != 0) {
				throw wrong("the resumed build differs from one never stopped in " + differ + " cells, first " + first1);
			}
			// A stop after it was made known but before its build's own data was saved again: the saved build is forgotten,
			// the place never made known twice.
			env.data.build(stopped[0]);
			Arrivals third = new Arrivals(env);
			String did = third.check(server);
			boolean again = third.running() != null;
			stop(third);
			if (again || env.data.build() != null || env.places.places().size() != 2) {
				throw wrong("a finished build resumed: " + did + ", places " + env.places.places().size());
			}
		});
		steps.run(helper);
	}

	/**
	 * The chunk system's queued main-thread work run for about the time a playing server leaves it between two ticks (a game
	 * test server runs its ticks back to back with no time between them): chunks asked by a ticket get made and loaded.
	 */
	static void pump(ServerLevel level) {
		long until = System.nanoTime() + PUMP_NANOS;
		level.getServer().managedBlock(() -> System.nanoTime() > until);
		TestChunks.settle(level);
	}

	/** The time a playing server has between two ticks for its queued work, about (wall nanoseconds). */
	static final long PUMP_NANOS = 20_000_000L;

	static void stop(Arrivals arrivals) {
		arrivals.stop();
	}

	static void loadHeld(ServerLevel level, List<ChunkPos> chunks) {
		for (ChunkPos c : chunks) {
			level.getChunkSource().addTicketWithRadius(HOLD, c, 0);
		}
		for (ChunkPos c : chunks) {
			level.getChunk(c.x(), c.z());
		}
	}

	static void releaseHeld(ServerLevel level, List<ChunkPos> chunks) {
		for (ChunkPos c : chunks) {
			level.getChunkSource().removeTicketWithRadius(HOLD, c, 0);
		}
	}

	// --- real land ---

	/** A level on the default overworld noise whose seed is its own (R4-X's), structures placed when a start is set. */
	static final class RealLevel extends ServerLevel {
		static final Map<ResourceKey<Level>, Long> SEEDS = new ConcurrentHashMap<>();
		private volatile @Nullable StructureManager withStructures;

		RealLevel(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess storage, ServerLevelData data, ResourceKey<Level> key,
				LevelStem stem, long seed) {
			super(server, executor, storage, data, key, stem, false, BiomeManager.obfuscateSeed(seed), List.of(), false);
		}

		@Override
		public long getSeed() {
			ResourceKey<Level> key = dimension();
			Long seed = key == null ? null : SEEDS.get(key);
			return seed != null ? seed : super.getSeed();
		}

		/** The test server's options say no structures; this level's manager says yes (both copies alike: the twin needs it). */
		@Override
		public StructureManager structureManager() {
			StructureManager base = super.structureManager();
			if (base == null) {
				return null;
			}
			StructureManager made = withStructures;
			if (made == null) {
				synchronized (this) {
					made = withStructures;
					if (made == null) {
						made = new StructureManager(this, new WorldOptions(getSeed(), true, false), (StructureCheck) read(StructureManager.class, base, "structureCheck"));
						withStructures = made;
					}
				}
			}
			return made;
		}
	}

	static Object read(Class<?> owner, Object target, String name) {
		try {
			Field f = owner.getDeclaredField(name);
			f.setAccessible(true);
			return f.get(target);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
		}
	}

	/** A real-noise level of this name and seed, registered in the server's levels (it ticks and saves); the same one again if it exists. */
	@SuppressWarnings("unchecked")
	static ServerLevel realLevel(MinecraftServer server, String name, long seed) {
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, A1016_02.id(name));
		ServerLevel existing = server.getLevel(key);
		if (existing != null) {
			return existing;
		}
		RealLevel.SEEDS.put(key, seed);
		RegistryAccess registries = server.registryAccess();
		Holder<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
		MultiNoiseBiomeSource biomes = MultiNoiseBiomeSource.createFromPreset(
				registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		LevelStem stem = new LevelStem(server.overworld().dimensionTypeRegistration(), new NoiseBasedChunkGenerator(biomes, settings));
		Executor executor = (Executor) read(MinecraftServer.class, server, "executor");
		LevelStorageSource.LevelStorageAccess storage = (LevelStorageSource.LevelStorageAccess) read(MinecraftServer.class, server, "storageSource");
		ServerLevelData data = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());
		RealLevel level = new RealLevel(server, executor, storage, data, key, stem, seed);
		Map<ResourceKey<Level>, ServerLevel> levels = (Map<ResourceKey<Level>, ServerLevel>) read(MinecraftServer.class, server, "levels");
		levels.put(key, level);
		return level;
	}

	/**
	 * Takes a level {@link #realLevel} made out of the server's levels again, between two ticks (a server task: no level is
	 * being ticked then): saved, closed (its chunk system's threads stopped) and forgotten, so it does not tick and save for
	 * the rest of the run. Its files stay in the run's folder.
	 */
	static void dropLevel(MinecraftServer server, String name) {
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, A1016_02.id(name));
		server.execute(() -> {
			@SuppressWarnings("unchecked")
			Map<ResourceKey<Level>, ServerLevel> levels = (Map<ResourceKey<Level>, ServerLevel>) read(MinecraftServer.class, server, "levels");
			ServerLevel level = levels.get(key);
			if (!(level instanceof RealLevel)) {
				return;
			}
			levels.remove(key);
			try {
				level.save(null, true, false);
				level.close();
			} catch (java.io.IOException | RuntimeException e) {
				A1016_02.LOGGER.warn("[a1016] sc4a: a test level not closed cleanly", e);
			}
			RealLevel.SEEDS.remove(key);
		});
	}

	/**
	 * The cold small site of the spike's seed (found by {@link #findSitesWhenAsked}): a 20 at 64 in snowy plains, its
	 * start chunk the candidate (worldgen's own case). Not tied to a shape version: a decision made now is tied to the
	 * kind's current one (R4-S's quiet version, 4), as {@code Sc2Structure.site} ties it.
	 */
	static final ChunkPos COLD_CHUNK = new ChunkPos(-57, 4);
	static final Start COLD_START = new Start(new BlockPos(-912, 78, 64), Direction.EAST, 4, 7744208578815005326L);
	static final BoundingBox COLD_BOX = new BoundingBox(-946, 55, 30, -879, 133, 97);
	/** R4-X's noise floor between two copies of the same land (cells per 1 000), the most it measured: inside the box, round it. */
	static final double FLOOR_INSIDE = 2.5;
	static final double FLOOR_RING = 1.8;
	/** The margin over the floor held here (CI's runners decorate in other orders too). */
	static final double MARGIN = 1.5;
	/**
	 * The ring with its trees, plants and snow (per 1 000): those grow differently in every copy (R4-1 measured 1.8 to 3.3
	 * over eight runs of this site, the trees cut at the box's edge included), so only a sanity bound.
	 */
	static final double RING_ALL = 6.0;

	/**
	 * A cold small site deferred at its start chunk's generation arrives later, its land generated by the build itself:
	 * block for block what worldgen builds for the same start (the twin level, its start set before its chunks generated),
	 * within R4-X's noise floor; snow and ice laid on it as worldgen lays them; no mob left inside a block; known only
	 * once complete; no tick of the arrival over 25 ms of server-thread CPU (times the machine's factor); its start found by
	 * {@code /locate}'s structure check and by {@code /locate} itself; built at the kind's current shape version (R4-S's
	 * quiet square lit as worldgen lights it); its start and references read back after its chunks unloaded and loaded
	 * again. Its two levels are taken out of the server when it ends ({@link #dropLevel}).
	 */
	@GameTest(environment = ENV, maxTicks = 12_000)
	public void aDeferredSiteArrivesAsWorldgenBuildsIt(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		long seed = SelfCreated2HeightsTests.REAL_SEED;
		ServerLevel a = realLevel(server, "sc4r_a", seed);
		ServerLevel b = realLevel(server, "sc4r_b", seed);
		Holder<Structure> s20 = Sc2RealNoise.structures(helper.getLevel()).get("s20");
		Sc2Structure sc2 = (Sc2Structure) s20.value();
		// A decision made now: the start tied to the kind's current shape version (R4-S's quiet one).
		Start cold = Sc2Kind.resolved("s20", COLD_START);
		Shape shape = Sc2Kind.get("s20").shape(cold, Terrains.noise(a));
		helper.assertTrue(cold.version() == FloorShape.VERSION && FloorShape.VERSION >= FloorShape.QUIET_FROM && shape.quietSquare() != null,
				"not the quiet version: " + cold.version());
		helper.assertTrue(shape.box().equals(COLD_BOX) && FloorShape.sideOf(COLD_START.variant()) == 64, "the site's box moved: " + shape.box());
		List<ChunkPos> around = TestChunks.around(COLD_BOX);
		// The twin: worldgen builds the start set on its chunk before any neighbour exists.
		// Its piece held: nothing of this test's level is recorded in the server's own data.
		StructureStart twin = new StructureStart(sc2, COLD_CHUNK, 0, new PiecesContainer(List.of(Sc2Piece.held("s20", cold, shape))));
		ChunkAccess proto = b.getChunkSource().getChunk(COLD_CHUNK.x(), COLD_CHUNK.z(), ChunkStatus.STRUCTURE_STARTS, true);
		proto.setStartForStructure(sc2, twin);
		loadHeld(b, around);
		// The site decided (small) and deferred when its start chunk generated, as worldgen leaves it (in the tick its own
		// scheduler looks, so the live one never sees it deferred).
		Snapshot ruled = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, seed, 7L, Map.of(), true, 0.0, C);
		Decided.Decision site = Sc2Structure.made("s20", COLD_CHUNK, cold, shape, Terrains.noise(a).ground(-912, 64), ruled);
		helper.assertTrue(site.size() == SizeClass.SMALL, "not small: " + site.size());
		TestEnv env = new TestEnv(a);
		env.sites.add(site);
		Arrivals arrivals = new Arrivals(env);
		List<Long> tickCpu = new ArrayList<>();
		Map<ArrivalBuild.Step, Long> worst = new HashMap<>();
		boolean[] held = {false};
		int[] discarded = {0};
		List<Entity> named = new ArrayList<>();
		ArrivalBuild[] last = {null};
		int[] waited = {0};
		StructurePlacement placement = Sc2RealNoise.placement(helper.getLevel(), s20);
		List<String> report = new ArrayList<>();
		Steps steps = new Steps(() -> {
			stop(arrivals);
			releaseHeld(a, around);
			releaseHeld(b, around);
			// Nothing of this site left for others (no test puts a 20 in Decided; the test world's worldgen makes none).
			Decided.forget("s20", COLD_CHUNK);
			dropLevel(server, "sc4r_a");
			dropLevel(server, "sc4r_b");
		});
		steps.once(() -> {
			Decided.put(site);
			if (Decided.atGeneration(site, ruled, true) != Sites.State.DEFERRED) {
				throw wrong("not deferred");
			}
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				return true;
			}
			ArrivalBuild.Step at = build.step();
			pump(a);
			long t0 = CpuClock.nanos();
			arrivals.tick(server);
			long cpu = CpuClock.nanos() - t0;
			tickCpu.add(cpu);
			worst.merge(at, cpu, Math::max);
			discarded[0] = build.mobsDiscarded();
			last[0] = build;
			if (!held[0] && build.step() == ArrivalBuild.Step.WRITING) {
				// Its land is loaded (generated by the build): held by the test too, to read once it is done. Animals in
				// its way before the first chunk is written (this land had none of its own), and one with a name.
				for (ChunkPos c : around) {
					a.getChunkSource().addTicketWithRadius(HOLD, c, 0);
				}
				held[0] = true;
				animals(a, COLD_BOX, named);
			}
			if (arrivals.running() != null && (!env.places.places().isEmpty() || Decided.state(site) != Sites.State.DEFERRED
					|| startOn(a, COLD_CHUNK, sc2) != null)) {
				throw wrong("known before complete at " + build.step());
			}
			return arrivals.running() == null;
		}).once(() -> {
			if (Decided.state(site) != Sites.State.BUILT || env.places.places().size() != 1 || !attached(a, site, sc2)) {
				throw wrong("not known or not attached once complete: " + arrivals.last());
			}
			Live.settleLight(a, COLD_BOX.inflatedBy(16));
			Live.settleLight(b, COLD_BOX.inflatedBy(16));
			report.add("worst tick by step (ms CPU): " + fmt(worst));
			List<Long> writes = last[0] == null ? List.of() : last[0].writeNanos();
			report.add(String.format(Locale.ROOT, "chunk writes (CPU): first %.2f ms, the worst of the rest %.2f ms; %s", writes.isEmpty() ? 0 : writes.getFirst() / 1e6,
					writes.stream().skip(1).mapToLong(Long::longValue).max().orElse(0) / 1e6, last[0] == null ? "" : last[0].describe()));
		}).then(() -> {
			// /locate's per-chunk check, told on the next server task.
			StructureCheckResult r = a.structureManager().checkStructurePresence(COLD_CHUNK, sc2, placement, false);
			if (r == StructureCheckResult.START_PRESENT) {
				return true;
			}
			if (++waited[0] > 40) {
				throw wrong("/locate's check says " + r);
			}
			return false;
		}).once(() -> {
			// /locate itself: its search from a point 300 off the place (the command's call less its first gate, the server's
			// "generate structures" option, which a game test server has off).
			var found = locate(a, s20, new BlockPos(COLD_BOX.maxX() + 300, 70, COLD_BOX.maxZ() + 300));
			if (found == null || !ChunkPos.containing(found.getFirst()).equals(COLD_CHUNK)) {
				throw wrong("/locate found " + (found == null ? "nothing" : found.getFirst()));
			}
			report.add("/locate: " + found.getFirst().toShortString());
			// The quiet version's lit square stands as worldgen's twin has it.
			BoundingBox square = shape.quietSquare();
			int litA = 0;
			int litB = 0;
			for (BlockPos p : BlockPos.betweenClosed(square.minX(), square.minY(), square.minZ(), square.maxX(), square.maxY(), square.maxZ())) {
				litA += com.forzacode.a1016_02.world.sc2.kit.Fault.isLight(a.getBlockState(p)) ? 1 : 0;
				litB += com.forzacode.a1016_02.world.sc2.kit.Fault.isLight(b.getBlockState(p)) ? 1 : 0;
			}
			report.add("lights in its square: live " + litA + ", worldgen's " + litB);
			if (litA == 0 || litA != litB) {
				throw wrong("the quiet square's lights: live " + litA + ", worldgen's " + litB);
			}
		}).once(() -> {
			pump(a);
			pump(b);
			Compare cmp = compare(a, b, COLD_BOX);
			report.add(cmp.toString());
			int mobsA = 0;
			int inWall = 0;
			for (Mob m : a.getEntitiesOfClass(Mob.class, AABB.of(COLD_BOX), m -> !m.hasCustomName())) {
				mobsA++;
				inWall += insideABlock(a, m) ? 1 : 0;
			}
			if (discarded[0] < ANIMALS || named.isEmpty() || named.getFirst().isRemoved()) {
				throw wrong("the animals in its way: " + discarded[0] + " discarded of " + ANIMALS + ", the named one " + (named.isEmpty() ? "never there"
						: named.getFirst().isRemoved() ? "discarded" : "kept"));
			}
			int mobsB = b.getEntitiesOfClass(Mob.class, AABB.of(COLD_BOX), m -> true).size();
			report.add("mobs in the box: live " + mobsA + " (inside a block " + inWall + "), worldgen's " + mobsB + "; discarded before writing "
					+ discarded[0]);
			long max = tickCpu.stream().mapToLong(Long::longValue).max().orElse(0);
			double budget = CostBudget.of(25.0);
			report.add(String.format(Locale.ROOT, "ticks %d, worst %.2f ms CPU (budget %s)", tickCpu.size(), max / 1e6, CostBudget.note(25.0)));
			System.out.println("[a1016] sc4a " + String.join("; ", report));
			if (cmp.inside() > FLOOR_INSIDE * MARGIN || cmp.ringLand() > FLOOR_RING * MARGIN || cmp.ring() > RING_ALL) {
				throw wrong("the arrival is not worldgen's: " + cmp);
			}
			if (Math.abs(cmp.snowA() - cmp.snowB()) > Math.max(24, cmp.snowB() / 50)) {
				throw wrong("snow: live " + cmp.snowA() + ", worldgen's " + cmp.snowB());
			}
			if (inWall > 0) {
				throw wrong(inWall + " mobs inside a block");
			}
			if (max / 1e6 > budget) {
				throw wrong(String.format(Locale.ROOT, "a tick of the arrival took %.2f ms of server-thread CPU (%s)", max / 1e6, CostBudget.note(25.0)));
			}
			// Saved and loaded: every ticket off, the level's chunks gone, then loaded again from disk.
			releaseHeld(a, around);
			waited[0] = 0;
		}).then(() -> {
			if (a.getChunkSource().getLoadedChunksCount() == 0) {
				waited[0]++;
			} else {
				waited[0] = 0;
			}
			return waited[0] >= 40;
		}).once(() -> {
			loadHeld(a, around);
			if (!attached(a, site, sc2)) {
				throw wrong("its start or references were not saved");
			}
			StructureStart back = startOn(a, COLD_CHUNK, sc2);
			if (back == null || !(back.getPieces().getFirst() instanceof Sc2Piece piece) || !piece.kind().equals("s20") || !piece.start().equals(cold)) {
				throw wrong("the start read back: " + back);
			}
		});
		steps.run(helper);
	}

	// --- the live scheduler, end to end ---

	/** Its own test environment: it changes the world's stage and clock and has players online; nothing else runs then. */
	private static final String LIVE = "a1016_02:world/sc4_live";

	/**
	 * The live scheduler end to end ({@code Arrivals.LIVE}, driven by the server's own tick, every input the world's own:
	 * the live snapshot, the stage, the play clock, the players in the overworld, the world's arrival, place and crumb
	 * data). A 20 at 64 on the flat test land, deferred when its start chunk generated, its hour 2.5: with the clock shut
	 * (the world at 1.0 played hours) nothing happens at the scheduler's look; at 3.6 hours (its hour come, the first
	 * arrival's window over) a spectator 250 from its box keeps it waiting (every player counts, not only the one far off);
	 * once he leaves it is chosen and built over ticks, and when he comes within 150 as it writes the rest is rushed; it
	 * becomes known (the world's own data, {@code Decided}, its start on its chunk) only once complete, every tick of it
	 * under 50 ms of server-thread CPU (machine-scaled); its crumb line is planned and fixed in the world, and with the
	 * line's land loaded the crumbs' own retry lays every crumb.
	 */
	@GameTest(environment = LIVE, maxTicks = 6000)
	public void theLiveSchedulerBuildsAPlaceOnceItsHourComesAndLaysItsLine(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		helper.assertTrue(level == server.overworld(), "not the overworld");
		LiveWorld world = LiveWorld.keep(server);
		ArrivalData data = ArrivalData.get(server);
		helper.assertTrue(data.build() == null && Arrivals.LIVE.running() == null, "a live build under way already");
		ArrivalRules.Ration rationBefore = data.ration();
		List<ServerPlayer> players = new ArrayList<>();
		List<ChunkPos> held = new ArrayList<>();
		Decided.Decision[] site = {null};
		Remains.Place[] known = {null};
		ArrivalBuild[] build = {null};
		String[] lineKey = {null};
		int[] arrivedBefore = {Arrivals.LIVE.arrivedCount()};
		long[] lookAfter = {0};
		long[] worstTick = {0};
		Holder<Structure> s20 = Sc2RealNoise.structures(level).get("s20");
		Steps steps = new Steps(() -> {
			players.forEach(LiveWorld::disconnect);
			releaseHeld(level, held);
			Decided.Decision d = site[0];
			if (d != null) {
				Decided.forget(d.kind(), d.chunk());
				Snapshot snap = Snapshot.current();
				if (snap != null) {
					String prefix = com.forzacode.a1016_02.world.sc2.s32.CrumbLines.prefix(snap.seed(), snap.salt());
					com.forzacode.a1016_02.world.sc2.kit.Plans.forget(prefix + com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.placeId(d));
				}
			}
			if (lineKey[0] != null) {
				com.forzacode.a1016_02.world.sc2.s32.CrumbData.get(server).finishLaying(lineKey[0]);
			}
			if (known[0] != null) {
				WorldData.get(server).sc2().forget(known[0]);
			}
			data.ration(rationBefore);
			world.restore();
		});
		steps.then(() -> {
			// The world ready for crumbs first (its spawn known, its plans read: the first test of a run may come before).
			world.stage(Stage.TRACES);
			world.hours(1.0);
			return com.forzacode.a1016_02.world.sc2.s32.CrumbFeature.refusal(Snapshot.current(), com.forzacode.a1016_02.world.sc2.s32.S32.config()) == null;
		}).once(() -> {
			data.ration(ArrivalRules.Ration.NONE);
			Snapshot snap = Snapshot.current();
			BlockPos spawn = snap.spawn();
			// Far east of the spawn on its row: the line runs west toward it over flat land made for it. A place whose line
			// the kit plans with two crumbs or more (one the test land's villages leave room for: planned here apart from the
			// index, so the arrival's own planning is not done ahead of it).
			com.forzacode.a1016_02.world.gen.Terrain noise = Terrains.noise(level);
			com.forzacode.a1016_02.world.sc2.s32.Sc32Config c = com.forzacode.a1016_02.world.sc2.s32.S32.config();
			Decided.Decision d = null;
			for (int tries = 0; d == null && tries < 40; tries++) {
				int x0 = spawn.getX() + 16 * java.util.concurrent.ThreadLocalRandom.current().nextInt(200_000, 230_000);
				int z0 = spawn.getZ();
				var fit = com.forzacode.a1016_02.world.sc2.s20.FloorSiting.fit(noise, x0, z0, 64);
				int y = fit != null ? fit.floor() : SelfCreated3CrumbTests.GRASS + 1;
				long seed = 0x5C4A11L + tries * 7919L;
				while (!com.forzacode.a1016_02.world.sc2.s32.CrumbLines.chosen(seed, c.lineShare)) {
					seed++;
				}
				Start start = Sc2Kind.resolved("s20", new Start(new BlockPos(x0, y, z0), Direction.WEST, FloorShape.variant(64), seed));
				Shape shape = Sc2Kind.get("s20").shape(start, noise);
				Decided.Decision probe = Decided.Decision.made("s20", ChunkPos.containing(start.origin()), start, shape, y, SizeClass.SMALL, 2.5);
				if (plannedSpots(level, probe, snap, c, noise) >= 2) {
					d = probe;
				}
			}
			if (d == null) {
				throw wrong("no place with a line of two crumbs on the test land in 40 tries");
			}
			site[0] = d;
			lineKey[0] = com.forzacode.a1016_02.world.sc2.s32.CrumbLines.key(snap.seed(), snap.salt(), com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.placeId(d), 'A');
			SelfCreated3CrumbTests.flatToward(level, d.sign(), spawn, 640);
			Decided.put(d);
			int y = d.anchor().getY();
			if (Decided.atGeneration(d, Snapshot.current(), true) != Sites.State.DEFERRED || Decided.hour(d) != 2.5) {
				throw wrong("not deferred: " + Decided.state(d));
			}
			BoundingBox box = d.box();
			players.add(LiveWorld.spectator(helper, "a1016_far", box.maxX() + 900, y + 2, box.minZ() + 30));
			players.add(LiveWorld.spectator(helper, "a1016_near", box.maxX() + 250, y + 2, box.minZ() + 30));
			lookAfter[0] = nextLook(server);
		}).then(() -> {
			// The scheduler's look with the clock shut: nothing.
			if (server.getTickCount() <= lookAfter[0]) {
				return false;
			}
			if (Arrivals.LIVE.running() != null || !Arrivals.LIVE.last().equals("the clock is shut") || Decided.state(site[0]) != Sites.State.DEFERRED) {
				throw wrong("before the clock opened: " + Arrivals.LIVE.last() + ", " + Decided.state(site[0]));
			}
			world.hours(3.6);
			lookAfter[0] = nextLook(server);
			return true;
		}).then(() -> {
			// Its hour come, a player 250 from it (another 900 off): it waits.
			if (server.getTickCount() <= lookAfter[0]) {
				return false;
			}
			if (Arrivals.LIVE.running() != null || !Arrivals.LIVE.last().startsWith("none may arrive now") || Decided.state(site[0]) != Sites.State.DEFERRED) {
				throw wrong("with a player 250 off: " + Arrivals.LIVE.last() + ", " + Decided.state(site[0]));
			}
			BoundingBox box = site[0].box();
			LiveWorld.move(players.get(1), box.maxX() + 1200, box.minY() + 40, box.minZ() + 30);
			lookAfter[0] = nextLook(server);
			return true;
		}).then(() -> {
			if (server.getTickCount() <= lookAfter[0]) {
				return false;
			}
			ArrivalBuild b = Arrivals.LIVE.running();
			if (b == null || !b.site().chunk().equals(site[0].chunk()) || !b.site().kind().equals("s20")) {
				throw wrong("not chosen once nobody was near: " + Arrivals.LIVE.last());
			}
			build[0] = b;
			return true;
		}).then(() -> {
			ArrivalBuild b = build[0];
			worstTick[0] = Math.max(worstTick[0], Arrivals.LIVE.worstTickNanos());
			if (Arrivals.LIVE.running() == null) {
				return true;
			}
			// The time a playing server leaves its chunk system between two ticks (a test server's ticks run back to back).
			pump(level);
			if (b.writing() && !b.rushed() && players.get(1).getX() > site[0].box().maxX() + 1000) {
				// He comes back within 150 as it writes.
				BoundingBox box = site[0].box();
				LiveWorld.move(players.get(1), box.maxX() + 150, box.minY() + 40, box.minZ() + 30);
			}
			if (!WorldData.get(server).sc2().places().stream().noneMatch(k -> k.kind().equals("s20") && k.start().equals(site[0].start()))
					|| Decided.state(site[0]) != Sites.State.DEFERRED) {
				throw wrong("known before complete at " + b.step());
			}
			return false;
		}).once(() -> {
			Decided.Decision d = site[0];
			ArrivalBuild b = build[0];
			LiveWorld.move(players.get(1), d.box().maxX() + 2000, d.box().minY() + 40, d.box().minZ() + 30);
			var k = WorldData.get(server).sc2().places().stream().filter(x -> x.kind().equals("s20") && x.start().equals(d.start())).findFirst();
			if (Decided.state(d) != Sites.State.BUILT || k.isEmpty() || Arrivals.LIVE.arrivedCount() != arrivedBefore[0] + 1) {
				throw wrong("not known once complete: " + Arrivals.LIVE.last() + ", " + Decided.state(d));
			}
			known[0] = k.get().place();
			loadHeld(level, ArrivalBuild.chunksOf(d.box()));
			held.addAll(ArrivalBuild.chunksOf(d.box()));
			if (!attached(level, d, s20.value())) {
				throw wrong("its start or references are missing");
			}
			worstTick[0] = Math.max(worstTick[0], Arrivals.LIVE.worstTickNanos());
			System.out.println(String.format(Locale.ROOT, "[a1016] sc4a live: built over %d ticks, the worst %.2f ms CPU (completing tick included); %s",
					Arrivals.LIVE.lastBuildTicks(), worstTick[0] / 1e6, b.describe()));
			if (!b.rushed()) {
				throw wrong("not rushed with a player 150 off: " + b.describe());
			}
			if (worstTick[0] / 1e6 > CostBudget.of(50.0)) {
				throw wrong(String.format(Locale.ROOT, "a tick of the live arrival took %.2f ms (%s)", worstTick[0] / 1e6, CostBudget.note(50.0)));
			}
			// Its line: planned and fixed in the world when it arrived; its land loaded, the crumbs' retry lays it.
			var line = com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.fixed(lineKey[0]);
			if (line == null || line.spots().size() < 2) {
				Snapshot snap = Snapshot.current();
				throw wrong("no line fixed for it: " + lineKey[0] + "; planned " + com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.ofPlace(level, d, snap,
						com.forzacode.a1016_02.world.sc2.s32.S32.config(), Terrains.noise(level)) + "; laying " + com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.layingNow(server)
						+ "; spawn " + snap.spawn() + ", sign " + d.sign());
			}
			for (var spot : line.spots()) {
				for (ChunkPos c : TestChunks.around(new BoundingBox(spot.x() - 16, 0, spot.z() - 16, spot.x() + 16, 1, spot.z() + 16))) {
					if (!held.contains(c)) {
						held.add(c);
					}
				}
			}
			loadHeld(level, held);
		}).then(() -> {
			pump(level);
			var line = com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.fixed(lineKey[0]);
			com.forzacode.a1016_02.world.sc2.s32.CrumbData crumbs = com.forzacode.a1016_02.world.sc2.s32.CrumbData.get(server);
			for (var spot : line.spots()) {
				if (!crumbs.layDone(lineKey[0], spot.index())) {
					return false;
				}
			}
			int laid = 0;
			for (var cr : crumbs.line(lineKey[0]).values()) {
				laid += level.getBlockState(cr.at()).isAir() ? 0 : 1;
			}
			if (laid < 2) {
				throw wrong("its crumbs: " + laid + " standing of " + line.spots().size() + ": " + crumbs.line(lineKey[0]));
			}
			System.out.println("[a1016] sc4a live: its line " + lineKey[0] + ", " + laid + " crumbs of " + line.spots().size() + " standing");
			return true;
		});
		steps.run(helper);
	}

	/**
	 * How many crumbs the kit would plan for this place's line (as {@code CrumbIndex.ofPlace} plans it: stopped by the
	 * villages, the line's segments and every made decision round it), without keeping the plan.
	 */
	static int plannedSpots(ServerLevel level, Decided.Decision d, Snapshot snap, com.forzacode.a1016_02.world.sc2.s32.Sc32Config c,
			com.forzacode.a1016_02.world.gen.Terrain noise) {
		var from = new com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From(d.kind(), com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.placeId(d), d.sign().getX(),
				d.sign().getZ(), d.box(), d.start().seed(), null);
		List<com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box> others = new ArrayList<>(com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.villages(noise,
				level.getChunkSource().getGeneratorState(), from.x(), from.z(), c.lineMax + com.forzacode.a1016_02.world.sc2.s32.CrumbIndex.VILLAGE_REACH));
		for (var seg : com.forzacode.a1016_02.world.sc2.s19.LineFeature.segments(snap, level.getMinY(), level.getMaxY())) {
			others.add(com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box.of(seg.box()));
		}
		// Every made decision round it, as the index stops a line at them (the same regions decided as its own planning will).
		for (Decided.Decision o : Decided.aroundAll(level, from.x(), from.z(), c.lineMax + 112)) {
			if (o.made() && o.box() != null && !(o.kind().equals(d.kind()) && o.chunk().equals(d.chunk()))) {
				others.add(com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box.of(o.box()));
			}
		}
		int most = 0;
		for (var line : com.forzacode.a1016_02.world.sc2.s32.CrumbLines.plan(from, others, snap.spawn().getX(), snap.spawn().getZ(), c, snap.seed(), snap.salt(),
				com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.model(noise))) {
			most = Math.max(most, line.spots().size());
		}
		return most;
	}

	/** The tick after the live scheduler's next look ({@code Arrivals.CHECK_TICKS}, at 53 past). */
	private static long nextLook(MinecraftServer server) {
		long t = server.getTickCount();
		long next = t - Math.floorMod(t - 53, Arrivals.CHECK_TICKS) + Arrivals.CHECK_TICKS;
		return next + 1;
	}

	/** A large site of the spike's seed (found by {@link #findSitesWhenAsked}): a 20 at 192 in old growth birch forest. */
	static final ChunkPos LARGE_CHUNK = new ChunkPos(401, -53);
	static final Start LARGE_START = new Start(new BlockPos(6416, 87, -848), Direction.WEST, 12, -1152606847251198876L);
	static final BoundingBox LARGE_BOX = new BoundingBox(6318, 48, -946, 6513, 159, -751);
	/** The largest box a site may arrive in: an 18 (289 chunks, medium) of the spike's seed, in forest. */
	static final ChunkPos HOLLOW_CHUNK = new ChunkPos(-224, 78);
	static final Start HOLLOW_START = new Start(new BlockPos(-3576, 68, 1256), Direction.EAST, 14013789, -951471139546615692L);
	static final BoundingBox HOLLOW_BOX = new BoundingBox(-3704, 48, 1128, -3449, 161, 1383);

	/**
	 * A large site (a 20 at 192, 196 chunks) arrives into real land on its own pace: built, attached, known; no tick of it
	 * over 25 ms of server-thread CPU (machine-scaled); the trees its box cut taken away as worldgen leaves none (no tree
	 * top without its trunk round the box, no leaf without a log within 6). Its land is generated by the build itself.
	 */
	@GameTest(environment = ENV, maxTicks = 20_000)
	public void aLargeSiteArrivesAtItsOwnPace(GameTestHelper helper) {
		realLand(helper, "sc4r_l", "s20", LARGE_CHUNK, LARGE_START, LARGE_BOX, SizeClass.LARGE, false);
	}

	/**
	 * The rush on the largest box a site may arrive in (an 18, 289 chunks): a player comes within 192 as its first chunk
	 * is written; the rest is written over several ticks at the rush's budget, none of them over 50 ms of server-thread CPU
	 * (machine-scaled), and the place is finished, attached and known. And (FIX-R4-III, the review's item 9) the vanilla
	 * check on it, every chunk of the box referring to three starts (the test levels make none: references put in as it
	 * surveys): a swamp hut on a chunk next to the box (read where it is loaded), one far off (its chunk read off the
	 * server thread, once), a mineshaft (never read: mineshafts do not count): under 5 ms of server-thread CPU
	 * (machine-scaled), the site not refused.
	 */
	@GameTest(environment = ENV, maxTicks = 20_000)
	public void theRushOnTheLargestBoxStaysUnderFiftyMs(GameTestHelper helper) {
		realLand(helper, "sc4r_r", "s18", HOLLOW_CHUNK, HOLLOW_START, HOLLOW_BOX, SizeClass.MEDIUM, true);
	}

	/** One real-land site built by a scheduler of the test's own in a level of its own, rushed at its first chunk or not. */
	private static void realLand(GameTestHelper helper, String levelName, String kind, ChunkPos chunk, Start untied, BoundingBox expected, SizeClass size,
			boolean rush) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerLevel a = realLevel(server, levelName, SelfCreated2HeightsTests.REAL_SEED);
		Holder<Structure> holder = Sc2RealNoise.structures(helper.getLevel()).get(kind);
		Sc2Structure sc2 = (Sc2Structure) holder.value();
		Start start = Sc2Kind.resolved(kind, untied);
		Shape shape = Sc2Kind.get(kind).shape(start, Terrains.noise(a));
		helper.assertTrue(shape.box().equals(expected) && shape.sizeClass() == size, "the site moved: " + shape.box() + " " + shape.sizeClass());
		Snapshot ruled = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, SelfCreated2HeightsTests.REAL_SEED, 7L, Map.of(), true, 0.0, C);
		Decided.Decision site = Sc2Structure.made(kind, chunk, start, shape, Terrains.noise(a).ground(start.origin().getX(), start.origin().getZ()), ruled);
		TestEnv env = new TestEnv(a);
		env.sites.add(site);
		Arrivals arrivals = new Arrivals(env);
		List<Long> tickCpu = new ArrayList<>();
		List<Long> rushCpu = new ArrayList<>();
		Map<ArrivalBuild.Step, Long> worst = new HashMap<>();
		ArrivalBuild[] last = {null};
		int[] ticks = {0};
		List<ChunkPos> around = TestChunks.around(expected.inflatedBy(Trees.RING));
		boolean[] held = {false};
		boolean[] referred = {false};
		Steps steps = new Steps(() -> {
			stop(arrivals);
			if (held[0]) {
				releaseHeld(a, around);
			}
			Decided.forget(kind, chunk);
			dropLevel(server, levelName);
		});
		steps.once(() -> {
			Decided.put(site);
			if (Decided.atGeneration(site, ruled, true) != Sites.State.DEFERRED) {
				throw wrong("not deferred");
			}
			String did = arrivals.check(server);
			if (arrivals.running() == null) {
				throw wrong("not begun: " + did);
			}
		}).then(() -> {
			ArrivalBuild build = arrivals.running();
			if (build == null) {
				return true;
			}
			ArrivalBuild.Step at = build.step();
			boolean rushing = build.rushed() && at == ArrivalBuild.Step.WRITING;
			pump(a);
			long t0 = CpuClock.nanos();
			arrivals.tick(server);
			long cpu = CpuClock.nanos() - t0;
			tickCpu.add(cpu);
			worst.merge(at, cpu, Math::max);
			if (rushing) {
				rushCpu.add(cpu);
			}
			last[0] = build;
			ticks[0]++;
			if (rush && !referred[0] && build.step() == ArrivalBuild.Step.SURVEY) {
				referred[0] = true;
				referVanilla(a, expected);
			}
			if (rush && env.viewers.isEmpty() && build.written().cardinality() >= 1) {
				// A player comes within 192 as its first chunk is written.
				env.viewers.add(new ArrivalRules.Viewer(expected.maxX() + 120, expected.minZ() + 40, 160));
			}
			if (arrivals.running() != null && (!env.places.places().isEmpty() || Decided.state(site) != Sites.State.DEFERRED)) {
				throw wrong("known before complete at " + build.step());
			}
			return arrivals.running() == null;
		}).once(() -> {
			if (Decided.state(site) != Sites.State.BUILT || env.places.places().size() != 1) {
				throw wrong("not known once complete: " + arrivals.last());
			}
			loadHeld(a, around);
			held[0] = true;
			if (!attached(a, site, sc2)) {
				throw wrong("its start or references are missing");
			}
			ArrivalBuild build = last[0];
			// Round the box nothing the trees pass would take: no top without its trunk, no leaf without a log within 6.
			Trees.Cut left = cutLeft(a, expected);
			long max = tickCpu.stream().mapToLong(Long::longValue).max().orElse(0);
			long rushMax = rushCpu.stream().mapToLong(Long::longValue).max().orElse(0);
			String line = String.format(Locale.ROOT, "[a1016] sc4a %s %s (%d chunks): %d ticks, the worst %.2f ms CPU (by step %s)%s; trees taken: tops %d, leaves %d; "
					+ "left after: tops %d, leaves %d; %s", kind, size, build.boxChunks().size(), ticks[0], max / 1e6, fmt(worst),
					rush ? String.format(Locale.ROOT, "; rushed over %d ticks, the worst %.2f ms CPU (the rush's own %.2f), budget %s", rushCpu.size(), rushMax / 1e6,
							build.rushWorstNanos() / 1e6, CostBudget.note(50.0)) : "", build.treeLogsTaken(), build.leavesTaken(), left.logs().length,
					left.leaves().length, build.describe());
			System.out.println(line);
			if (left.logs().length > 0 || left.leaves().length > 0) {
				throw wrong("cut trees left round the box: tops " + left.logs().length + ", leaves " + left.leaves().length);
			}
			if (rush) {
				System.out.println(String.format(Locale.ROOT, "[a1016] sc4a the vanilla check on %d chunks: %.3f ms CPU, %d start chunks read off the thread (budget %s)",
						build.boxChunks().size(), build.vanillaNanos() / 1e6, build.vanillaFetched(), CostBudget.note(5.0)));
				if (!referred[0] || build.vanillaFetched() != 1 || build.vanillaNanos() / 1e6 > CostBudget.of(5.0)) {
					throw wrong(String.format(Locale.ROOT, "the vanilla check: references put in %s, %d start chunks read off the thread (1), %.3f ms CPU (%s)",
							referred[0], build.vanillaFetched(), build.vanillaNanos() / 1e6, CostBudget.note(5.0)));
				}
				if (!build.rushed() || rushCpu.size() < 2) {
					throw wrong("not rushed over several ticks: " + build.describe());
				}
				if (rushMax / 1e6 > CostBudget.of(50.0)) {
					throw wrong(String.format(Locale.ROOT, "a rushed tick took %.2f ms of server-thread CPU (%s)", rushMax / 1e6, CostBudget.note(50.0)));
				}
			} else if (max / 1e6 > CostBudget.of(25.0)) {
				throw wrong(String.format(Locale.ROOT, "a tick of the large arrival took %.2f ms of server-thread CPU (%s)", max / 1e6, CostBudget.note(25.0)));
			}
		});
		steps.run(helper);
	}

	/**
	 * Every chunk of the box (loaded) made to refer to three vanilla starts, as worldgen leaves land with structures near: a
	 * swamp hut made by vanilla's own structure on the chunk north-west of the box (its piece outside the box), one on a chunk
	 * 12 chunks off (never generated: no start there), a mineshaft on a chunk inside the box (no start either).
	 */
	static void referVanilla(ServerLevel level, BoundingBox box) {
		var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Holder<Structure> hut = structures.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.SWAMP_HUT);
		Holder<Structure> mineshaft = structures.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.MINESHAFT);
		ChunkPos near = new ChunkPos((box.minX() >> 4) - 1, (box.minZ() >> 4) - 1);
		ChunkPos far = new ChunkPos((box.maxX() >> 4) + 12, (box.maxZ() >> 4) + 12);
		ChunkPos shaft = new ChunkPos((box.minX() >> 4) + 3, (box.minZ() >> 4) + 3);
		LevelChunk nearChunk = level.getChunkSource().getChunkNow(near.x(), near.z());
		if (nearChunk == null) {
			throw wrong("the chunk next to the box is not loaded as it surveys");
		}
		var generator = level.getChunkSource().getGenerator();
		var randomState = level.getChunkSource().randomState();
		StructureStart made = hut.value().generate(hut, level.dimension(), level.registryAccess(), generator, generator.getBiomeSource(),
				randomState.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.builder().enableCaches().build()), randomState,
				level.getServer().getStructureTemplateManager(), level.getSeed(), near, 0, level, b -> true);
		if (!made.isValid() || made.getBoundingBox().intersects(box)) {
			throw wrong("no swamp hut next to the box: " + made.getBoundingBox());
		}
		nearChunk.setStartForStructure(hut.value(), made);
		for (ChunkPos c : ArrivalBuild.chunksOf(box)) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(c.x(), c.z());
			if (chunk == null) {
				throw wrong("a chunk of the box not loaded as it surveys");
			}
			chunk.addReferenceForStructure(hut.value(), near.pack());
			chunk.addReferenceForStructure(hut.value(), far.pack());
			chunk.addReferenceForStructure(mineshaft.value(), shaft.pack());
		}
	}

	/** What {@link Trees} would still take round a built box (read from the level now): nothing once the pass has run. */
	static Trees.Cut cutLeft(ServerLevel level, BoundingBox box) {
		BoundingBox area = new BoundingBox(box.minX() - Trees.RING, box.minY(), box.minZ() - Trees.RING, box.maxX() + Trees.RING,
				Math.min(level.getMaxY(), box.maxY() + Trees.ABOVE), box.maxZ() + Trees.RING);
		BoundingBox read = area.inflatedBy(Trees.KEEP);
		it.unimi.dsi.fastutil.longs.LongArrayList logs = new it.unimi.dsi.fastutil.longs.LongArrayList();
		it.unimi.dsi.fastutil.longs.LongArrayList leaves = new it.unimi.dsi.fastutil.longs.LongArrayList();
		it.unimi.dsi.fastutil.longs.LongOpenHashSet grounded = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = read.minX(); x <= read.maxX(); x++) {
			for (int z = read.minZ(); z <= read.maxZ(); z++) {
				for (int y = Math.max(level.getMinY(), read.minY()); y <= Math.min(level.getMaxY() - 1, read.maxY()); y++) {
					BlockState s = level.getBlockState(p.set(x, y, z));
					if (s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock && !s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)) {
						leaves.add(p.asLong());
					} else if (net.minecraft.world.level.block.LeavesBlock.getOptionalDistanceAt(s).orElse(-1) == 0) {
						logs.add(p.asLong());
						BlockState under = level.getBlockState(p.set(x, y - 1, z));
						if (!under.isAir() && net.minecraft.world.level.block.LeavesBlock.getOptionalDistanceAt(under).orElse(-1) != 0
								&& !(under.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) && !under.canBeReplaced()) {
							grounded.add(BlockPos.asLong(x, y, z));
						}
					}
				}
			}
		}
		return Trees.plan(logs.toLongArray(), leaves.toLongArray(), grounded::contains, box, area, read);
	}

	/**
	 * What {@code /locate structure} finds for a random spread kind from {@code from}: vanilla's own search
	 * ({@code ChunkGenerator.findNearestMapStructure}: ring by ring out to 100, each candidate chunk asked through the level's
	 * structure check, then its start read), called past its first gate, the server's "generate structures" option (off on
	 * a game test server, on in a world that has structures). Null if nothing is found.
	 */
	@SuppressWarnings("unchecked")
	static com.mojang.datafixers.util.@Nullable Pair<BlockPos, Holder<Structure>> locate(ServerLevel level, Holder<Structure> structure, BlockPos from) {
		var state = level.getChunkSource().getGeneratorState();
		try {
			java.lang.reflect.Method m = net.minecraft.world.level.chunk.ChunkGenerator.class.getDeclaredMethod("getNearestGeneratedStructure", java.util.Set.class,
					net.minecraft.world.level.LevelReader.class, StructureManager.class, int.class, int.class, int.class, boolean.class, long.class,
					net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement.class);
			m.setAccessible(true);
			int sx = net.minecraft.core.SectionPos.blockToSectionCoord(from.getX());
			int sz = net.minecraft.core.SectionPos.blockToSectionCoord(from.getZ());
			for (int r = 0; r <= 100; r++) {
				for (StructurePlacement p : state.getPlacementsForStructure(structure)) {
					if (p instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread) {
						Object found = m.invoke(null, java.util.Set.of(structure), level, level.structureManager(), sx, sz, r, false, state.getLevelSeed(), spread);
						if (found != null) {
							return (com.mojang.datafixers.util.Pair<BlockPos, Holder<Structure>>) found;
						}
					}
				}
			}
			return null;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** How many animals are put in a site's way before it is written. */
	static final int ANIMALS = 4;

	/**
	 * {@value #ANIMALS} rabbits on the land of the box where its walls and floor go (wild: discarded), and a named sheep 24
	 * east of it (someone's: within 8 of the box it would keep the site waiting, FIX-R4-III; here it is past that, untouched).
	 */
	static void animals(ServerLevel level, BoundingBox box, List<Entity> named) {
		java.util.Random r = new java.util.Random(34L);
		for (int i = 0; i <= ANIMALS; i++) {
			int x = i < ANIMALS ? box.minX() + 2 + r.nextInt(box.getXSpan() - 4) : box.maxX() + 24;
			int z = box.minZ() + 2 + r.nextInt(box.getZSpan() - 4);
			int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			Mob mob = i < ANIMALS ? net.minecraft.world.entity.EntityTypes.RABBIT.create(level, net.minecraft.world.entity.EntitySpawnReason.NATURAL)
					: net.minecraft.world.entity.EntityTypes.SHEEP.create(level, net.minecraft.world.entity.EntitySpawnReason.NATURAL);
			if (mob == null) {
				throw wrong("no animal made");
			}
			mob.snapTo(x + 0.5, y, z + 0.5, 0, 0);
			if (i == ANIMALS) {
				mob.setCustomName(Component.literal("Wool"));
				named.add(mob);
			}
			level.addFreshEntity(mob);
		}
	}

	static boolean insideABlock(ServerLevel level, Entity e) {
		BlockPos at = e.blockPosition();
		return !level.getBlockState(at).getCollisionShape(level, at).isEmpty() || e instanceof LivingEntity l && l.isInWall();
	}

	static String fmt(Map<ArrivalBuild.Step, Long> worst) {
		StringBuilder out = new StringBuilder();
		worst.forEach((step, nanos) -> out.append(step).append(' ').append(String.format(Locale.ROOT, "%.2f", nanos / 1e6)).append(", "));
		return out.toString();
	}

	/**
	 * Two copies of the same land, block for block over the box and 8 round it (8 below, 16 above): cells that differ per
	 * 1 000, inside the box and in the ring; the snow layers in each.
	 */
	record Compare(double inside, double ring, double ringLand, int snowA, int snowB, String top) {
		@Override
		public String toString() {
			return String.format(Locale.ROOT, "live against worldgen's: differ inside %.2f, in the ring %.2f (%.2f but trees, plants and snow) per 1000; "
					+ "snow layers %d / %d; %s", inside, ring, ringLand, snowA, snowB, top);
		}
	}

	/**
	 * True if two blocks differ only as the land's growth does between two copies decorated in another order (R4-X's noise
	 * floor): trees, plants, snow layers and the snowy flag under them, or air where one of those stands.
	 */
	static boolean growth(BlockState s, BlockState t) {
		if (s.getBlock() == t.getBlock()) {
			return s.hasProperty(BlockStateProperties.SNOWY) || s.is(BlockTags.LEAVES);
		}
		return grows(s) && grows(t);
	}

	static boolean grows(BlockState s) {
		return s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.SNOW) || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(BlockTags.FLOWERS)
				|| s.is(BlockTags.SAPLINGS);
	}

	static Compare compare(ServerLevel x, ServerLevel y, BoundingBox box) {
		BoundingBox region = new BoundingBox(box.minX() - 8, Math.max(x.getMinY(), box.minY() - 8), box.minZ() - 8, box.maxX() + 8,
				Math.min(x.getMaxY(), box.maxY() + 16), box.maxZ() + 8);
		long in = 0;
		long ring = 0;
		long ringLand = 0;
		long inN = 0;
		long ringN = 0;
		int snowA = 0;
		int snowB = 0;
		Map<String, Integer> pairs = new HashMap<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int bx = region.minX(); bx <= region.maxX(); bx++) {
			for (int bz = region.minZ(); bz <= region.maxZ(); bz++) {
				for (int by = region.minY(); by <= region.maxY(); by++) {
					pos.set(bx, by, bz);
					BlockState s = x.getBlockState(pos);
					BlockState t = y.getBlockState(pos);
					snowA += s.is(Blocks.SNOW) ? 1 : 0;
					snowB += t.is(Blocks.SNOW) ? 1 : 0;
					boolean inside = box.isInside(pos);
					if (inside) {
						inN++;
					} else {
						ringN++;
					}
					if (s != t) {
						if (inside) {
							in++;
						} else {
							ring++;
							ringLand += growth(s, t) ? 0 : 1;
						}
						String k = (inside ? "in " : "ring ") + s.getBlock().getDescriptionId().replace("block.minecraft.", "") + ">"
								+ t.getBlock().getDescriptionId().replace("block.minecraft.", "");
						pairs.merge(k, 1, Integer::sum);
					}
				}
			}
		}
		List<Map.Entry<String, Integer>> top = new ArrayList<>(pairs.entrySet());
		top.sort((p, q) -> q.getValue() - p.getValue());
		return new Compare(1000.0 * in / Math.max(1, inN), 1000.0 * ring / Math.max(1, ringN), 1000.0 * ringLand / Math.max(1, ringN), snowA, snowB,
				top.subList(0, Math.min(6, top.size())).toString());
	}

	/**
	 * Dev, when asked ({@code -Pask.sc4f3record=<file>}, an absolute path): F3's recorded sites, every site R4-0's rules
	 * decide within 3 800 of the spawn of the 20 default worlds {@code SelfCreated4FindTests} reads (their class, box,
	 * start chunk and hash), written to {@code <file>}: the unit layer's
	 * {@code src/test/resources/com/forzacode/a1016_02/world/sc4f3_sites.txt}. Record it again when the sites change (the
	 * spacing rule, the sets, the classes' distances); the hours' table needs no new record. Sites on 2 threads (the owner's
	 * machine runs hot): about a minute a world.
	 */
	@GameTest(environment = ENV, maxTicks = 200)
	public void theF3SitesRecordedWhenAsked(GameTestHelper helper) throws Exception {
		String file = System.getProperty("a1016_02.sc4f3record", "");
		if (file.isEmpty()) {
			helper.succeed();
			return;
		}
		ServerLevel level = helper.getLevel();
		Map<String, Holder<Structure>> structures = Sc2RealNoise.structures(level);
		SelfCreated4FindTests.Era r4 = SelfCreated4FindTests.r4(level, structures);
		java.util.Random seeds = new java.util.Random(0x5C3F1DL);
		int worlds = Integer.getInteger("a1016_02.sc4f3worlds", 20);
		StringBuilder out = new StringBuilder(ArrivalModel.header());
		java.util.concurrent.ForkJoinPool pool = new java.util.concurrent.ForkJoinPool(2);
		Snapshot keep = Snapshot.current();
		try {
			for (int i = 0; i < worlds; i++) {
				long seed = seeds.nextLong();
				Sc2RealNoise.World world = Sc2RealNoise.of(level, "normal", Sc2RealNoise.PRESETS.get("normal"), seed, -64, 384);
				ChunkPos origin = world.generator().getOrigin(world.random());
				BlockPos spawn = new BlockPos(origin.getMinBlockX() + 8, 64, origin.getMinBlockZ() + 8);
				Snapshot snapshot = new Snapshot(true, Stage.TRACES, spawn, seed, 7L, r4.configs(), true, 0.0, r4.sites());
				long t = System.nanoTime();
				List<SelfCreated4FindTests.Site> sites = pool.submit(() -> SelfCreated4FindTests.sites(world, structures, r4, snapshot, new ConcurrentHashMap<>())).get();
				List<ArrivalModel.Site> recorded = new ArrayList<>();
				for (SelfCreated4FindTests.Site s : sites) {
					if (s.size() != null) {
						recorded.add(new ArrivalModel.Site(s.kind(), s.chunk(), s.box(), s.size(),
								ArrivalModel.hashOf(r4.sites(), s.size(), s.arrival(), Sites.distance(s.box(), spawn.getX(), spawn.getZ()))));
					}
				}
				out.append(ArrivalModel.line(new ArrivalModel.World(seed, spawn.getX(), spawn.getZ(), recorded)));
				System.out.println(String.format(Locale.ROOT, "[a1016] sc4f3 world %d of %d: %d sites in %.0f s", i + 1, worlds, recorded.size(),
						(System.nanoTime() - t) / 1e9));
			}
		} finally {
			Snapshot.install(keep);
			pool.shutdown();
		}
		java.nio.file.Files.writeString(java.nio.file.Path.of(file), out.toString(), java.nio.charset.StandardCharsets.UTF_8);
		helper.succeed();
	}

	/**
	 * F3 as written, when asked ({@code -Pask.sc4f3=<file>}: the recorded sites,
	 * {@code src/test/resources/com/forzacode/a1016_02/world/sc4f3_sites.txt}, an absolute path; {@code -Pask.sc4f3runs=<n>}
	 * runs a world, 100 by default): the explorer model under this build's {@code sc34}, worldgen alone beside it; fails on
	 * any target missed (R4-1 left two: by hour 6, and the median at hour 30). The always-run part is
	 * {@code SelfCreated4ArrivalTestsUnit.f3TheExplorerMeetsAPlaceByTheHour}.
	 */
	@GameTest(maxTicks = 200)
	public void theF3TargetsWhenAsked(GameTestHelper helper) throws Exception {
		String file = System.getProperty("a1016_02.sc4f3", "");
		if (file.isEmpty() || file.equals("true")) {
			helper.succeed();
			return;
		}
		List<ArrivalModel.World> worlds;
		try (java.io.InputStream in = java.nio.file.Files.newInputStream(java.nio.file.Path.of(file))) {
			worlds = ArrivalModel.read(in);
		}
		int runs = Integer.getInteger("a1016_02.sc4f3runs", 100);
		ArrivalModel.F3 before = ArrivalModel.f3(new Sc34Config(), worlds, runs, 30, false);
		ArrivalModel.F3 after = ArrivalModel.f3(new Sc34Config(), worlds, runs, 30, true);
		System.out.println("[a1016] sc4f3 worldgen alone: " + before);
		System.out.println("[a1016] sc4f3 with the arrivals: " + after);
		List<String> missed = ArrivalModel.targets(after);
		helper.assertTrue(missed.isEmpty(), "F3 missed: " + missed);
		helper.succeed();
	}

	/**
	 * When asked ({@code -Pask=sc4arrivalsite}): the sites of 20, 18 and 16 of the real seed near the centres, their sizes,
	 * classes, boxes and biomes (how the cold one, the large one and the 18 of the real-land tests were found).
	 */
	@GameTest(environment = ENV, maxTicks = 200)
	public void findSitesWhenAsked(GameTestHelper helper) {
		if (!Boolean.getBoolean("a1016_02.sc4arrivalsite")) {
			helper.succeed();
			return;
		}
		ServerLevel flat = helper.getLevel();
		Sc2RealNoise.World world = Sc2RealNoise.normal(flat, SelfCreated2HeightsTests.REAL_SEED);
		Snapshot snapshot = Sc2RealNoise.snapshot(SelfCreated2HeightsTests.REAL_SEED);
		for (String id : List.of("s20", "s18", "s16")) {
			Holder<Structure> holder = Sc2RealNoise.structures(flat).get(id);
			StructurePlacement placement = Sc2RealNoise.placement(flat, holder);
			for (int[] c : SelfCreated2HeightsTests.CENTRES) {
				for (ChunkPos chunk : Sc2RealNoise.candidates(world, placement, c[0], c[1], 2400, 40)) {
					Sc2Structure.Sited sited = SelfCreated2HeightsTests.sited(world, holder, Sc2Kind.get(id), chunk, snapshot);
					if (!sited.made() || !Sc2Structure.withinReach(sited.shape().box(), chunk)) {
						continue;
					}
					Start s = sited.start();
					BlockPos o = s.origin();
					String biome = world.terrain().biome(o.getX(), o.getY(), o.getZ()).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
					BoundingBox b = sited.shape().box();
					System.out.println(String.format(Locale.ROOT, "[a1016] sc4a site %s class %s chunks %d chunk %d %d origin %d %d %d facing %s variant %d seed %dL version %d "
							+ "biome %s box %d %d %d %d %d %d", id, sited.shape().sizeClass(), ArrivalBuild.chunksOf(b).size(), chunk.x(), chunk.z(), o.getX(), o.getY(),
							o.getZ(), s.facing(), s.variant(), s.seed(), s.version(), biome, b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()));
				}
			}
		}
		helper.succeed();
	}
}
