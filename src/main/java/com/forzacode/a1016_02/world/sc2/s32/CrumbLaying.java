package com.forzacode.a1016_02.world.sc2.s32;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.ScLog;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.TraceBatch;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s32.CrumbFeature.Build;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Line;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Cell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import org.jspecify.annotations.Nullable;

/**
 * Feature 32 at runtime (docs/SELF_CREATED_2_R4.md, "Crumbs v2", "Arrivals: After"): the crumb line of a place built
 * after the land along its line was generated, laid into the live level. Its crumbs in land not generated yet are
 * worldgen's ({@link CrumbFeature}, once the place {@link CrumbIndex#exists}); the ones in loaded chunks are laid here,
 * each the same thing on the same footing rules as worldgen's (the first footing that holds, its own cells all ones a
 * block may be left in), through {@link com.forzacode.a1016_02.core.TraceService} ({@code leave}, cause
 * {@code world:s32/lay}: never in anyone's view, the vetoes asked), one crumb a batch. A crumb waits (tried again every
 * {@value #RETRY_TICKS} ticks, after a restart too: {@link CrumbData} keeps the laying) while its chunk or the land round
 * it is not loaded, while it would be in view, while the layer sleeps or is switched off. It is left out for good where
 * worldgen would leave it out (no footing, a structure, the spawn's clearance), within {@value #PLACED_CLEAR} of a
 * block a player placed, or in a chunk inhabited longer than the laying's bound. Only quiet lines (version
 * {@value CrumbLines#SPARSE}) are laid so; round 3's fixed lines are worldgen's alone. Two callers: an arrival (R4-1,
 * {@link #lay}), and a place worldgen built when its start chunk generated late ({@link #built}: planned on a worker,
 * laid by {@link #layPlanned} from {@link S32}'s tick). Server thread.
 */
public final class CrumbLaying {
	/** How often a line still being laid is tried again (ticks). */
	public static final int RETRY_TICKS = 200;
	/** Never within this of a block a player placed. */
	public static final int PLACED_CLEAR = 8;
	/**
	 * The inhabited time (ticks, vanilla's {@code InhabitedTime}) over which a chunk takes no crumb when the caller gives
	 * no bound: twenty minutes of someone within the spawning range (the game counts every chunk within about 128 of a
	 * player, so a chunk merely walked through stays far under it). R4-1 may pass its own.
	 */
	public static final long INHABITED_MAX = 20L * 60 * 20;
	/** How far round a crumb's point the land must be loaded before it is tried (its shifts, the face rule, lava). */
	static final int LAND = CrumbFooting.SHIFT + CrumbFooting.LAVA + CrumbFooting.FACE_REACH + 2;
	/** The most crumbs written in one pass (a line has a few; a restart may bring several lines back). */
	static final int PER_PASS = 8;

	private CrumbLaying() {
	}

	/**
	 * What a call did.
	 *
	 * @param line    the line's key ("" if the place has none to lay)
	 * @param laid    crumbs laid by this call
	 * @param waiting crumbs still to be laid (tried again later)
	 * @param done    crumbs done with in all (laid now or before, built by worldgen, or left out for good)
	 * @param why     why nothing is laid, or "" ({@code /a1016 sc 32} and the tests; never logged at INFO)
	 */
	public record Progress(String line, int laid, int waiting, int done, String why) {
		static Progress none(String why) {
			return new Progress("", 0, 0, 0, why);
		}
	}

	/** {@link #lay(ServerLevel, Decided.Decision, long)} with the default bound {@link #INHABITED_MAX}. */
	public static Progress lay(ServerLevel level, Decided.Decision place) {
		return lay(level, place, INHABITED_MAX);
	}

	/**
	 * <b>R4-1's call</b>, once a place is built at runtime (an arrival), or for any place built after land along its line
	 * was generated: lays the place's quiet line, if it has one, into the live level. The line is laid out (or read as
	 * fixed) and fixed in the world, kept in {@link CrumbData} as being laid, and every crumb that may be laid now is laid;
	 * the rest are tried again every {@value #RETRY_TICKS} ticks ({@link #retry}) until each is laid or left out for good.
	 * Calling it again for the same place is harmless (nothing is laid twice; a crumb worldgen built counts as laid).
	 * Server thread; the overworld only.
	 *
	 * @param level        the overworld
	 * @param place        the built place's decision (as {@link Decided} keeps it)
	 * @param inhabitedMax a chunk whose vanilla inhabited time is over this (ticks) takes no crumb
	 * @return what it did, its line's key and why nothing was laid
	 */
	public static Progress lay(ServerLevel level, Decided.Decision place, long inhabitedMax) {
		MinecraftServer server = level.getServer();
		Snapshot snapshot = Snapshot.current();
		Sc32Config config = S32.config();
		if (CrumbFeature.refusal(snapshot, config) == null && level.dimension().equals(Level.OVERWORLD)) {
			S32.drain(server);
		}
		return lay(level, CrumbData.get(server), place, snapshot, config, inhabitedMax, Remains.awake(server));
	}

	/**
	 * {@link #lay(ServerLevel, Decided.Decision, long)} with given parts (the tests: their own data, snapshot and config):
	 * the place must {@link CrumbIndex#exists} (the kit's state now); its lines are {@link CrumbIndex#ofPlace}'s (planned
	 * here on the server thread unless {@link #built} planned them on a worker first); each quiet one is laid by
	 * {@link #layLine}.
	 */
	public static Progress lay(ServerLevel level, CrumbData data, Decided.Decision place, @Nullable Snapshot snapshot, @Nullable Sc32Config config,
			long inhabitedMax, boolean awake) {
		if (!level.dimension().equals(Level.OVERWORLD)) {
			return Progress.none("not the overworld");
		}
		if (!CrumbIndex.exists(place) || !CrumbShapes.KINDS.contains(place.kind())) {
			return Progress.none("no place");
		}
		String refusal = CrumbFeature.refusal(snapshot, config);
		if (refusal != null) {
			return Progress.none(refusal);
		}
		List<Line> lines = CrumbIndex.ofPlace(level, place, snapshot, config, Terrains.noise(level));
		Progress out = Progress.none(lines.isEmpty() ? "no line" : "a line of round 3 (worldgen's)");
		for (Line line : lines) {
			if (line.sparse()) {
				out = layLine(level, data, line, snapshot, config, inhabitedMax, awake);
			}
		}
		return out;
	}

	// --- a place worldgen built late (its start chunk generated after land along its line) ---

	/** Places whose line a worker has planned, waiting for the server thread to lay them ({@link #layPlanned}). */
	private static final Queue<Decided.Decision> PLANNED = new ConcurrentLinkedQueue<>();
	/**
	 * Places handed over while the crumbs were refused ({@link CrumbFeature#refusal}: no snapshot or config yet, the plans
	 * not read, the spawn not known, the switch off): planned once the refusal lifts ({@link #layPlanned}). R4-C dropped them.
	 */
	private static final Queue<Decided.Decision> WAITING = new ConcurrentLinkedQueue<>();
	/** Bumped at the server's stop, so a plan finishing after it is dropped. */
	private static final AtomicInteger RUN = new AtomicInteger();
	/** The most places laid in one tick from {@link #PLANNED}. */
	static final int PLANNED_PER_TICK = 2;

	/**
	 * A place worldgen built ({@link Decided#takeBuilt}: state 2 to built when its start chunk generated, its hour come):
	 * land toward the spawn may have generated while it was pending, where worldgen's crumbs were never built. Its line is
	 * planned on a worker ({@link CrumbIndex#ofPlace}: the region's decisions, the footing over the noise; any thread,
	 * cached for the run), then {@link #layPlanned} lays it on the server thread through {@link #lay}, which then only
	 * reads the plan. Nothing for a kind without crumbs; while the crumbs are refused (switched off, the plans not read, no
	 * snapshot, the spawn not known) it waits and is planned once they are not (FIX-R4-III, the review's item 8). Server
	 * thread.
	 */
	public static void built(MinecraftServer server, Decided.Decision place) {
		if (!CrumbShapes.KINDS.contains(place.kind())) {
			return;
		}
		Snapshot snapshot = Snapshot.current();
		Sc32Config config = S32.config();
		if (CrumbFeature.refusal(snapshot, config) != null) {
			WAITING.add(place);
			return;
		}
		ServerLevel level = server.overworld();
		int run = RUN.get();
		CompletableFuture.runAsync(() -> CrumbIndex.ofPlace(level, place, snapshot, config, Terrains.noise(level)), Util.backgroundExecutor())
				.whenComplete((done, error) -> {
					if (error != null) {
						ScLog.warn("[a1016] s2: s32 planning failed", error);
					} else if (RUN.get() == run) {
						PLANNED.add(place);
					}
				});
	}

	/** How many places wait for the crumbs' refusal to lift ({@link #built}; tests and the dev command). */
	public static int waiting() {
		return WAITING.size();
	}

	/**
	 * Lays the places whose line a worker planned ({@link #built}), a few a tick; and plans those that waited for the
	 * crumbs' refusal once it has lifted. Server thread.
	 */
	public static int layPlanned(MinecraftServer server) {
		if (!WAITING.isEmpty() && CrumbFeature.refusal(Snapshot.current(), S32.config()) == null) {
			List<Decided.Decision> now = new java.util.ArrayList<>();
			for (Decided.Decision d = WAITING.poll(); d != null; d = WAITING.poll()) {
				now.add(d);
			}
			for (Decided.Decision d : now) {
				built(server, d);
			}
		}
		int laid = 0;
		for (int i = 0; i < PLANNED_PER_TICK; i++) {
			Decided.Decision place = PLANNED.poll();
			if (place == null) {
				break;
			}
			try {
				laid += lay(server.overworld(), place).laid();
			} catch (RuntimeException e) {
				ScLog.warn("[a1016] s2: s32 a planned laying failed", e);
			}
		}
		return laid;
	}

	/** Server stop: plans still running or waiting are dropped (the next world plans its own). */
	public static void stopped() {
		RUN.incrementAndGet();
		PLANNED.clear();
		WAITING.clear();
	}

	/**
	 * {@link #lay}'s second half, for one quiet line (the tests give their own line, data, snapshot and config): fixes the
	 * line in the world (R12-2: worldgen's chunks and this laying build the same line), keeps it in {@code data} as being
	 * laid, and lays what may be laid now ({@code awake} false: nothing yet).
	 */
	public static Progress layLine(ServerLevel level, CrumbData data, Line planned, Snapshot snapshot, Sc32Config config, long inhabitedMax,
			boolean awake) {
		if (!planned.sparse()) {
			return Progress.none("a line of round 3 (worldgen's)");
		}
		Line line = CrumbIndex.fix(planned);
		if (!line.sparse()) {
			return Progress.none("a line of round 3 (worldgen's)");
		}
		data.startLaying(line.key(), inhabitedMax);
		return pass(level, data, line, snapshot, config, PER_PASS, awake);
	}

	/**
	 * Tries every line still being laid again ({@link S32}'s tick, every {@value #RETRY_TICKS} ticks): nothing while the
	 * layer sleeps or is switched off, nothing before the plans are read. Returns the crumbs laid.
	 */
	public static int retry(MinecraftServer server) {
		Snapshot snapshot = Snapshot.current();
		Sc32Config config = S32.config();
		if (CrumbFeature.refusal(snapshot, config) != null || !Remains.awake(server)) {
			return 0;
		}
		CrumbData data = CrumbData.get(server);
		if (data.layingKeys().isEmpty()) {
			return 0;
		}
		S32.drain(server);
		return retry(server.overworld(), data, snapshot, config, true);
	}

	/** {@link #retry(MinecraftServer)} over {@code data}'s lines (tests: their own data, snapshot and config). */
	public static int retry(ServerLevel level, CrumbData data, Snapshot snapshot, Sc32Config config, boolean awake) {
		int laid = 0;
		for (String key : data.layingKeys()) {
			Line line = CrumbIndex.fixed(key);
			if (line == null || !line.sparse()) {
				data.finishLaying(key);
				continue;
			}
			try {
				laid += pass(level, data, line, snapshot, config, PER_PASS - laid, awake).laid();
			} catch (RuntimeException e) {
				ScLog.warn("[a1016] s2: s32 a laying pass failed", e);
			}
			if (laid >= PER_PASS) {
				break;
			}
		}
		return laid;
	}

	/** One pass over a line's crumbs not done with: each laid, left out for good, or left waiting. */
	static Progress pass(ServerLevel level, CrumbData data, Line line, Snapshot snapshot, Sc32Config config, int budget, boolean awake) {
		String key = line.key();
		int laid = 0;
		int waiting = 0;
		int done = 0;
		String why = "";
		for (Spot spot : line.spots()) {
			if (data.layDone(key, spot.index())) {
				done++;
				continue;
			}
			if (data.line(key).containsKey(spot.index())) {
				// Worldgen built it (a chunk generated after the place stood).
				data.markLaid(key, spot.index());
				done++;
				continue;
			}
			if (!awake || laid >= budget) {
				waiting++;
				why = awake ? "budget" : "asleep";
				continue;
			}
			Outcome o = one(level, spot, snapshot, config, data.inhabitedMax(key));
			switch (o.kind()) {
				case LAID -> {
					data.add(o.crumb());
					data.markLaid(key, spot.index());
					laid++;
					done++;
				}
				case SKIP -> {
					data.markLaid(key, spot.index());
					done++;
					why = o.why();
				}
				case WAIT -> {
					waiting++;
					why = o.why();
				}
			}
		}
		if (waiting == 0) {
			data.finishLaying(key);
		}
		return new Progress(key, laid, waiting, done, why);
	}

	enum Kind {
		LAID, WAIT, SKIP
	}

	/** One crumb's outcome: laid (the crumb), waiting or left out for good (why). */
	record Outcome(Kind kind, CrumbData.@Nullable Crumb crumb, String why) {
		static Outcome waits(String why) {
			return new Outcome(Kind.WAIT, null, why);
		}

		static Outcome skips(String why) {
			return new Outcome(Kind.SKIP, null, why);
		}
	}

	/** Lays one crumb now if it may be, through the trace service. */
	static Outcome one(ServerLevel level, Spot spot, Snapshot snapshot, Sc32Config config, long inhabitedMax) {
		// Its chunk and the land its footing reads, loaded (never generated or loaded here).
		for (int cx = (spot.x() - LAND) >> 4; cx <= (spot.x() + LAND) >> 4; cx++) {
			for (int cz = (spot.z() - LAND) >> 4; cz <= (spot.z() + LAND) >> 4; cz++) {
				if (level.getChunkSource().getChunkNow(cx, cz) == null) {
					return Outcome.waits("not loaded");
				}
			}
		}
		ChunkPos chunk = new ChunkPos(spot.x() >> 4, spot.z() >> 4);
		LevelChunk own = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
		if (own == null) {
			return Outcome.waits("not loaded");
		}
		if (own.getInhabitedTime() > inhabitedMax) {
			return Outcome.skips("inhabited");
		}
		Build b = new Build(level, chunk, snapshot, config);
		Build.Chosen chosen = b.choose(spot, true);
		if (chosen == null) {
			return Outcome.skips(b.why);
		}
		BlockPos foot = new BlockPos(chosen.foot().x(), chosen.foot().y() + 1, chosen.foot().z());
		if (!Services.watch().placedNear(level, foot, PLACED_CLEAR, s -> true).isEmpty()) {
			return Outcome.skips("a placed block");
		}
		// Its own cells from the ground up, a torch only on what holds it (as worldgen's).
		java.util.Map<BlockPos, BlockState> placed = new java.util.HashMap<>();
		List<Cell> cells = new ArrayList<>();
		for (Cell c : chosen.cells()) {
			if (c.own() && !(c.state().getBlock() instanceof BaseTorchBlock) && !c.state().isAir()) {
				cells.add(c);
				placed.put(c.pos(), c.state());
			}
		}
		cells.sort(java.util.Comparator.comparingInt(c -> c.pos().getY()));
		List<Cell> torches = new ArrayList<>();
		for (Cell c : chosen.cells()) {
			if (c.own() && c.state().getBlock() instanceof BaseTorchBlock) {
				BlockPos under = c.pos().below();
				BlockState holds = placed.getOrDefault(under, level.getBlockState(under));
				if (holds.isFaceSturdy(level, under, Direction.UP)) {
					torches.add(c);
				}
			}
		}
		if (cells.isEmpty()) {
			return Outcome.skips("nothing to lay");
		}
		TraceBatch batch = Services.traces().batch(level, S32.CAUSE + "/lay");
		for (Cell c : cells) {
			batch.leave(c.pos(), c.state());
		}
		for (Cell c : torches) {
			batch.leave(c.pos(), c.state());
		}
		if (!batch.commit()) {
			return Outcome.waits("in view or refused");
		}
		List<Cell> all = new ArrayList<>(cells);
		all.addAll(torches);
		return new Outcome(Kind.LAID, b.record(spot, chosen.foot(), all, torches), "");
	}

	/** Debug and tests: the lines being laid now. */
	public static List<String> layingNow(MinecraftServer server) {
		return CrumbData.get(server).layingKeys();
	}
}
