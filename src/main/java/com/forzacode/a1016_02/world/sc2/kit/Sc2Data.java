package com.forzacode.a1016_02.world.sc2.kit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.forzacode.a1016_02.core.Remains;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * What the second wave's places remember, kept in {@code WorldData} under the optional key {@code sc2}: every known
 * place with how it was started (to rebuild its interior), who has been inside it and what it has answered; each
 * player's last time inside any of them and the answers each one had; what a feature fixed on its first build
 * ({@link Plans}: the line's segments, key {@code plans}; the crumbs' lines, key {@code c}); what worldgen decided for
 * each candidate chunk ({@link Decided}, key {@code d}: 8 bytes a refused candidate, 72 a made one, 80 with round 4's class
 * and hour); each made site's state past pending (round 4, key {@code s}: deferred, built or refused for good, 16 bytes a
 * site). Every field is optional and read leniently, one
 * entry at a time: a save from before loads with nothing, an older jar skips the key, and an entry that cannot be read
 * (a kind this jar does not know) is left out rather than failing the rest. Server thread only; every change marks the
 * data dirty. At most a few hundred bytes per place (D-104: 2 KB).
 */
public final class Sc2Data {
	/** No day yet. */
	public static final long NEVER = Long.MIN_VALUE;

	/** How often an answer happened: the day of the last, how many that day, how many ever. */
	public record Spent(long day, int onDay, int ever) {
		public static final Spent NONE = new Spent(NEVER, 0, 0);

		static final Codec<Spent> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.LONG.optionalFieldOf("d", NEVER).forGetter(Spent::day),
				Codec.INT.optionalFieldOf("n", 0).forGetter(Spent::onDay),
				Codec.INT.optionalFieldOf("e", 0).forGetter(Spent::ever)
		).apply(i, Spent::new));

		/** How many happened on {@code today}. */
		public int on(long today) {
			return day == today ? onDay : 0;
		}

		/** One more, today. */
		public Spent plusOne(long today) {
			return new Spent(today, on(today) + 1, ever + 1);
		}
	}

	/**
	 * One known place.
	 *
	 * @param place    the place
	 * @param kind     its kind's id ({@link Sc2Kind#id})
	 * @param start    how it was started (tied to its shape's version)
	 * @param extra    its shape's {@link Shape#extra}
	 * @param visitors who has been inside, in the order they first were
	 * @param spent    each answer's counts at this place
	 */
	public record Known(Remains.Place place, String kind, Start start, CompoundTag extra, List<UUID> visitors, Map<String, Spent> spent) {
		public Known {
			extra = extra.copy();
			visitors = List.copyOf(visitors);
			spent = Map.copyOf(spent);
			// Always kept with its shape's version (R12-2): its inside and its answers rebuild that version.
			start = Sc2Kind.resolved(kind, start);
		}

		/** A place just recorded: nobody inside yet, nothing answered. */
		public static Known of(Remains.Place place, String kind, Start start, CompoundTag extra) {
			return new Known(place, kind, start, extra, List.of(), Map.of());
		}

		@Override
		public CompoundTag extra() {
			return extra.copy();
		}

		/** The key one start is known by: its level, its kind and its origin. */
		public String key() {
			return keyOf(place.dimension().identifier().toString(), kind, start.origin());
		}

		Known withVisitor(UUID player) {
			List<UUID> more = new ArrayList<>(visitors);
			more.add(player);
			return new Known(place, kind, start, extra, more, spent);
		}

		Known withSpent(String answer, Spent now) {
			Map<String, Spent> more = new HashMap<>(spent);
			more.put(answer, now);
			return new Known(place, kind, start, extra, visitors, more);
		}
	}

	static String keyOf(String dimension, String kind, BlockPos origin) {
		return dimension + "/" + kind + "/" + origin.asLong();
	}

	private static final Codec<Remains.Kind> KIND_CODEC = Codec.STRING.comapFlatMap(name -> {
		try {
			return DataResult.success(Remains.Kind.valueOf(name));
		} catch (IllegalArgumentException e) {
			return DataResult.error(() -> "unknown kind " + name);
		}
	}, Remains.Kind::name);

	static final Codec<Remains.Place> PLACE_CODEC = RecordCodecBuilder.create(i -> i.group(
			KIND_CODEC.fieldOf("kind").forGetter(Remains.Place::kind),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Remains.Place::dimension),
			BoundingBox.CODEC.fieldOf("box").forGetter(Remains.Place::box),
			BlockPos.CODEC.fieldOf("anchor").forGetter(Remains.Place::anchor),
			BlockPos.CODEC.fieldOf("entrance").forGetter(Remains.Place::entrance),
			Direction.CODEC.fieldOf("facing").forGetter(Remains.Place::entranceFacing),
			BlockPos.CODEC.optionalFieldOf("apex").forGetter(Remains.Place::apex),
			Codec.LONG.optionalFieldOf("seed", 0L).forGetter(Remains.Place::seed),
			Codec.INT.optionalFieldOf("variant", 0).forGetter(Remains.Place::variant)
	).apply(i, Remains.Place::new));

	static final Codec<Start> START_CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("origin").forGetter(Start::origin),
			Direction.CODEC.optionalFieldOf("facing", Direction.NORTH).forGetter(Start::facing),
			Codec.INT.optionalFieldOf("variant", 0).forGetter(Start::variant),
			Codec.LONG.optionalFieldOf("seed", 0L).forGetter(Start::seed),
			Codec.INT.optionalFieldOf("g", Start.FIRST).forGetter(start -> start.versionOr(Start.FIRST))
	).apply(i, Start::new));

	static final Codec<Known> KNOWN_CODEC = RecordCodecBuilder.create(i -> i.group(
			PLACE_CODEC.fieldOf("place").forGetter(Known::place),
			Codec.STRING.fieldOf("kind").forGetter(Known::kind),
			START_CODEC.fieldOf("start").forGetter(Known::start),
			CompoundTag.CODEC.optionalFieldOf("extra", new CompoundTag()).forGetter(Known::extra),
			UUIDUtil.CODEC.listOf().lenientOptionalFieldOf("visitors", List.of()).forGetter(Known::visitors),
			Codec.unboundedMap(Codec.STRING, Spent.CODEC).lenientOptionalFieldOf("spent", Map.of()).forGetter(Known::spent)
	).apply(i, Known::new));

	private record PlayerMarks(UUID player, long trespass, Map<String, Spent> spent) {
		static final Codec<PlayerMarks> CODEC = RecordCodecBuilder.create(i -> i.group(
				UUIDUtil.CODEC.fieldOf("player").forGetter(PlayerMarks::player),
				Codec.LONG.optionalFieldOf("trespass", -1L).forGetter(PlayerMarks::trespass),
				Codec.unboundedMap(Codec.STRING, Spent.CODEC).lenientOptionalFieldOf("spent", Map.of()).forGetter(PlayerMarks::spent)
		).apply(i, PlayerMarks::new));
	}

	/** A list read one entry at a time: an entry that cannot be read is left out. */
	static <T> Codec<List<T>> lenientList(Codec<T> element) {
		return Codec.list(Codec.PASSTHROUGH).xmap(
				all -> all.stream().map(d -> element.parse(d).result()).flatMap(Optional::stream).toList(),
				list -> list.stream().<Dynamic<?>>map(e -> new Dynamic<>(NbtOps.INSTANCE, element.encodeStart(NbtOps.INSTANCE, e).getOrThrow())).toList());
	}

	public static final Codec<Sc2Data> CODEC = RecordCodecBuilder.create(i -> i.group(
			lenientList(KNOWN_CODEC).lenientOptionalFieldOf("places", List.of()).forGetter(d -> List.copyOf(d.places.values())),
			lenientList(PlayerMarks.CODEC).lenientOptionalFieldOf("players", List.of()).forGetter(Sc2Data::playerMarks),
			Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC).lenientOptionalFieldOf("plans", Map.of()).forGetter(Sc2Data::plans),
			Codec.unboundedMap(Codec.STRING, Codec.LONG_STREAM.xmap(java.util.stream.LongStream::toArray, java.util.Arrays::stream))
					.lenientOptionalFieldOf("d", Map.of()).forGetter(Sc2Data::decidedArrays),
			Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC).lenientOptionalFieldOf("c", Map.of()).forGetter(Sc2Data::lines),
			Codec.unboundedMap(Codec.STRING, Codec.LONG_STREAM.xmap(java.util.stream.LongStream::toArray, java.util.Arrays::stream))
					.lenientOptionalFieldOf("s", Map.of()).forGetter(Sc2Data::stateArrays),
			Codec.unboundedMap(Codec.STRING, Codec.LONG_STREAM.xmap(java.util.stream.LongStream::toArray, java.util.Arrays::stream))
					.lenientOptionalFieldOf("a", Map.of()).forGetter(Sc2Data::advancedArrays)
	).apply(i, Sc2Data::new));

	private final Map<String, Known> places = new LinkedHashMap<>();
	private final Map<Remains.Place, String> keys = new HashMap<>();
	private final Map<UUID, Long> trespass = new HashMap<>();
	private final Map<UUID, Map<String, Spent>> playerSpent = new HashMap<>();
	/** What features fixed on their first build in this world ({@link Plans}), by key. */
	private final Map<String, CompoundTag> plans = new LinkedHashMap<>();
	/** The crumbs' lines fixed on their first build ({@link Plans#fixLine}), by key (saved under {@code c}). */
	private final Map<String, CompoundTag> lines = new LinkedHashMap<>();
	/** {@link Decided}'s records by group (a kind's refused chunks, or its made records), each a run of longs. */
	private final Map<String, it.unimi.dsi.fastutil.longs.LongArrayList> decided = new LinkedHashMap<>();
	/** Each made site's state past pending, by kind: its candidate chunk to the state's code ({@code Sites.State#code}). */
	private final Map<String, it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap> states = new LinkedHashMap<>();
	/** Each deferred site's advanced arrival hour (R4-1, D-130's advance), by kind: its candidate chunk to the hour. */
	private final Map<String, it.unimi.dsi.fastutil.longs.Long2DoubleLinkedOpenHashMap> advanced = new LinkedHashMap<>();
	private int placesVersion;
	private Runnable dirty = () -> {
	};

	/** Nothing known yet (tests use this too). */
	public Sc2Data() {
	}

	private Sc2Data(List<Known> places, List<PlayerMarks> players, Map<String, CompoundTag> plans, Map<String, long[]> decided,
			Map<String, CompoundTag> lines, Map<String, long[]> states, Map<String, long[]> advanced) {
		places.forEach(this::put);
		advanced.forEach((kind, pairs) -> {
			for (int i = 0; i + 1 < pairs.length; i += 2) {
				this.advanced.computeIfAbsent(kind, k -> new it.unimi.dsi.fastutil.longs.Long2DoubleLinkedOpenHashMap()).put(pairs[i],
						Double.longBitsToDouble(pairs[i + 1]));
			}
		});
		states.forEach((kind, pairs) -> {
			for (int i = 0; i + 1 < pairs.length; i += 2) {
				this.states.computeIfAbsent(kind, k -> new it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap()).put(pairs[i], (int) pairs[i + 1]);
			}
		});
		plans.forEach((key, tag) -> this.plans.put(key, tag.copy()));
		lines.forEach((key, tag) -> this.lines.put(key, tag.copy()));
		decided.forEach((key, longs) -> this.decided.put(key, new it.unimi.dsi.fastutil.longs.LongArrayList(longs)));
		for (PlayerMarks marks : players) {
			if (marks.trespass() >= 0) {
				trespass.put(marks.player(), marks.trespass());
			}
			if (!marks.spent().isEmpty()) {
				playerSpent.put(marks.player(), new HashMap<>(marks.spent()));
			}
		}
	}

	private List<PlayerMarks> playerMarks() {
		Set<UUID> players = new LinkedHashSet<>(trespass.keySet());
		players.addAll(playerSpent.keySet());
		List<PlayerMarks> out = new ArrayList<>();
		for (UUID player : players) {
			out.add(new PlayerMarks(player, trespass.getOrDefault(player, -1L), playerSpent.getOrDefault(player, Map.of())));
		}
		return out;
	}

	private void put(Known known) {
		String key = known.key();
		Known before = places.put(key, known);
		if (before != null) {
			keys.remove(before.place());
		}
		keys.put(known.place(), key);
	}

	/** Called by {@code WorldData}: what marks it dirty. */
	public void onChange(Runnable markDirty) {
		this.dirty = markDirty;
	}

	/** True if nothing is remembered (the key is then not written). */
	public boolean isEmpty() {
		return places.isEmpty() && trespass.isEmpty() && playerSpent.isEmpty() && plans.isEmpty() && decided.isEmpty() && lines.isEmpty()
				&& states.isEmpty() && advanced.isEmpty();
	}

	/** Each site's saved state by kind, as pairs of a candidate chunk and its state's code (a copy each). */
	private Map<String, long[]> stateArrays() {
		Map<String, long[]> out = new LinkedHashMap<>();
		states.forEach((kind, map) -> {
			long[] pairs = new long[map.size() * 2];
			int i = 0;
			for (it.unimi.dsi.fastutil.longs.Long2IntMap.Entry e : map.long2IntEntrySet()) {
				pairs[i++] = e.getLongKey();
				pairs[i++] = e.getIntValue();
			}
			out.put(kind, pairs);
		});
		return out;
	}

	/** Each site's saved state ({@link Decided}'s, round 4): by kind, its candidate chunk ({@code ChunkPos#pack}) to its code. */
	public Map<String, Map<Long, Integer>> siteStates() {
		Map<String, Map<Long, Integer>> out = new LinkedHashMap<>();
		states.forEach((kind, map) -> out.put(kind, new LinkedHashMap<>(map)));
		return out;
	}

	/** Keeps a site's state (its code; a later one replaces it). */
	public void siteState(String kind, long chunk, int code) {
		it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap map = states.computeIfAbsent(kind, k -> new it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap());
		boolean had = map.containsKey(chunk);
		int before = map.put(chunk, code);
		if (!had || before != code) {
			dirty.run();
		}
	}

	/** Each deferred site's advanced hour by kind, as pairs of a candidate chunk and the hour's bits (a copy each). */
	private Map<String, long[]> advancedArrays() {
		Map<String, long[]> out = new LinkedHashMap<>();
		advanced.forEach((kind, map) -> {
			long[] pairs = new long[map.size() * 2];
			int i = 0;
			for (it.unimi.dsi.fastutil.longs.Long2DoubleMap.Entry e : map.long2DoubleEntrySet()) {
				pairs[i++] = e.getLongKey();
				pairs[i++] = Double.doubleToLongBits(e.getDoubleValue());
			}
			out.put(kind, pairs);
		});
		return out;
	}

	/** Each deferred site's advanced arrival hour ({@link Decided#advance}, R4-1): by kind, its candidate chunk to the hour. */
	public Map<String, Map<Long, Double>> advancedHours() {
		Map<String, Map<Long, Double>> out = new LinkedHashMap<>();
		advanced.forEach((kind, map) -> out.put(kind, new LinkedHashMap<>(map)));
		return out;
	}

	/** Keeps a site's advanced arrival hour (a later one replaces it). */
	public void advancedHour(String kind, long chunk, double hour) {
		it.unimi.dsi.fastutil.longs.Long2DoubleLinkedOpenHashMap map = advanced.computeIfAbsent(kind, k -> new it.unimi.dsi.fastutil.longs.Long2DoubleLinkedOpenHashMap());
		boolean had = map.containsKey(chunk);
		double before = map.put(chunk, hour);
		if (!had || before != hour) {
			dirty.run();
		}
	}

	/** {@link Decided}'s records by group, each a copy (its own format). */
	public Map<String, long[]> decidedArrays() {
		Map<String, long[]> out = new LinkedHashMap<>();
		decided.forEach((key, longs) -> out.put(key, longs.toLongArray()));
		return out;
	}

	/** Appends one {@link Decided} record (its longs) to a group. */
	public void decide(String group, long[] record) {
		decided.computeIfAbsent(group, k -> new it.unimi.dsi.fastutil.longs.LongArrayList()).addElements(
				decided.get(group).size(), record);
		dirty.run();
	}

	/** Every crumb line fixed by key (a copy). */
	public Map<String, CompoundTag> lines() {
		Map<String, CompoundTag> out = new LinkedHashMap<>();
		lines.forEach((key, tag) -> out.put(key, tag.copy()));
		return out;
	}

	/** Keeps a crumb line fixed under {@code key}; false (nothing changes) if one is kept there already: the first stays. */
	public boolean fixLine(String key, CompoundTag line) {
		if (lines.containsKey(key)) {
			return false;
		}
		lines.put(key, line.copy());
		dirty.run();
		return true;
	}

	/** Every fixed plan by key (a copy). */
	public Map<String, CompoundTag> plans() {
		Map<String, CompoundTag> out = new LinkedHashMap<>();
		plans.forEach((key, tag) -> out.put(key, tag.copy()));
		return out;
	}

	/** Keeps a plan fixed under {@code key}; false (nothing changes) if one is kept there already: the first stays. */
	public boolean fixPlan(String key, CompoundTag plan) {
		if (plans.containsKey(key)) {
			return false;
		}
		plans.put(key, plan.copy());
		dirty.run();
		return true;
	}

	/** Raised each time a place is added: indexes rebuild when it changes. */
	public int placesVersion() {
		return placesVersion;
	}

	/** Every known place, oldest first (unmodifiable). */
	public List<Known> places() {
		return Collections.unmodifiableList(new ArrayList<>(places.values()));
	}

	/** The record of this place, if known. */
	public Optional<Known> known(Remains.Place place) {
		String key = keys.get(place);
		return key == null ? Optional.empty() : Optional.ofNullable(places.get(key));
	}

	/** Adds a place; false (nothing changes) if a place with the same level, kind and origin is known. */
	public boolean add(Known known) {
		if (places.containsKey(known.key())) {
			return false;
		}
		put(known);
		placesVersion++;
		dirty.run();
		return true;
	}

	/** Tests: forgets a known place (its record, visits and spending with it); false if it was not known. */
	public boolean forget(Remains.Place place) {
		String key = keys.remove(place);
		if (key == null) {
			return false;
		}
		places.remove(key);
		placesVersion++;
		dirty.run();
		return true;
	}

	/** True if this player has been inside this place. */
	public boolean visited(UUID player, Remains.Place place) {
		return known(place).map(k -> k.visitors().contains(player)).orElse(false);
	}

	/** Remembers that this player was inside this place (once). */
	public void visit(UUID player, Remains.Place place) {
		known(place).filter(k -> !k.visitors().contains(player)).ifPresent(k -> {
			put(k.withVisitor(player));
			dirty.run();
		});
	}

	/** The game time this player was last inside any place, -1 if never. */
	public long trespassedAt(UUID player) {
		return trespass.getOrDefault(player, -1L);
	}

	public void trespass(UUID player, long gameTime) {
		Long before = trespass.put(player, gameTime);
		if (before == null || before != gameTime) {
			dirty.run();
		}
	}

	/** This answer's counts at this place. */
	public Spent spent(Remains.Place place, String answer) {
		return known(place).map(k -> k.spent().getOrDefault(answer, Spent.NONE)).orElse(Spent.NONE);
	}

	/** This answer's counts for this player (anywhere). */
	public Spent spent(UUID player, String answer) {
		return playerSpent.getOrDefault(player, Map.of()).getOrDefault(answer, Spent.NONE);
	}

	/** One more of this answer, today, at this place and for each of these players. */
	public void spend(Remains.Place place, String answer, List<UUID> players, long today) {
		known(place).ifPresent(k -> put(k.withSpent(answer, k.spent().getOrDefault(answer, Spent.NONE).plusOne(today))));
		for (UUID player : players) {
			Map<String, Spent> mine = playerSpent.computeIfAbsent(player, p -> new HashMap<>());
			mine.put(answer, mine.getOrDefault(answer, Spent.NONE).plusOne(today));
		}
		dirty.run();
	}
}
