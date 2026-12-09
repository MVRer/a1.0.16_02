package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.Gallery;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.ScLog;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.TraceService;
import com.forzacode.a1016_02.world.Bases;
import com.forzacode.a1016_02.world.WorldData;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Structure;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Shape;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s32.CrumbFeature;
import com.forzacode.a1016_02.world.sc2.s32.CrumbIndex;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLaying;
import com.forzacode.a1016_02.world.sc2.s32.S32;
import com.forzacode.a1016_02.world.sc2.s32.Sc32Config;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

import org.jspecify.annotations.Nullable;

/**
 * The arrivals (docs/SELF_CREATED_2_R4.md, D-125, D-130, "Arrivals (R4-1)"): places whose start chunk generated before
 * their hour are built later, out of everyone's view, into the land as it is, so the player finds one where there was
 * nothing. Every {@value #CHECK_TICKS} ticks on the server thread: the participants' trail is extended; then, unless the
 * layer sleeps ({@code Remains.awake}: the switch, the story's gates, under Traces), the clock is shut or it is Ending D's
 * last minute, the next deferred site is chosen by {@link ArrivalRules#choose} (the ration, near a travelled path first,
 * the advance, the forced first) among those buildable now, and built by an {@link ArrivalBuild} driven every tick. A
 * site that may never arrive (huge; a player's blocks in its box or near it; inhabited land, found while loading) is
 * refused for good ({@code Decided.refuseForGood}). Once built the place is made known exactly as worldgen's would be
 * ({@code Sc2Data.add}, {@code Decided.markBuilt}), {@link ArrivalEvents#ARRIVED} fires, and its crumb line is laid
 * ({@code CrumbLaying.lay}; its retries are the crumbs' own). A build whose first chunk is written is always finished,
 * after a restart too, first of all, whatever happens meanwhile (the layer switched off, the ending begun, a step that
 * fails: FIX-R4-III); one not begun is dropped when the rules no longer hold, or released and its site tried again later
 * when it must wait for what stands there or fails ({@value #WAIT_TICKS} ticks; a site that fails {@value #MAX_FAILURES}
 * times before its first chunk, counted by site and saved, is refused for good).
 * <p>
 * Who counts as present (FIX-R4-III, the review's item 2): every player in the overworld where he stands, and every other
 * player who was ever seen there (offline, or in another dimension) where he was last seen ({@link ArrivalData#lastSeen},
 * sampled every {@value #SEEN_TICKS} ticks): he comes back there.
 */
public final class Arrivals {
	/** How often the scheduler looks (ticks). */
	public static final int CHECK_TICKS = 200;
	/** Why a build was forced (the dev command's). */
	static final String FORCED = "FORCED";
	/** How often a build not begun checks that it still may (ticks). */
	static final int RECHECK_TICKS = 20;
	/** A site whose build fails this often before its first chunk is refused for good (counted by site, saved). */
	static final int MAX_FAILURES = 3;
	/** A site released to wait (what stands there) or after a failure is not chosen again for this long (ticks). */
	static final int WAIT_TICKS = 6000;
	/** How often where each player is in the overworld is noted (ticks). */
	static final int SEEN_TICKS = 20;
	/**
	 * The inhabited time over which a chunk takes no crumb of an arrival's line (ticks): R4-1's bound, which it passed from
	 * the arrivals' own ({@code s}); kept when the review's item 12 raised that one to 36 000 for the box alone.
	 */
	public static final long CRUMB_INHABITED_MAX = 6_000L;

	/** What the scheduler reads and where it writes, the live world's or a test's own. */
	public interface Env {
		/** The level arrivals build in (the overworld). */
		ServerLevel level(MinecraftServer server);

		/** The numbers in use (null: none yet). */
		@Nullable Snapshot snapshot();

		/** Why nothing may arrive now (asleep, switched off, the last minute), or null. */
		@Nullable String gate(MinecraftServer server);

		double hours(MinecraftServer server);

		ArrivalData data(MinecraftServer server);

		/** Where places become known. */
		Sc2Data places(MinecraftServer server);

		/** Every deferred site. */
		List<Decided.Decision> deferred();

		/**
		 * Every player an arrival counts: where he stands and how far he sees, online in the overworld or (FIX-R4-III) where
		 * he was last seen there.
		 */
		List<ArrivalRules.Presence> present(ServerLevel level);

		/** Notes where each player in the overworld stands now (the live world: {@link ArrivalData#seen}). */
		default void sample(MinecraftServer server) {
		}

		/** Where the participants stand (the trail), by player. */
		Map<UUID, BlockPos> walkers(ServerLevel level);

		/** Every base in the level. */
		List<BlockPos> bases(ServerLevel level);

		/** True if a player placed or dug a block in this box. */
		boolean playerBlocks(ServerLevel level, BoundingBox area);

		/** After a place arrived: its crumb line (live: {@code CrumbLaying.lay}). */
		void arrived(ServerLevel level, Decided.Decision site, Remains.Place place);
	}

	/** The live world's. */
	public static final Env LIVE_ENV = new Env() {
		@Override
		public ServerLevel level(MinecraftServer server) {
			return server.overworld();
		}

		@Override
		public @Nullable Snapshot snapshot() {
			return Snapshot.current();
		}

		@Override
		public @Nullable String gate(MinecraftServer server) {
			String asleep = Services.remains().asleep(server);
			if (asleep != null) {
				return asleep;
			}
			return HerobrineState.get(server).hasFlag(TraceService.LAST_MINUTE_FLAG) ? "the last minute" : null;
		}

		@Override
		public double hours(MinecraftServer server) {
			return Sites.hours(server);
		}

		@Override
		public ArrivalData data(MinecraftServer server) {
			return ArrivalData.get(server);
		}

		@Override
		public Sc2Data places(MinecraftServer server) {
			return WorldData.get(server).sc2();
		}

		@Override
		public List<Decided.Decision> deferred() {
			return Decided.deferred();
		}

		@Override
		public List<ArrivalRules.Presence> present(ServerLevel level) {
			MinecraftServer server = level.getServer();
			int view = server.getPlayerList().getViewDistance() * 16;
			List<ArrivalRules.Presence> out = new ArrayList<>();
			java.util.Set<UUID> here = new java.util.HashSet<>();
			for (ServerPlayer p : level.players()) {
				out.add(new ArrivalRules.Presence(p.getBlockX(), p.getBlockY(), p.getBlockZ(), view, true, p.getUUID()));
				here.add(p.getUUID());
			}
			// The review's item 2: a known player offline, and a participant in another dimension, where last seen here.
			HerobrineState state = HerobrineState.get(server);
			java.util.Set<UUID> participants = new java.util.HashSet<>();
			for (ServerPlayer p : Services.watch().participants(server)) {
				participants.add(p.getUUID());
			}
			ArrivalData.get(server).lastSeen().forEach((uuid, at) -> {
				if (here.contains(uuid)) {
					return;
				}
				boolean online = server.getPlayerList().getPlayer(uuid) != null;
				if (online ? participants.contains(uuid) : state.player(uuid).isPresent()) {
					out.add(new ArrivalRules.Presence(at.getX(), at.getY(), at.getZ(), view, false, uuid));
				}
			});
			return out;
		}

		@Override
		public void sample(MinecraftServer server) {
			ServerLevel overworld = server.overworld();
			if (overworld == null || overworld.players().isEmpty()) {
				return;
			}
			ArrivalData data = ArrivalData.get(server);
			for (ServerPlayer p : overworld.players()) {
				data.seen(p.getUUID(), p.blockPosition());
			}
		}

		@Override
		public Map<UUID, BlockPos> walkers(ServerLevel level) {
			Map<UUID, BlockPos> out = new HashMap<>();
			for (ServerPlayer p : Services.watch().participants(level.getServer())) {
				if (p.level() == level) {
					out.put(p.getUUID(), p.blockPosition());
				}
			}
			return out;
		}

		@Override
		public List<BlockPos> bases(ServerLevel level) {
			return Bases.live(level.getServer()).all(level.dimension());
		}

		@Override
		public boolean playerBlocks(ServerLevel level, BoundingBox area) {
			return Services.watch().touchedIn(level, area);
		}

		@Override
		public void arrived(ServerLevel level, Decided.Decision site, Remains.Place place) {
			CrumbLaying.Progress p = CrumbLaying.lay(level, site, CRUMB_INHABITED_MAX);
			A1016_02.LOGGER.debug("[a1016] s2: s34 crumbs {}", p);
		}
	};

	public static final Arrivals LIVE = new Arrivals(LIVE_ENV);
	/** The sites being built now, by any scheduler (the live one and a test's): never chosen twice. */
	private static final java.util.Set<String> BUILDING = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private final Env env;
	private @Nullable ArrivalBuild running;
	private ArrivalData.@Nullable Build saved;
	private int sinceRecheck;
	/** Sites released to wait, by key: the server tick before which none is chosen again. */
	private final Map<String, Integer> waits = new HashMap<>();
	/** Sites whose land passed the vanilla-structure check (it runs once a site: the starts in its land never change). */
	private final java.util.Set<String> vanillaClear = new java.util.HashSet<>();
	/** The build under way was forced (the dev command): the layer's gates are not asked again before it writes. */
	private boolean forced;
	private long tickStart;
	private long lastTickNanos;
	private final Map<UUID, BlockPos> lastSeen = new HashMap<>();
	private final Map<Object, Holder<Structure>> structures = new HashMap<>();
	private String last = "nothing yet";
	private int arrivedCount;
	/** The most server-thread CPU one tick of the last build took (its completing tick included), and its ticks. */
	private long worstTickNanos;
	private int lastBuildTicks;

	public Arrivals(Env env) {
		this.env = env;
	}

	/** Called once from {@code WorldSc2.init}: the tick, the lifecycle and (in development) the command. */
	public static void init() {
		ServerTickEvents.START_SERVER_TICK.register(server -> LIVE.tickStart = System.nanoTime());
		ServerTickEvents.END_SERVER_TICK.register(LIVE::tick);
		// The build's tickets come off while the levels still stand; what it wrote and how far it got are saved with the world.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> LIVE.stop());
		// A player whose saved position a build was written over is put just outside its box (FIX-R4-IV).
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> LIVE.joined(server, handler.player));
		if (Gallery.active()) {
			ArrivalCommands.register();
		}
	}

	/** One server tick (the end of it): the build under way, and every {@value #CHECK_TICKS} ticks the scheduler. */
	public void tick(MinecraftServer server) {
		try {
			if (server.getTickCount() % SEEN_TICKS == 0) {
				env.sample(server);
			}
			if (running != null) {
				long t0 = ArrivalBuild.cpu();
				drive(server, lastTickNanos);
				long spent = ArrivalBuild.cpu() - t0;
				worstTickNanos = Math.max(worstTickNanos, spent);
				lastBuildTicks++;
			} else if (server.getTickCount() % CHECK_TICKS == 53) {
				check(server);
			}
		} catch (RuntimeException e) {
			ScLog.warn("[a1016] s2: s34 failed now", e);
		} finally {
			if (tickStart != 0) {
				lastTickNanos = System.nanoTime() - tickStart;
			}
		}
	}

	/** Server stop: the build's tickets off, nothing in memory (what is saved is finished after the restart). */
	public void stop() {
		drop();
		saved = null;
		waits.clear();
		vanillaClear.clear();
		lastSeen.clear();
		structures.clear();
		last = "nothing yet";
	}

	private static String key(String kind, ChunkPos chunk) {
		return kind + "/" + chunk.pack();
	}

	/** Starts driving a build (its site taken out of every scheduler's choice until it ends). */
	private void run(ArrivalBuild build) {
		running = build;
		worstTickNanos = 0;
		lastBuildTicks = 0;
		BUILDING.add(key(build.site().kind(), build.site().chunk()));
	}

	/** Stops driving the build (its tickets off), its site free to be chosen again (if still deferred). */
	private void drop() {
		ArrivalBuild build = running;
		if (build != null) {
			build.release();
			BUILDING.remove(key(build.site().kind(), build.site().chunk()));
		}
		running = null;
	}

	/** Tests: every site released to wait may be chosen again at once. */
	public void forgetWaits() {
		waits.clear();
	}

	/** True if this site was released to wait and is not chosen again yet. */
	public boolean waiting(String kind, ChunkPos chunk) {
		return waits.containsKey(key(kind, chunk));
	}

	/** The build under way, or null. */
	public @Nullable ArrivalBuild running() {
		return running;
	}

	/** What the scheduler did last (the dev command, tests; never logged at INFO). */
	public String last() {
		return last;
	}

	/** How many places this instance made known since it started. */
	public int arrivedCount() {
		return arrivedCount;
	}

	/**
	 * The most server-thread CPU (nanoseconds; wall where the JVM cannot read it) one tick of the last build took, from
	 * its first tick to its completing one (the place made known, the hook, its crumbs laid). The dev command and tests.
	 */
	public long worstTickNanos() {
		return worstTickNanos;
	}

	/** The ticks the last build was driven (its completing one included). */
	public int lastBuildTicks() {
		return lastBuildTicks;
	}

	/**
	 * The scheduler's look (every {@value #CHECK_TICKS} ticks): extends the trail; resumes a build left half written; then,
	 * if nothing sleeps and the clock is open, refuses for good what may never arrive and starts the build of the site
	 * {@link ArrivalRules#choose} picks. Returns what it did. Server thread.
	 */
	public String check(MinecraftServer server) {
		ServerLevel level = env.level(server);
		ArrivalData data = env.data(server);
		Snapshot snapshot = env.snapshot();
		double hours = env.hours(server);
		walk(level, data, snapshot, hours);
		if (running != null) {
			return last = "building";
		}
		if (data.build() != null && resume(server, level, data)) {
			return last;
		}
		if (data.build() == null && resumeParked(server, level, data, hours)) {
			return last;
		}
		if (snapshot == null || !snapshot.ruled() || snapshot.sites() == null) {
			return last = "no numbers";
		}
		String gate = env.gate(server);
		if (gate != null) {
			return last = gate;
		}
		Sc34Config c = snapshot.sites();
		if (!Sites.open(c, snapshot.stage(), hours)) {
			return last = "the clock is shut";
		}
		List<ArrivalRules.Site> sites = sites(level, c, snapshot.spawn(), true);
		List<ArrivalRules.Viewer> viewers = ArrivalRules.viewers(env.present(level));
		List<BlockPos> bases = env.bases(level);
		double since = hours - c.pathHours;
		ArrivalRules.Choice choice = ArrivalRules.choose(c, hours, data.ration(), snapshot.seed(), sites, s -> data.trail().again(s.box(), c.pathRadius, since),
				s -> ArrivalRules.refusalNow(c, s.box(), viewers, bases) == null);
		if (choice == null) {
			return last = ArrivalRules.rationAllows(c, data.ration(), hours) ? "none may arrive now (" + sites.size() + " deferred)"
					: "the ration";
		}
		Decided.Decision site = Decided.get(choice.site().kind(), choice.site().chunk());
		if (site == null) {
			return last = "lost its site";
		}
		if (!Double.isNaN(choice.advanceTo())) {
			Decided.advance(site.kind(), site.chunk(), choice.advanceTo());
		}
		return start(server, level, data, site, choice.why().name(), hours);
	}

	/**
	 * Every deferred site as the rules read it; with {@code refuse}, a site that may never arrive is refused for good on the
	 * way (huge; a player's block in its box or within {@code r}) and left out.
	 */
	List<ArrivalRules.Site> sites(ServerLevel level, Sc34Config c, BlockPos spawn, boolean refuse) {
		List<ArrivalRules.Site> out = new ArrayList<>();
		int now = level.getServer().getTickCount();
		waits.values().removeIf(until -> until <= now);
		ArrivalData data = env.data(level.getServer());
		for (Decided.Decision d : env.deferred()) {
			String key = key(d.kind(), d.chunk());
			if (!d.ruled() || d.box() == null || Sc2Kind.get(d.kind()) == null || BUILDING.contains(key) || waits.containsKey(key)
					|| data.isParked(d.kind(), d.chunk())) {
				continue;
			}
			if (refuse) {
				String never = ArrivalRules.refusalForGood(c, d.size(), env.playerBlocks(level, ArrivalRules.clearOf(c, d.box())));
				if (never != null) {
					Decided.refuseForGood(d.kind(), d.chunk());
					A1016_02.LOGGER.debug("[a1016] s2: s34 a {} refused for good: {}", d.kind(), never);
					continue;
				}
			}
			out.add(new ArrivalRules.Site(d.kind(), d.chunk(), d.box(), d.size(), d.arrival(), Decided.hour(d), Sites.distance(d.box(), spawn)));
		}
		return out;
	}

	/** Extends the trail from where each participant was at the last look to where they are; forgets what is too old. */
	private void walk(ServerLevel level, ArrivalData data, @Nullable Snapshot snapshot, double hours) {
		Map<UUID, BlockPos> now = env.walkers(level);
		Trail trail = data.trail();
		for (Map.Entry<UUID, BlockPos> e : now.entrySet()) {
			BlockPos at = e.getValue();
			BlockPos before = lastSeen.get(e.getKey());
			if (before == null) {
				trail.visit(at.getX(), at.getZ(), hours);
			} else {
				trail.walk(before.getX(), before.getZ(), at.getX(), at.getZ(), hours);
			}
		}
		lastSeen.clear();
		lastSeen.putAll(now);
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		trail.prune(hours - c.pathHours);
		if (!now.isEmpty()) {
			data.touched();
		}
	}

	/**
	 * A build left in the data (a restart): finished first if it had begun writing, its site deferred or refused for good
	 * since (a half-built place is never left: FIX-R4-III); forgotten if its site is built already (made known before the
	 * stop, its build's data not saved after: never made known twice) or it had not begun (chosen again later).
	 */
	private boolean resume(MinecraftServer server, ServerLevel level, ArrivalData data) {
		ArrivalData.Build b = data.build();
		if (b == null) {
			return false;
		}
		Decided.Decision site = Decided.get(b.kind(), b.chunk());
		boolean begun = b.phase() != ArrivalData.Phase.CHOSEN && !b.written().isEmpty();
		Sites.State state = site == null ? null : Decided.state(site);
		if (begun && state == Sites.State.BUILT) {
			// Finished already (made known, the build's own data not saved after it): never made known twice.
			data.build(null);
			last = "a finished build forgotten";
			return false;
		}
		if (site == null || !site.ruled() || site.box() == null || !begun || state != Sites.State.DEFERRED && state != Sites.State.REFUSED) {
			if (begun) {
				ScLog.warn("[a1016] s2: s34 a half-written build lost its site: " + b.kind() + " " + b.chunk(), new IllegalStateException("no decision"));
			}
			data.build(null);
			last = begun ? "a half-written build lost its site" : "a build not begun forgotten";
			return false;
		}
		Holder<Structure> structure = structure(server, b.kind());
		if (structure == null) {
			data.build(null);
			return false;
		}
		Snapshot snapshot = env.snapshot();
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		run(ArrivalBuild.begin(level, (Sc2Structure) structure.value(), site, c, b.written(), true));
		running.onFailure(() -> data.failed(site.kind(), site.chunk()));
		saved = b;
		// Its line planned again off the server thread (the plan is not saved): the completing tick only lays.
		planCrumbs(level, site, snapshot);
		last = "resumed a " + b.kind() + " (" + b.written().cardinality() + " of " + running.boxChunks().size() + " chunks written)";
		return true;
	}

	/** Starts building {@code site} now. */
	private String start(MinecraftServer server, ServerLevel level, ArrivalData data, Decided.Decision site, String why, double hours) {
		Holder<Structure> structure = structure(server, site.kind());
		if (structure == null) {
			return last = "no structure for " + site.kind();
		}
		Snapshot snapshot = env.snapshot();
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		run(ArrivalBuild.begin(level, (Sc2Structure) structure.value(), site, c, new BitSet(), vanillaClear.contains(key(site.kind(), site.chunk()))));
		running.onFailure(() -> data.failed(site.kind(), site.chunk()));
		saved = new ArrivalData.Build(site.kind(), site.chunk(), ArrivalData.Phase.CHOSEN, new BitSet(), hours, why);
		data.build(saved);
		sinceRecheck = 0;
		forced = why.equals(FORCED);
		planCrumbs(level, site, snapshot);
		return last = "building a " + site.kind() + " (" + why + ")";
	}

	/** The place's crumb line planned on a worker while it is built (what {@code CrumbLaying.lay} reads first). */
	private void planCrumbs(ServerLevel level, Decided.Decision site, @Nullable Snapshot snapshot) {
		Sc32Config config = S32.config();
		if (env != LIVE_ENV || snapshot == null || config == null || CrumbFeature.refusal(snapshot, config) != null || !level.dimension().equals(Level.OVERWORLD)) {
			return;
		}
		CompletableFuture.runAsync(() -> {
			try {
				CrumbIndex.ofPlace(level, site, snapshot, config, Terrains.noise(level));
			} catch (RuntimeException e) {
				A1016_02.LOGGER.debug("[a1016] s2: s34 crumbs not planned ahead", e);
			}
		}, Util.backgroundExecutor());
	}

	/**
	 * Forces the next arrival now (the dev command and the reviewer): the ration, the hours, the clock, the trail and the
	 * layer's gates set aside (every deferred site that may arrive, nearest a player first), the where-rules kept (out of
	 * everyone's view, no base near, before it writes too). Returns what it did.
	 */
	public String force(MinecraftServer server) {
		if (running != null) {
			return last = "a build is under way";
		}
		ServerLevel level = env.level(server);
		ArrivalData data = env.data(server);
		Snapshot snapshot = env.snapshot();
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		BlockPos spawn = snapshot != null ? snapshot.spawn() : BlockPos.ZERO;
		List<ArrivalRules.Viewer> viewers = ArrivalRules.viewers(env.present(level));
		List<BlockPos> bases = env.bases(level);
		List<ArrivalRules.Site> sites = sites(level, c, spawn, true);
		ArrivalRules.Site best = null;
		double bestD = Double.MAX_VALUE;
		String why = sites.isEmpty() ? "no deferred site" : "";
		for (ArrivalRules.Site s : sites) {
			if (!Sites.mayArrive(c, s.size())) {
				continue;
			}
			String now = ArrivalRules.refusalNow(c, s.box(), viewers, bases);
			if (now != null) {
				why = now;
				continue;
			}
			double d = Double.MAX_VALUE;
			for (ArrivalRules.Viewer v : viewers) {
				d = Math.min(d, Sites.distance(s.box(), v.x(), v.z()));
			}
			if (best == null || d < bestD) {
				best = s;
				bestD = d;
			}
		}
		if (best == null) {
			return last = "none may arrive now: " + why;
		}
		Decided.Decision site = Decided.get(best.kind(), best.chunk());
		if (site == null) {
			return last = "lost its site";
		}
		return start(server, level, data, site, FORCED, env.hours(server));
	}

	/** One tick of the build under way. */
	private void drive(MinecraftServer server, long previousTickNanos) {
		ArrivalBuild build = running;
		if (build == null) {
			return;
		}
		ServerLevel level = env.level(server);
		ArrivalData data = env.data(server);
		Snapshot snapshot = env.snapshot();
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		List<ArrivalRules.Presence> present = env.present(level);
		if (data.through()) {
			// Parked three hours for players who were not there: written through what their saved positions hold (never over one online).
			present = present.stream().filter(ArrivalRules.Presence::online).toList();
		} else if (build.writing() && build.step() == ArrivalBuild.Step.WRITING && ArrivalRules.parkable(build.unwrittenParts(), present)) {
			park(server, data, build);
			return;
		}
		ArrivalBuild.Step at = build.step();
		if (!build.writing() && (++sinceRecheck >= RECHECK_TICKS || at == ArrivalBuild.Step.SURVEY || at == ArrivalBuild.Step.WRITING)) {
			// Not begun: it must still be out of everyone's view, and the layer awake (every tick once it is about to write).
			sinceRecheck = 0;
			String gate = forced ? null : env.gate(server);
			String now = gate != null ? gate : ArrivalRules.refusalNow(c, build.site().box(), ArrivalRules.viewers(present), env.bases(level));
			if (now != null) {
				drop();
				saved = null;
				data.build(null);
				last = "dropped before writing: " + now;
				return;
			}
		}
		int before = build.written().cardinality();
		ArrivalBuild.Step step = build.tick(previousTickNanos, build.writing() && ArrivalRules.rush(c, build.site().box(), ArrivalRules.online(present)), present);
		String key = key(build.site().kind(), build.site().chunk());
		if (build.vanillaChecked()) {
			vanillaClear.add(key);
		}
		if (saved != null && build.written().cardinality() != before) {
			saved = new ArrivalData.Build(saved.kind(), saved.chunk(), step == ArrivalBuild.Step.WRITING ? ArrivalData.Phase.WRITING : ArrivalData.Phase.WRITTEN,
					build.written(), saved.hour(), saved.why());
			data.build(saved);
		}
		switch (step) {
			case DONE -> complete(server, level, data, build);
			case REFUSED -> {
				Decided.refuseForGood(build.site().kind(), build.site().chunk());
				data.clearFailures(build.site().kind(), build.site().chunk());
				release(data);
				last = "refused for good before writing: " + build.why();
				A1016_02.LOGGER.debug("[a1016] s2: s34 a {} refused for good: {}", build.site().kind(), build.why());
			}
			case WAITING -> {
				// What stands there (a player's things): not a failure, the ration untouched; the site is tried again later.
				release(data);
				waits.put(key, server.getTickCount() + WAIT_TICKS);
				last = "waits: " + build.why();
			}
			case FAILED -> {
				release(data);
				int n = data.failures(build.site().kind(), build.site().chunk());
				if (n >= MAX_FAILURES) {
					Decided.refuseForGood(build.site().kind(), build.site().chunk());
					data.clearFailures(build.site().kind(), build.site().chunk());
					last = "failed " + n + " times before writing, refused for good: " + build.why();
				} else {
					waits.put(key, server.getTickCount() + WAIT_TICKS);
					last = "failed before writing (" + n + "), tried again later: " + build.why();
				}
			}
			default -> {
			}
		}
	}

	/**
	 * FIX-R4-IV: a begun build every remaining chunk of which is held only by saved positions of players who are not there
	 * is set aside: its tickets off, its progress kept in the data, no longer the build under way (the scheduler may choose and
	 * build other sites; the ration still applies). {@link #resumeParked} finishes it first when they have left.
	 */
	private void park(MinecraftServer server, ArrivalData data, ArrivalBuild build) {
		ArrivalData.Build b = saved != null ? saved : new ArrivalData.Build(build.site().kind(), build.site().chunk(), ArrivalData.Phase.WRITING,
				build.written(), env.hours(server), "");
		b = new ArrivalData.Build(b.kind(), b.chunk(), ArrivalData.Phase.WRITING, build.written(), b.hour(), b.why());
		drop();
		saved = null;
		data.park(b, env.hours(server));
		data.build(null);
		last = "parked a " + b.kind() + " (" + build.written().cardinality() + " of " + build.boxChunks().size() + " chunks written)";
		A1016_02.LOGGER.debug("[a1016] s2: s34 a {} parked", b.kind());
	}

	/**
	 * FIX-R4-IV: the build parked longest that may go on is resumed (its tickets taken again): when no chunk it has left is held
	 * by anyone (the player is online again and has left), or after {@value ArrivalRules#PARK_HOURS} played hours, written
	 * through the chunks only players who are not there hold; each of them is then moved just outside the box when he next
	 * joins ({@link #joined}). Returns true if one was resumed.
	 */
	private boolean resumeParked(MinecraftServer server, ServerLevel level, ArrivalData data, double hours) {
		for (ArrivalData.Parked p : data.parked()) {
			ArrivalData.Build b = p.build();
			Decided.Decision site = Decided.get(b.kind(), b.chunk());
			if (site == null || site.box() == null) {
				data.unpark(p);
				continue;
			}
			List<BoundingBox> left = ArrivalBuild.unwrittenParts(site.box(), b.written());
			List<ArrivalRules.Presence> present = env.present(level);
			boolean free = ArrivalRules.resumable(left, present);
			boolean through = !free && ArrivalRules.writeThrough(left, present, p.since(), hours);
			if (!free && !through) {
				continue;
			}
			data.unpark(p);
			if (through) {
				for (UUID who : ArrivalRules.holders(left, present)) {
					data.move(who, site.box());
				}
			}
			data.build(b);
			if (through) {
				data.through(true);
			}
			if (resume(server, level, data)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * FIX-R4-IV: a player joins: if a build was written over his saved position while he was away, he is put at the nearest
	 * safe standable spot just outside its box (the same way {@link ArrivalGuard} moves what must not be buried).
	 */
	void joined(MinecraftServer server, ServerPlayer player) {
		ArrivalData data = env.data(server);
		BoundingBox box = data.moveOf(player.getUUID());
		if (box == null) {
			return;
		}
		data.moved(player.getUUID());
		ServerLevel level = env.level(server);
		if (player.level() != level || !ArrivalRules.insideBox(box, player.getBlockX(), player.getBlockY(), player.getBlockZ())) {
			return;
		}
		BlockPos spot = ArrivalGuard.safeSpot(level, box, player.getBlockX(), player.getBlockZ());
		if (spot == null) {
			int[] at = ArrivalGuard.outside(box, player.getBlockX(), player.getBlockZ());
			level.getChunk(at[0] >> 4, at[1] >> 4);
			spot = new BlockPos(at[0], level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0], at[1]), at[1]);
		}
		player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		last = "moved a player out of a box";
	}

	/** A build not begun released: its tickets off, nothing saved of it. */
	private void release(ArrivalData data) {
		drop();
		saved = null;
		data.build(null);
	}

	/** The build is attached: the place made known as worldgen's would be, the ration moved on, the hook, its crumbs. */
	private void complete(MinecraftServer server, ServerLevel level, ArrivalData data, ArrivalBuild build) {
		Decided.Decision site = build.site();
		Shape shape = build.shape();
		Sc2Kind def = Sc2Kind.get(site.kind());
		drop();
		data.clearFailures(site.kind(), site.chunk());
		if (shape == null || def == null) {
			data.build(null);
			saved = null;
			last = "built without a shape";
			return;
		}
		Start start = Sc2Kind.resolved(site.kind(), site.start());
		Remains.Place place = new Remains.Place(def.remains(), level.dimension(), shape.box(), shape.anchor(), shape.entrance(), shape.entranceFacing(),
				shape.apex(), start.seed(), start.variant());
		env.places(server).add(Sc2Data.Known.of(place, site.kind(), start, shape.extra()));
		Decided.markArrived(site.kind(), site.chunk());
		double hours = env.hours(server);
		ArrivalData.Build done = saved != null ? saved : new ArrivalData.Build(site.kind(), site.chunk(), ArrivalData.Phase.WRITTEN, build.written(), hours, "");
		data.arrived(done, hours);
		saved = null;
		arrivedCount++;
		last = "a " + site.kind() + " arrived (" + done.why() + ")";
		A1016_02.LOGGER.debug("[a1016] s2: s34 a {} arrived at h {}", site.kind(), String.format(java.util.Locale.ROOT, "%.2f", hours));
		try {
			ArrivalEvents.ARRIVED.invoker().arrived(level, place);
		} catch (RuntimeException e) {
			ScLog.warn("[a1016] s2: s34 a listener failed", e);
		}
		try {
			env.arrived(level, site, place);
		} catch (RuntimeException e) {
			ScLog.warn("[a1016] s2: s34 what follows failed", e);
		}
	}

	/** The kit structure of a kind (its non-marker one), from the server's registry. */
	@Nullable Holder<Structure> structure(MinecraftServer server, String kind) {
		return structures.computeIfAbsent(kind, k -> {
			for (Holder<Structure> h : server.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElements().toList()) {
				if (h.value() instanceof Sc2Structure sc2 && !sc2.marker() && sc2.kind().equals(kind)) {
					return h;
				}
			}
			return null;
		});
	}

}
