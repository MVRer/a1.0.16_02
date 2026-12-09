package com.forzacode.a1016_02.world.sc2.kit;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.ScLog;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import org.jspecify.annotations.Nullable;

/**
 * Ruling 7 after round 4's wave 1 (docs/SELF_CREATED_2_R4.md): the live world's answers for {@link Decided#refuseStale}.
 * A decision kept before round 4 sits at a candidate chunk of the placements it was made under; round 4 moved every set,
 * so vanilla may never ask that chunk again. If its start chunk never generated, no start will ever be made there and the
 * place never stands: refused for good at load (saved, once), so {@code exists}, {@code made()} and its fixed crumb line
 * never point at it. Server thread, at the server's start, after the plans are loaded (a few reads of the chunk store).
 */
public final class OldSites {
	private OldSites() {
	}

	/**
	 * Refuses for good every decision kept before round 4 that will never stand in this overworld; returns how many. A
	 * failure refuses nothing more (logged): the world starts as round 4's kit left it.
	 */
	public static int refuse(ServerLevel overworld, Sc2Data data) {
		try {
			return refuseNow(overworld, data);
		} catch (RuntimeException e) {
			ScLog.warn("[a1016] s2: old decisions not checked", e);
			return 0;
		}
	}

	private static int refuseNow(ServerLevel overworld, Sc2Data data) {
		Set<Long> known = new HashSet<>();
		for (Sc2Data.Known k : data.places()) {
			known.add(k.start().seed());
		}
		ChunkGeneratorStructureState state = overworld.getChunkSource().getGeneratorState();
		ChunkMap chunks = overworld.getChunkSource().chunkMap;
		int refused = Decided.refuseStale(d -> picked(state, d.kind(), d.chunk()),
				d -> known.contains(d.start().seed()) || generated(chunks, d.chunk()));
		if (refused > 0) {
			A1016_02.LOGGER.debug("[a1016] s2: {} old sites refused for good", refused);
		}
		return refused;
	}

	/** What a start chunk holds, read without generating it. */
	public enum Held {
		/** Not generated as far as starts (or not known: a read that failed). */
		NOT_GENERATED,
		/** Generated as far as starts or later, no start of the kind on it. */
		NO_START,
		/** A valid start of the kind on it. */
		STARTED
	}

	/**
	 * FIX-R4-III (the review's item 4): every site of round 4 still pending whose start chunk already generated (loaded now
	 * at structure starts or later, or saved so) gets the state worldgen would have given it then, which a stop between the
	 * chunk's save and the data's lost, or which worldgen never gave (the layer switched off, no numbers): built if a start
	 * of its kind is on the chunk, else deferred (refused for good if its class may never arrive, as at generation). Without
	 * it such a site stayed pending forever: never built, never an arrival's. Server thread, at load (the saved chunks read
	 * together on the chunk store's thread). Returns how many moved. A failure moves nothing more (logged).
	 */
	public static int settle(ServerLevel overworld, Sc34Config config) {
		return settle(overworld, config, Decided.pendingSites());
	}

	/** {@link #settle(ServerLevel, Sc34Config)} over these sites only (tests: their own). */
	public static int settle(ServerLevel overworld, Sc34Config config, List<Decided.Decision> pending) {
		try {
			return settleNow(overworld, config, pending);
		} catch (RuntimeException e) {
			ScLog.warn("[a1016] s2: pending sites not checked", e);
			return 0;
		}
	}

	private static int settleNow(ServerLevel overworld, Sc34Config config, List<Decided.Decision> pending) {
		if (pending.isEmpty()) {
			return 0;
		}
		long t0 = System.nanoTime();
		ChunkMap chunks = overworld.getChunkSource().chunkMap;
		Registry<Structure> structures = overworld.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Map<Decided.Decision, CompletableFuture<Optional<CompoundTag>>> reads = new LinkedHashMap<>();
		Map<Decided.Decision, Held> held = new LinkedHashMap<>();
		for (Decided.Decision d : pending) {
			Held now = loaded(chunks, d);
			if (now != null) {
				held.put(d, now);
			} else {
				reads.put(d, chunks.read(d.chunk()));
			}
		}
		reads.forEach((d, read) -> {
			try {
				held.put(d, saved(read.join().orElse(null), structures, d.kind()));
			} catch (RuntimeException e) {
				A1016_02.LOGGER.debug("[a1016] s2: chunk {} not read, its site left pending", d.chunk(), e);
			}
		});
		int moved = 0;
		for (Map.Entry<Decided.Decision, Held> e : held.entrySet()) {
			Decided.Decision d = e.getKey();
			Sites.State now = switch (e.getValue()) {
				case STARTED -> Sites.State.BUILT;
				case NO_START -> Sites.mayArrive(config, d.size()) ? Sites.State.DEFERRED : Sites.State.REFUSED;
				case NOT_GENERATED -> null;
			};
			moved += now != null && Decided.settle(d, now) ? 1 : 0;
		}
		A1016_02.LOGGER.debug("[a1016] s2: {} pending sites checked ({} read from disk) in {} ms, {} settled", pending.size(), reads.size(),
				(System.nanoTime() - t0) / 1_000_000, moved);
		return moved;
	}

	/** True if {@code structure} is {@code kind}'s own (not its marker). */
	static boolean ofKind(@Nullable Structure structure, String kind) {
		return structure instanceof Sc2Structure sc2 && !sc2.marker() && sc2.kind().equals(kind);
	}

	/** What a loaded start chunk holds, or null if it is not loaded (read it saved). */
	static @Nullable Held loaded(ChunkMap chunks, Decided.Decision d) {
		ChunkStatus status = chunks.getLatestStatus(d.chunk().pack());
		if (status == null) {
			return null;
		}
		if (!status.isOrAfter(ChunkStatus.STRUCTURE_STARTS)) {
			return Held.NOT_GENERATED;
		}
		ChunkHolder holder = chunks.getUpdatingChunkIfPresent(d.chunk().pack());
		ChunkAccess chunk = holder == null ? null : holder.getLatestChunk();
		if (chunk == null) {
			return null;
		}
		for (Map.Entry<Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
			if (ofKind(e.getKey(), d.kind()) && e.getValue().isValid()) {
				return Held.STARTED;
			}
		}
		return Held.NO_START;
	}

	/** What a saved start chunk holds of {@code kind}'s structures (by id). */
	static Held saved(@Nullable CompoundTag tag, Registry<Structure> structures, String kind) {
		return saved(tag, id -> {
			Identifier key = Identifier.tryParse(id);
			return key != null && ofKind(structures.getValue(key), kind);
		});
	}

	/**
	 * What a saved start chunk holds ({@code tag} the chunk as saved, null if never saved): not generated as far as starts,
	 * or a valid start of a structure {@code ofKind} names (its saved starts are by structure id), or none.
	 */
	public static Held saved(@Nullable CompoundTag tag, java.util.function.Predicate<String> ofKind) {
		if (tag == null || !SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.STRUCTURE_STARTS)) {
			return Held.NOT_GENERATED;
		}
		CompoundTag starts = tag.getCompoundOrEmpty("structures").getCompoundOrEmpty("starts");
		for (String id : starts.keySet()) {
			if (ofKind.test(id) && !"INVALID".equals(starts.getCompoundOrEmpty(id).getStringOr("id", "INVALID"))) {
				return Held.STARTED;
			}
		}
		return Held.NO_START;
	}

	/** True if a live kit set holding {@code kind} still picks {@code chunk} (its placement's own check). */
	public static boolean picked(ChunkGeneratorStructureState state, String kind, ChunkPos chunk) {
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			boolean holds = false;
			for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
				holds |= entry.structure().value() instanceof Sc2Structure sc2 && !sc2.marker() && sc2.kind().equals(kind);
			}
			if (holds && set.value().placement().isStructureChunk(state, chunk.x(), chunk.z())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True if the chunk's starts were made: loaded now at structure starts or later, or saved so. Any doubt (a read that
	 * fails) counts as generated, so nothing that may stand is refused.
	 */
	public static boolean generated(ChunkMap chunks, ChunkPos chunk) {
		ChunkStatus now = chunks.getLatestStatus(chunk.pack());
		if (now != null && now.isOrAfter(ChunkStatus.STRUCTURE_STARTS)) {
			return true;
		}
		try {
			Optional<CompoundTag> saved = chunks.read(chunk).join();
			return saved.isPresent() && SerializableChunkData.getChunkStatusFromTag(saved.get()).isOrAfter(ChunkStatus.STRUCTURE_STARTS);
		} catch (RuntimeException e) {
			A1016_02.LOGGER.debug("[a1016] s2: chunk {} not read, taken as generated", chunk, e);
			return true;
		}
	}
}
