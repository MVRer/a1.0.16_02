package com.forzacode.a1016_02.world.sc2.kit;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import org.jspecify.annotations.Nullable;

/**
 * The placement of a marker structure ({@code a1016_02:world/sc2a}, docs/SELF_CREATED_2_R3.md, D-112): the chunks a
 * feature that is not a structure (the line, 19) says it stands in, one each, so {@code /locate} finds it. Its JSON:
 *
 * <pre>{@code
 * { "type": "a1016_02:world/sc2a", "kind": "s19" }
 * }</pre>
 *
 * The feature registers its {@link Marks} under its kind's id ({@code s19.LineMarker}); the marker structure
 * ({@code {"type": "a1016_02:world/sc2", "kind": "s19", "marker": true}}) makes a start of one empty piece in each of
 * those chunks and records nothing. Registered as a placement type by the feature's marker ({@code LineMarker.init}).
 */
public final class AxesPlacement implements StructurePlacement, KitPlacement {
	public static final MapCodec<AxesPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("kind").forGetter(AxesPlacement::kind)
	).apply(i, AxesPlacement::new));

	/** What a feature marks: its chunks in this world now (empty while it builds nothing). */
	@FunctionalInterface
	public interface Marks {
		/**
		 * The chunks it stands in for this snapshot (null: none), a level from {@code minY} to {@code maxY} (exclusive).
		 * Any thread; cheap enough to ask for every chunk worldgen makes (it is cached per snapshot here).
		 */
		List<ChunkPos> chunks(@Nullable Snapshot snapshot, int minY, int maxY);

		/**
		 * True if the mark in {@code chunk} (one of {@link #chunks}) stands now (round 4: a feature whose parts are each
		 * decided once says whether that part is built; with {@code generating}, the mark's chunk being made now, it may
		 * decide it then). Any thread. True by default.
		 */
		default boolean shows(Snapshot snapshot, ChunkPos chunk, boolean generating, int minY, int maxY) {
			return true;
		}
	}

	private record Cached(@Nullable Snapshot snapshot, List<ChunkPos> chunks) {
	}

	private static final Map<String, Marks> MARKS = new ConcurrentHashMap<>();
	private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();
	/** The overworld's height the marks are laid out for (the live one's, from {@link Snapshot#refresh}). */
	private static volatile int minY = -64;
	private static volatile int maxY = 320;

	private final String kind;

	public AxesPlacement(String kind) {
		this.kind = kind;
	}

	public String kind() {
		return kind;
	}

	/** Registers a feature's marks under its kind's id (init only). */
	public static void register(String kind, Marks marks) {
		MARKS.put(kind, marks);
	}

	/**
	 * True if {@code kind}'s mark in {@code chunk} stands now ({@link Marks#shows}): its marker makes a start only then (with
	 * {@code generating}, the chunk's starts being made now; otherwise {@code /locate} asking). Any thread.
	 */
	public static boolean shows(String kind, Snapshot snapshot, ChunkPos chunk, boolean generating) {
		Marks marks = MARKS.get(kind);
		return marks != null && marks.shows(snapshot, chunk, generating, minY, maxY);
	}

	/** The live overworld's height (from the snapshot's refresh). */
	static void height(int min, int max) {
		minY = min;
		maxY = max;
	}

	/** The chunks {@code kind} marks for this snapshot (cached while the snapshot stays the same). Any thread. */
	public static List<ChunkPos> marked(String kind, @Nullable Snapshot snapshot) {
		Marks marks = MARKS.get(kind);
		if (marks == null || snapshot == null) {
			return List.of();
		}
		Cached cached = CACHE.get(kind);
		if (cached != null && cached.snapshot() == snapshot) {
			return cached.chunks();
		}
		List<ChunkPos> chunks = List.copyOf(marks.chunks(snapshot, minY, maxY));
		CACHE.put(kind, new Cached(snapshot, chunks));
		return chunks;
	}

	@Override
	public boolean isStructureChunk(ChunkGeneratorStructureState state, int sourceX, int sourceZ) {
		Snapshot snapshot = Snapshot.current();
		if (snapshot == null || snapshot.seed() != state.getLevelSeed() || !onAnAxis(sourceX, sourceZ)) {
			return false;
		}
		for (ChunkPos chunk : marked(kind, snapshot)) {
			if (chunk.x() == sourceX && chunk.z() == sourceZ) {
				return true;
			}
		}
		return false;
	}

	/** The marks' near end: no segment's middle lies within this many chunks of the origin (its arm begins 512 out). */
	public static final int NEAREST_MARK_CHUNKS = 32;

	/**
	 * R3-V: true if a mark may stand in this chunk: on an axis (the line's plane is 0: chunk column or row 0, or -1 for a
	 * plane read from a negative block) and {@value #NEAREST_MARK_CHUNKS} chunks or more from the origin. Every chunk
	 * worldgen makes asks this placement; asking the marks lays the line out, which sites every place along the four
	 * half-axes (FIX-R3-E), so without this a new world's spawn chunks paid it while the loading screen waited.
	 */
	public static boolean onAnAxis(int chunkX, int chunkZ) {
		boolean onAnArm = chunkX >= -1 && chunkX <= 0 || chunkZ >= -1 && chunkZ <= 0;
		return onAnArm && Math.max(Math.abs(chunkX), Math.abs(chunkZ)) >= NEAREST_MARK_CHUNKS;
	}

	@Override
	public List<ChunkPos> chunks(long seed) {
		Snapshot snapshot = Snapshot.current();
		return snapshot == null || snapshot.seed() != seed ? List.of() : marked(kind, snapshot);
	}

	@Override
	public MapCodec<AxesPlacement> codec() {
		return CODEC;
	}
}
