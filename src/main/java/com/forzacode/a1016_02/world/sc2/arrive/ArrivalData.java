package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.forzacode.a1016_02.A1016_02;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jspecify.annotations.Nullable;

/**
 * What the arrivals keep in a world ({@code data/a1016_02/s34.dat}, an opaque id, D-103): the ration (how many places
 * arrived, the played hour and in-game time of the last one), the participants' coarse trail ({@link Trail}), the build
 * under way (its site, how far it got and which of its chunks are written: a place half built when the server stopped is
 * finished first after the restart), the last few arrivals (the dev command's list), and (FIX-R4-III) where each player
 * was last seen in the overworld (an offline player, or one in another dimension, counts there: the review's item 2) and
 * how often each site's build failed (the review's item 6). A few hundred bytes to a few KB.
 */
public final class ArrivalData extends SavedData {
	public static final Codec<ArrivalData> CODEC = CompoundTag.CODEC.xmap(ArrivalData::load, ArrivalData::save);
	public static final SavedDataType<ArrivalData> TYPE = new SavedDataType<>(A1016_02.id("s34"), ArrivalData::new, CODEC, null);
	/** How many past arrivals are listed. */
	static final int HISTORY = 16;

	/** The build under way: chosen (nothing written yet), writing, or every chunk written (the fix-ups left). */
	public enum Phase {
		CHOSEN, WRITING, WRITTEN;

		static Phase of(int code) {
			Phase[] all = values();
			return all[Math.clamp(code, 0, all.length - 1)];
		}
	}

	/**
	 * A build under way.
	 *
	 * @param kind    its site's kind
	 * @param chunk   its site's candidate chunk
	 * @param phase   how far it got
	 * @param written which of its box's chunks are written (their index in x-then-z order over the box)
	 * @param hour    the played hour it was chosen at
	 * @param why     why it was chosen ({@link ArrivalRules.Why}'s name)
	 */
	public record Build(String kind, ChunkPos chunk, Phase phase, BitSet written, double hour, String why) {
		public Build {
			written = (BitSet) written.clone();
		}

		public Build at(Phase now) {
			return new Build(kind, chunk, now, written, hour, why);
		}

		public Build writtenAlso(int index) {
			BitSet more = (BitSet) written.clone();
			more.set(index);
			return new Build(kind, chunk, phase, more, hour, why);
		}
	}

	/**
	 * A begun build set aside (FIX-R4-IV): every chunk it has left is held by a saved position of a player who is not there.
	 *
	 * @param build its saved progress
	 * @param since the played hour it was parked at
	 */
	public record Parked(Build build, double since) {
	}

	/** One past arrival (the dev command's list). */
	public record Past(String kind, ChunkPos chunk, double hour, String why) {
	}

	private ArrivalRules.Ration ration = ArrivalRules.Ration.NONE;
	private Trail trail = new Trail();
	private @Nullable Build build;
	private final List<Past> history = new ArrayList<>();
	/** Where each player was last seen in the overworld (block positions). */
	private final Map<UUID, Long> lastSeen = new LinkedHashMap<>();
	/** How often each site's build failed, by {@code kind/chunk}. */
	private final Map<String, Integer> failures = new LinkedHashMap<>();
	/** Builds begun and set aside for chunks held by saved positions (FIX-R4-IV), in the order parked. */
	private final List<Parked> parked = new ArrayList<>();
	/** The build under way is written through chunks held by players who are not there (FIX-R4-IV: parked three hours). */
	private boolean through;
	/** Players whose saved position is inside a box that was written over it: moved out when they next join (by id). */
	private final Map<UUID, BoundingBox> moves = new LinkedHashMap<>();

	public ArrivalData() {
	}

	public static ArrivalData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	public ArrivalRules.Ration ration() {
		return ration;
	}

	/** The trail (edited in place; call {@link #touched} after). */
	public Trail trail() {
		return trail;
	}

	public void touched() {
		setDirty();
	}

	public @Nullable Build build() {
		return build;
	}

	public void build(@Nullable Build now) {
		build = now;
		if (now == null) {
			through = false;
		}
		setDirty();
	}

	/** The builds parked (unmodifiable), the longest parked first. */
	public List<Parked> parked() {
		return List.copyOf(parked);
	}

	/** True if this site's build is parked. */
	public boolean isParked(String kind, ChunkPos chunk) {
		for (Parked p : parked) {
			if (p.build().kind().equals(kind) && p.build().chunk().equals(chunk)) {
				return true;
			}
		}
		return false;
	}

	/** The build under way is set aside, to be finished when the players holding its chunks are gone (or after three hours). */
	public void park(Build b, double hour) {
		parked.add(new Parked(b, hour));
		if (build != null && build.kind().equals(b.kind()) && build.chunk().equals(b.chunk())) {
			build = null;
			through = false;
		}
		setDirty();
	}

	/** A parked build taken out of the parked list (it is resumed, or its site is gone). */
	public void unpark(Parked p) {
		parked.remove(p);
		setDirty();
	}

	/** True if the build under way is written through the chunks players who are not there hold. */
	public boolean through() {
		return through;
	}

	public void through(boolean now) {
		through = now;
		setDirty();
	}

	/** A player who is to be moved out of {@code box} when he next joins (it was written over his saved position). */
	public void move(UUID player, BoundingBox box) {
		moves.put(player, box);
		setDirty();
	}

	/** The box this player is to be moved out of, or null. */
	public @Nullable BoundingBox moveOf(UUID player) {
		return moves.get(player);
	}

	/** The move done (or no longer needed). */
	public void moved(UUID player) {
		if (moves.remove(player) != null) {
			setDirty();
		}
	}

	/** Players waiting to be moved out of a box (unmodifiable). */
	public Map<UUID, BoundingBox> moves() {
		return Collections.unmodifiableMap(new LinkedHashMap<>(moves));
	}

	/** A place arrived: the ration moves on, the build is done. */
	public void arrived(Build done, double hour) {
		ration = ration.plus(hour);
		history.add(new Past(done.kind(), done.chunk(), hour, done.why()));
		while (history.size() > HISTORY) {
			history.removeFirst();
		}
		build = null;
		through = false;
		setDirty();
	}

	/** Tests: the ration as given. */
	public void ration(ArrivalRules.Ration now) {
		ration = now;
		setDirty();
	}

	public List<Past> history() {
		return List.copyOf(history);
	}

	/** A player seen in the overworld at {@code pos} now. */
	public void seen(UUID player, BlockPos pos) {
		Long was = lastSeen.put(player, pos.asLong());
		if (was == null || was != pos.asLong()) {
			setDirty();
		}
	}

	/** Where each player was last seen in the overworld (unmodifiable). */
	public Map<UUID, BlockPos> lastSeen() {
		Map<UUID, BlockPos> out = new LinkedHashMap<>();
		lastSeen.forEach((uuid, pos) -> out.put(uuid, BlockPos.of(pos)));
		return Collections.unmodifiableMap(out);
	}

	/** How often this site's build failed (0 if never). */
	public int failures(String kind, ChunkPos chunk) {
		return failures.getOrDefault(kind + "/" + chunk.pack(), 0);
	}

	/** One more failure of this site's build; returns how many now. */
	public int failed(String kind, ChunkPos chunk) {
		setDirty();
		return failures.merge(kind + "/" + chunk.pack(), 1, Integer::sum);
	}

	/** This site's failures forgotten (it arrived, or was refused for good). */
	public void clearFailures(String kind, ChunkPos chunk) {
		if (failures.remove(kind + "/" + chunk.pack()) != null) {
			setDirty();
		}
	}

	private CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("n", ration.arrivals());
		tag.putDouble("h", ration.lastHour());
		long[][] t = trail.save();
		tag.putLongArray("tk", t[0]);
		tag.putLongArray("th", t[1]);
		if (build != null) {
			tag.put("b", saveBuild(build));
		}
		ListTag past = new ListTag();
		for (Past p : history) {
			CompoundTag e = new CompoundTag();
			e.putString("k", p.kind());
			e.putLong("c", p.chunk().pack());
			e.putDouble("h", p.hour());
			e.putString("y", p.why());
			past.add(e);
		}
		tag.put("l", past);
		ListTag seen = new ListTag();
		lastSeen.forEach((uuid, pos) -> {
			CompoundTag e = new CompoundTag();
			e.putIntArray("u", UUIDUtil.uuidToIntArray(uuid));
			e.putLong("p", pos);
			seen.add(e);
		});
		tag.put("p", seen);
		ListTag failed = new ListTag();
		failures.forEach((key, n) -> {
			CompoundTag e = new CompoundTag();
			e.putString("k", key);
			e.putInt("n", n);
			failed.add(e);
		});
		tag.put("f", failed);
		ListTag set = new ListTag();
		for (Parked p : parked) {
			CompoundTag e = saveBuild(p.build());
			e.putDouble("s", p.since());
			set.add(e);
		}
		tag.put("q", set);
		tag.putBoolean("t", through);
		ListTag go = new ListTag();
		moves.forEach((uuid, box) -> {
			CompoundTag e = new CompoundTag();
			e.putIntArray("u", UUIDUtil.uuidToIntArray(uuid));
			e.putIntArray("b", new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
			go.add(e);
		});
		tag.put("m", go);
		return tag;
	}

	private static CompoundTag saveBuild(Build build) {
		CompoundTag b = new CompoundTag();
		b.putString("k", build.kind());
		b.putLong("c", build.chunk().pack());
		b.putInt("p", build.phase().ordinal());
		b.putLongArray("w", build.written().toLongArray());
		b.putDouble("h", build.hour());
		b.putString("y", build.why());
		return b;
	}

	private static @Nullable Build loadBuild(CompoundTag b) {
		String kind = b.getStringOr("k", "");
		if (kind.isEmpty()) {
			return null;
		}
		return new Build(kind, ChunkPos.unpack(b.getLongOr("c", 0L)), Phase.of(b.getIntOr("p", 0)),
				BitSet.valueOf(b.getLongArray("w").orElse(new long[0])), b.getDoubleOr("h", 0.0), b.getStringOr("y", ""));
	}

	private static ArrivalData load(CompoundTag tag) {
		ArrivalData d = new ArrivalData();
		int n = tag.getIntOr("n", 0);
		// R4-1's in-game time of the last arrival ("d") is no longer read: a day counts on the played clock (FIX-R4-III).
		d.ration = n <= 0 ? ArrivalRules.Ration.NONE : new ArrivalRules.Ration(n, tag.getDoubleOr("h", Double.NaN));
		d.trail = Trail.load(tag.getLongArray("tk").orElse(new long[0]), tag.getLongArray("th").orElse(new long[0]));
		d.build = loadBuild(tag.getCompoundOrEmpty("b"));
		d.through = d.build != null && tag.getBooleanOr("t", false);
		for (Tag t : tag.getListOrEmpty("q")) {
			if (t instanceof CompoundTag e && loadBuild(e) != null) {
				d.parked.add(new Parked(loadBuild(e), e.getDoubleOr("s", Double.NaN)));
			}
		}
		for (Tag t : tag.getListOrEmpty("m")) {
			if (t instanceof CompoundTag e) {
				int[] u = e.getIntArray("u").orElse(new int[0]);
				int[] b = e.getIntArray("b").orElse(new int[0]);
				if (u.length == 4 && b.length == 6) {
					d.moves.put(UUIDUtil.uuidFromIntArray(u), new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]));
				}
			}
		}
		for (Tag t : tag.getListOrEmpty("l")) {
			if (t instanceof CompoundTag e && !e.getStringOr("k", "").isEmpty()) {
				d.history.add(new Past(e.getStringOr("k", ""), ChunkPos.unpack(e.getLongOr("c", 0L)), e.getDoubleOr("h", 0.0), e.getStringOr("y", "")));
			}
		}
		for (Tag t : tag.getListOrEmpty("p")) {
			if (t instanceof CompoundTag e) {
				int[] u = e.getIntArray("u").orElse(new int[0]);
				if (u.length == 4) {
					d.lastSeen.put(UUIDUtil.uuidFromIntArray(u), e.getLongOr("p", 0L));
				}
			}
		}
		for (Tag t : tag.getListOrEmpty("f")) {
			if (t instanceof CompoundTag e && !e.getStringOr("k", "").isEmpty()) {
				d.failures.put(e.getStringOr("k", ""), e.getIntOr("n", 0));
			}
		}
		return d;
	}

	/** Saved and loaded again (tests: what a restart reads back). */
	public ArrivalData reloaded() {
		return load(save());
	}
}
