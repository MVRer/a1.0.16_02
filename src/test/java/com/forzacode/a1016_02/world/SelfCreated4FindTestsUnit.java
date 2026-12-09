package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.testing.Sweep;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.s16.PyramidShape;
import com.forzacode.a1016_02.world.sc2.s17.S17;
import com.forzacode.a1016_02.world.sc2.s18.HollowShape;
import com.forzacode.a1016_02.world.sc2.s19.LineShape;
import com.forzacode.a1016_02.world.sc2.s20.FloorShape;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.junit.jupiter.api.Test;

/**
 * R4-0's rules as plain functions (docs/SELF_CREATED_2_R4.md): the arrival hour's formula (D-128, D-129), the size
 * classes of every kind and size and their distances, the clock (D-126), and a site's states ("A site's states") through
 * {@link Decided}'s API, saved and loaded. Worldgen's own path is {@link SelfCreated4FindTests}'.
 */
class SelfCreated4FindTestsUnit {
	private static final Sc34Config C = new Sc34Config();

	/**
	 * The hour of a site: earliest + 29 (0.2 r + 0.8 n); the near ones last; the last of each class at 31 to 43. The spread
	 * was 26 (0.65 / 0.35, the last at 28 to 40) until R4-1 moved it to 12 (ruling 3), then 29 with D-129's share at 0.8
	 * after wave 2 (F3 re-targeted; docs "Fixed after wave 2").
	 */
	@Test
	void theArrivalHourIsTheFormula() {
		for (SizeClass size : SizeClass.values()) {
			double near = C.minDistance(size);
			double far = C.bandFar(size);
			assertTrue(Sites.nearness(C, size, near) == 1.0 && Sites.nearness(C, size, far) == 0.0 && Sites.nearness(C, size, far + 500) == 0.0,
					size + ": nearness at the band's edges");
			assertTrue(Math.abs(Sites.nearness(C, size, (near + far) / 2) - 0.5) < 1e-9, size + ": nearness at the middle");
			Sweep.longs(0x34A0L + size.ordinal(), 400, seed -> {
				double r = Sites.hash(seed);
				assertTrue(r >= 0 && r < 1, "the hash out of [0, 1): " + r);
				for (double d : new double[] {near, (near + far) / 2, far, far + 1000}) {
					double n = Sites.nearness(C, size, d);
					double expected = C.earliestHours(size) + 29.0 * (0.2 * r + 0.8 * n);
					double a = Sites.hour(C, size, seed, d);
					assertTrue(Math.abs(a - expected) < 1e-9, size + " at " + d + ": " + a + " not " + expected);
					assertTrue(a >= C.earliestHours(size) && a <= C.earliestHours(size) + 29.0, size + ": out of its hours: " + a);
				}
				// It comes closer: the nearer, the later (D-129).
				assertTrue(Sites.hour(C, size, seed, near) > Sites.hour(C, size, seed, far), size + ": the near one not later");
			});
		}
		assertTrue(C.earliestHours(SizeClass.SMALL) + C.spreadHours == 31 && C.earliestHours(SizeClass.HUGE) + C.spreadHours == 43,
				"the last hours are not 31 to 43");
		// The classes' earliest hours rise with the class (D-128).
		assertTrue(C.earliestHours(SizeClass.SMALL) < C.earliestHours(SizeClass.MEDIUM) && C.earliestHours(SizeClass.MEDIUM) < C.earliestHours(SizeClass.LARGE)
				&& C.earliestHours(SizeClass.LARGE) < C.earliestHours(SizeClass.HUGE), "the earliest hours do not rise with the class");
		// The hash spreads (about half under 0.5 over many seeds).
		int under = 0;
		for (long seed = 0; seed < 2000; seed++) {
			under += Sites.hash(seed * 7919L) < 0.5 ? 1 : 0;
		}
		assertTrue(under > 900 && under < 1100, "the hash is not spread: " + under + " of 2000 under 0.5");
	}

	/** Each class stands from its distance (to the spawn and the origin, from the box's nearest point) and not before. */
	@Test
	void theClassesKeepTheirDistances() {
		assertTrue(Sites.largest(C, 599.9) == null, "a place within 600");
		assertTrue(Sites.largest(C, 600) == SizeClass.SMALL && Sites.largest(C, 999) == SizeClass.SMALL, "small from 600");
		assertTrue(Sites.largest(C, 1000) == SizeClass.MEDIUM && Sites.largest(C, 1799) == SizeClass.MEDIUM, "medium from 1000");
		assertTrue(Sites.largest(C, 1800) == SizeClass.LARGE && Sites.largest(C, 2999) == SizeClass.LARGE, "large from 1800");
		assertTrue(Sites.largest(C, 3000) == SizeClass.HUGE && Sites.largest(C, 90_000) == SizeClass.HUGE, "huge from 3000");
		BoundingBox box = new BoundingBox(1100, 0, -20, 1200, 10, 20);
		assertTrue(Sites.distance(box, 0, 0) == 1100 && Sites.distance(box, 1150, 0) == 0, "the box's nearest point");
		// The nearer of the spawn and the origin.
		assertTrue(Sites.distance(box, new BlockPos(500, 64, 0)) == 600 && Sites.distance(box, new BlockPos(-500, 64, 0)) == 1100, "spawn or origin");
		assertTrue(Sites.largestAround(C, BlockPos.ZERO, 1150, 0, 160) == SizeClass.SMALL, "a siting's reach round its centre");
		assertTrue(SizeClass.SMALL.within(SizeClass.MEDIUM) && !SizeClass.LARGE.within(SizeClass.MEDIUM) && !SizeClass.SMALL.within(null), "within");
		for (SizeClass size : SizeClass.values()) {
			assertTrue(SizeClass.ofCode(SizeClass.code(size)) == size, "saved class " + size);
		}
		assertTrue(SizeClass.ofCode(0) == null && SizeClass.ofCode(9) == null, "no class");
	}

	/**
	 * Every changed default has its step: an installed config still at round 3's numbers takes round 4's, and a value
	 * changed by hand is kept (keepOrNew).
	 */
	@Test
	void roundThreesDistancesUpgradeAndHandEditsStay() {
		com.forzacode.a1016_02.world.sc2.s16.Sc16Config c16 = new com.forzacode.a1016_02.world.sc2.s16.Sc16Config();
		c16.version = 4;
		c16.minOriginDistance = 352;
		com.forzacode.a1016_02.world.sc2.s17.Sc17Config c17 = new com.forzacode.a1016_02.world.sc2.s17.Sc17Config();
		c17.version = 2;
		c17.minOriginDistance = 384;
		com.forzacode.a1016_02.world.sc2.s18.Sc18Config c18 = new com.forzacode.a1016_02.world.sc2.s18.Sc18Config();
		c18.version = 3;
		c18.minOriginDistance = 416;
		com.forzacode.a1016_02.world.sc2.s20.Sc20Config c20 = new com.forzacode.a1016_02.world.sc2.s20.Sc20Config();
		c20.version = 4;
		c20.minOriginDistance = 416;
		com.forzacode.a1016_02.world.sc2.s19.Sc19Config c19 = new com.forzacode.a1016_02.world.sc2.s19.Sc19Config();
		c19.version = 2;
		c19.startMin = 512;
		for (com.forzacode.a1016_02.core.ModConfig.Versioned c : List.of(c16, c17, c18, c20, c19)) {
			assertTrue(c.upgrade(), "no step for " + c.getClass().getSimpleName());
		}
		assertTrue(c16.minOriginDistance == 600 && c17.minOriginDistance == 1000 && c18.minOriginDistance == 1000 && c20.minOriginDistance == 600
				&& c19.startMin == 2048, "round 3's distances not moved: " + c16.minOriginDistance + " " + c17.minOriginDistance + " "
						+ c18.minOriginDistance + " " + c20.minOriginDistance + " " + c19.startMin);
		assertTrue(c16.version == 5 && c17.version == 3 && c18.version == 4 && c20.version == 5 && c19.version == 4, "versions");
		// sc19 b after wave 1: R4-0's 1 800 moves to 2 048; a hand edit stays.
		com.forzacode.a1016_02.world.sc2.s19.Sc19Config r40 = new com.forzacode.a1016_02.world.sc2.s19.Sc19Config();
		r40.version = 3;
		r40.startMin = 1800;
		com.forzacode.a1016_02.world.sc2.s19.Sc19Config edited = new com.forzacode.a1016_02.world.sc2.s19.Sc19Config();
		edited.version = 3;
		edited.startMin = 1900;
		assertTrue(r40.upgrade() && r40.startMin == 2048 && r40.version == 4 && edited.upgrade() && edited.startMin == 1900 && !r40.upgrade(),
				"sc19 3 to 4: " + r40.startMin + ", edited " + edited.startMin);
		com.forzacode.a1016_02.world.sc2.s17.Sc17Config mine = new com.forzacode.a1016_02.world.sc2.s17.Sc17Config();
		mine.version = 2;
		mine.minOriginDistance = 450;
		mine.upgrade();
		assertTrue(mine.minOriginDistance == 450, "a hand edit was replaced: " + mine.minOriginDistance);
		Sc34Config fresh = new Sc34Config();
		assertTrue(fresh.upgrade() && fresh.version == Sc34Config.CURRENT && !fresh.upgrade(), "sc34's version");
	}

	/**
	 * F5 as ruled after wave 1 ({@link SelfCreated4FindTests#f5}): the share of a class's sites within 1 500 of the spawn
	 * falls from small to huge, zero for large and huge; the medians are not held (a nearer large median passes).
	 */
	@Test
	void f5IsTheShareNearHomeFallingWithTheClass() {
		Map<SizeClass, List<Double>> ok = Map.of(SizeClass.SMALL, List.of(700.0, 1_200.0, 2_000.0), SizeClass.MEDIUM, List.of(1_100.0, 2_500.0, 3_000.0, 3_500.0),
				SizeClass.LARGE, List.of(1_900.0, 2_100.0), SizeClass.HUGE, List.of(3_100.0));
		assertTrue(SelfCreated4FindTests.f5(ok).isEmpty(), "a falling share refused: " + SelfCreated4FindTests.f5(ok));
		assertTrue(SelfCreated4FindTests.share(List.of(1_500.0, 1_501.0)) == 0.5 && Double.isNaN(SelfCreated4FindTests.share(List.of())), "the share");
		Map<SizeClass, List<Double>> rising = Map.of(SizeClass.SMALL, List.of(700.0, 2_000.0, 2_100.0), SizeClass.MEDIUM, List.of(1_100.0, 1_200.0));
		assertTrue(SelfCreated4FindTests.f5(rising).size() == 1, "a rising share passed");
		Map<SizeClass, List<Double>> flat = Map.of(SizeClass.SMALL, List.of(700.0, 2_000.0), SizeClass.MEDIUM, List.of(1_100.0, 2_000.0));
		assertTrue(SelfCreated4FindTests.f5(flat).size() == 1, "an even share above zero passed");
		Map<SizeClass, List<Double>> largeNear = Map.of(SizeClass.SMALL, List.of(700.0), SizeClass.LARGE, List.of(1_400.0, 2_000.0, 2_200.0, 2_400.0));
		assertTrue(!SelfCreated4FindTests.f5(largeNear).isEmpty(), "a large site within 1 500 passed");
	}

	/** D-128's table: every kind and size has its class. */
	@Test
	void everyKindAndSizeHasItsClass() {
		SizeClass[] land = {SizeClass.SMALL, SizeClass.MEDIUM, SizeClass.LARGE, SizeClass.HUGE};
		SizeClass[] sea = {SizeClass.MEDIUM, SizeClass.MEDIUM, SizeClass.LARGE, SizeClass.HUGE};
		for (int size = 0; size < PyramidShape.BASES.length; size++) {
			assertTrue(PyramidShape.sizeClass(size, false) == land[size], "16 at " + PyramidShape.BASES[size] + ": " + PyramidShape.sizeClass(size, false));
			assertTrue(PyramidShape.sizeClass(size, true) == sea[size], "16d at " + PyramidShape.BASES[size] + ": " + PyramidShape.sizeClass(size, true));
		}
		assertTrue(FloorShape.sizeClass(64) == SizeClass.SMALL && FloorShape.sizeClass(96) == SizeClass.MEDIUM && FloorShape.sizeClass(128) == SizeClass.MEDIUM
				&& FloorShape.sizeClass(192) == SizeClass.LARGE, "20's sides");
		assertTrue(S17.sizeClass(1) == SizeClass.SMALL && S17.sizeClass(2) == SizeClass.SMALL && S17.sizeClass(3) == SizeClass.MEDIUM
				&& S17.sizeClass(S17.KIND.version()) == SizeClass.MEDIUM, "17: the notch form small, the well medium");
		assertTrue(HollowShape.SIZE_CLASS == SizeClass.MEDIUM && LineShape.SIZE_CLASS == SizeClass.LARGE, "18 medium, 19 large");
	}

	/** D-126: the clock opens at Traces and 2.0 played hours; a snapshot without round 4's rules is always due. */
	@Test
	void theClockOpensAtTracesAndTwoHours() {
		assertTrue(!Sites.open(C, Stage.ALONE, 100) && !Sites.open(C, Stage.TRACES, 1.999) && Sites.open(C, Stage.TRACES, 2.0)
				&& Sites.open(C, Stage.REMOVAL, 50), "the clock's gate");
		assertTrue(Sites.hoursOf(72_000, 72_000) == 1.0 && Sites.hoursOf(3_600, 1_200) == 3.0, "play ticks as hours");
		Snapshot old = new Snapshot(true, Stage.ALONE, BlockPos.ZERO, 1L, 2L, Map.of());
		assertTrue(!old.ruled() && old.clockOpen() && old.due(1_000), "a snapshot without the rules is not always due");
		Snapshot ruled = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, Map.of(), true, 5.0, C);
		assertTrue(ruled.ruled() && ruled.clockOpen() && ruled.due(5.0) && !ruled.due(5.01) && !ruled.withHours(1.0).due(0.5)
				&& !ruled.withStage(Stage.ALONE).due(0.5), "due");
		assertTrue(Sites.atGeneration(C, SizeClass.SMALL, 3.0, true, 3.0) == Sites.State.BUILT
				&& Sites.atGeneration(C, SizeClass.MEDIUM, 3.0, true, 2.9) == Sites.State.DEFERRED
				&& Sites.atGeneration(C, SizeClass.MEDIUM, 3.0, false, 9.0) == Sites.State.DEFERRED
				&& Sites.atGeneration(C, SizeClass.LARGE, 9.0, true, 8.0) == Sites.State.DEFERRED
				&& Sites.atGeneration(C, SizeClass.HUGE, 9.0, false, 99.0) == Sites.State.REFUSED, "the transition");
		// R4-1, ruling 9: large may arrive (h, true since sc34 version 2), huge never, whatever h says.
		Sc34Config shut = new Sc34Config();
		shut.largeMayArrive = false;
		assertTrue(Sites.atGeneration(shut, SizeClass.LARGE, 9.0, true, 8.0) == Sites.State.REFUSED
				&& Sites.atGeneration(shut, SizeClass.MEDIUM, 9.0, true, 8.0) == Sites.State.DEFERRED, "h off");
		assertTrue(Sites.atGeneration(C, SizeClass.HUGE, 20, true, 8.0) == Sites.State.REFUSED && !Sites.mayArrive(C, SizeClass.HUGE)
				&& Sites.mayArrive(C, SizeClass.LARGE) && Sites.mayArrive(shut, SizeClass.SMALL), "huge is worldgen-only");
		Sc34Config v1 = new Sc34Config();
		v1.version = 1;
		v1.largeMayArrive = false;
		Sc34Config edited = new Sc34Config();
		edited.version = 1;
		edited.largeMayArrive = true;
		edited.spreadHours = 20.0;
		assertTrue(v1.upgrade() && v1.largeMayArrive && v1.version == Sc34Config.CURRENT && edited.upgrade() && edited.largeMayArrive,
				"sc34 1 to 2: h's default");
		v1.version = 1;
		v1.spreadHours = 26.0;
		assertTrue(v1.upgrade() && v1.spreadHours == 29.0 && edited.spreadHours == 20.0, "sc34 1 to 3: the spread's default (F3), a hand edit kept");
		// 2 to 3 (after wave 2): the hours' table and the first arrival's window for F3 as re-targeted; hand edits kept.
		Sc34Config v2 = new Sc34Config();
		v2.version = 2;
		v2.earliestHours = new double[] {2.0, 4.0, 8.0, 14.0};
		v2.spreadHours = 12.0;
		v2.hashShare = 0.65;
		v2.nearShare = 0.35;
		v2.staleHours = 4.0;
		v2.firstArrival = new double[] {2.5, 4.0};
		Sc34Config mine = new Sc34Config();
		mine.version = 2;
		mine.earliestHours = new double[] {2.0, 5.0, 8.0, 14.0};
		mine.spreadHours = 18.0;
		mine.staleHours = 6.0;
		mine.firstArrival = new double[] {3.0, 4.0};
		assertTrue(v2.upgrade() && v2.version == Sc34Config.CURRENT && java.util.Arrays.equals(v2.earliestHours, new double[] {2.0, 2.5, 8.0, 14.0}) && v2.spreadHours == 29.0
				&& v2.hashShare == 0.2 && v2.nearShare == 0.8 && v2.staleHours == 3.0 && java.util.Arrays.equals(v2.firstArrival, new double[] {2.5, 3.5}),
				"sc34 2 to 3: the new defaults");
		assertTrue(mine.upgrade() && mine.earliestHours[1] == 5.0 && mine.earliestHours[0] == 2.0 && mine.spreadHours == 18.0 && mine.staleHours == 6.0
				&& mine.firstArrival[0] == 3.0 && mine.firstArrival[1] == 3.5, "sc34 2 to 3: a hand edit kept (element by element: the window's end left at 4 moves)");
	}

	/**
	 * Ruling 7 after wave 1 ({@link Decided#refuseStale}): a decision kept before round 4 at a chunk the placements no longer
	 * pick, whose start chunk never generated, is refused for good at load: never visible, never existing, no start if its
	 * chunk is ever made, saved so; one still picked, one whose start chunk generated, and round 4's own stay as they were.
	 */
	@Test
	void anOldDecisionThatWillNeverStandIsRefusedForGoodAtLoad() {
		Mc.boot();
		Plans.load(new Sc2Data());
		try {
			ChunkPos stale = new ChunkPos(300, 0);
			ChunkPos generated = new ChunkPos(310, 0);
			ChunkPos picked = new ChunkPos(320, 0);
			ChunkPos ruled = new ChunkPos(330, 0);
			Decided.Decision ds = old(site("u7", stale, 21L, SizeClass.SMALL, 0.0));
			Decided.Decision dg = old(site("u7", generated, 22L, SizeClass.SMALL, 0.0));
			Decided.Decision dp = old(site("u7", picked, 23L, SizeClass.SMALL, 0.0));
			Decided.Decision dr = site("u7", ruled, 24L, SizeClass.SMALL, 3.0);
			for (Decided.Decision x : List.of(ds, dg, dp, dr)) {
				Decided.put(x);
			}
			assertTrue(Decided.exists("u7", stale) && Decided.made().size() == 3, "an old decision not shown before the rule");
			int refused = Decided.refuseStale(d -> d.chunk().equals(picked), d -> d.chunk().equals(generated));
			assertTrue(refused == 1 && Decided.state("u7", stale) == Sites.State.REFUSED && !Decided.visible(ds) && !Decided.exists("u7", stale)
					&& Decided.made().stream().noneMatch(d -> d.chunk().equals(stale)), "the stale one not refused: " + refused + " " + Decided.state("u7", stale));
			Snapshot open = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, Map.of(), true, 50.0, C);
			assertTrue(Decided.atGeneration(ds, open, true) == Sites.State.REFUSED, "a refused old one would be built");
			assertTrue(Decided.exists("u7", generated) && Decided.exists("u7", picked) && Decided.state("u7", ruled) == Sites.State.PENDING
					&& Decided.atGeneration(dg, open, true) == Sites.State.BUILT, "the rule touched one that may stand");
			// The placements no longer pick the other one either: refused too; round 4's and the refused one untouched.
			assertTrue(Decided.refuseStale(d -> false, d -> d.chunk().equals(generated)) == 1 && Decided.state("u7", picked) == Sites.State.REFUSED
					&& Decided.state("u7", ruled) == Sites.State.PENDING, "round 4's decision or a refused one touched again");
			// Saved and loaded: still refused for good, never existing; the generated one still there.
			Sc2Data data = new Sc2Data();
			Plans.drain(data);
			Tag saved = Sc2Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
			Plans.load(Sc2Data.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
			assertTrue(Decided.state("u7", stale) == Sites.State.REFUSED && !Decided.exists("u7", stale) && !Decided.exists("u7", picked)
					&& Decided.exists("u7", generated) && Decided.state("u7", ruled) == Sites.State.PENDING, "not kept over a load");
			assertTrue(Decided.refuseStale(d -> false, d -> d.chunk().equals(generated)) == 0, "refused again after a load");
		} finally {
			Plans.clear();
		}
	}

	/** The same site as decided before round 4 (no class, no hour). */
	private static Decided.Decision old(Decided.Decision d) {
		return new Decided.Decision(d.kind(), d.chunk(), d.start(), d.box(), d.anchor(), d.entrance(), d.facing(), d.sign(), d.probeY(), "made");
	}

	private static Decided.Decision site(String kind, ChunkPos chunk, long seed, SizeClass size, double arrival) {
		BlockPos at = new BlockPos(chunk.getMinBlockX() + 4, 70, chunk.getMinBlockZ() + 4);
		BoundingBox box = new BoundingBox(at.getX() - 8, 60, at.getZ() - 8, at.getX() + 8, 80, at.getZ() + 8);
		Start start = new Start(at, Direction.NORTH, 3, seed, 2);
		return new Decided.Decision(kind, chunk, start, box, at, at.north(8), Direction.NORTH, at.north(8), 64, "made", size, arrival);
	}

	/**
	 * "A site's states" through {@link Decided}'s API: a made site is pending and invisible until its start chunk
	 * generates; then built (its hour come, the clock open) or deferred (or refused for good if large), once: a later
	 * generation keeps the first answer; an arrival builds a deferred one or refuses it for good; a decision kept before
	 * round 4 is visible and built; the states, classes and hours are saved and loaded.
	 */
	@Test
	void aSiteMovesThroughItsStatesOnceAndKeepsThem() {
		Mc.boot();
		Sc2Data empty = new Sc2Data();
		Plans.load(empty);
		try {
			Snapshot shut = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, Map.of(), true, 1.0, C);
			Snapshot open = shut.withHours(50.0);
			ChunkPos a = new ChunkPos(100, 0);
			ChunkPos b = new ChunkPos(110, 0);
			ChunkPos c = new ChunkPos(200, 0);
			ChunkPos d = new ChunkPos(120, 0);
			Decided.Decision da = site("u4", a, 11L, SizeClass.MEDIUM, 10.0);
			Decided.Decision db = site("u4", b, 12L, SizeClass.SMALL, 3.0);
			Decided.Decision dc = site("u4", c, 13L, SizeClass.HUGE, 16.0);
			Decided.Decision dd = site("u4", d, 14L, SizeClass.MEDIUM, 0.0);
			Decided.Decision legacy = new Decided.Decision("u4", d, dd.start(), dd.box(), dd.anchor(), dd.entrance(), Direction.NORTH, dd.sign(), 64, "made");
			for (Decided.Decision x : List.of(da, db, dc, legacy)) {
				Decided.put(x);
			}
			assertTrue(Decided.state("u4", a) == Sites.State.PENDING && !Decided.visible(da) && !Decided.exists("u4", a), "a decided site is shown");
			assertTrue(Decided.state("u4", new ChunkPos(9, 9)) == Sites.State.UNDECIDED, "undecided");
			assertTrue(Decided.visible(legacy) && Decided.exists("u4", d) && Decided.atGeneration(legacy, shut, true) == Sites.State.BUILT,
					"a decision kept before round 4 is not there");
			assertTrue(Decided.made().size() == 1 && Decided.decided().size() == 4, "made " + Decided.made().size() + ", decided " + Decided.decided().size());
			// a: generated with the clock shut: deferred, and stays so.
			assertTrue(Decided.atGeneration(da, shut, true) == Sites.State.DEFERRED, "a not deferred");
			assertTrue(Decided.atGeneration(da, open, true) == Sites.State.DEFERRED && Decided.state(da) == Sites.State.DEFERRED, "a decided twice");
			assertTrue(Decided.deferred().size() == 1 && Decided.deferred().getFirst().chunk().equals(a), "deferred: " + Decided.deferred());
			// b: its hour come: built.
			assertTrue(Decided.atGeneration(db, open, true) == Sites.State.BUILT && Decided.visible(db) && Decided.exists("u4", b), "b not built");
			assertTrue(!Decided.markBuilt("u4", b) && !Decided.refuseForGood("u4", b), "a built one moved");
			// c: huge, deferred: refused for good (ruling 9: worldgen-only; R4-0 had large here, which may arrive since R4-1).
			assertTrue(Decided.atGeneration(dc, shut, true) == Sites.State.REFUSED && !Decided.markBuilt("u4", c), "c not refused");
			// Answered without keeping: nothing changes.
			ChunkPos e = new ChunkPos(130, 0);
			Decided.Decision de = site("u4", e, 15L, SizeClass.SMALL, 3.0);
			Decided.put(de);
			assertTrue(Decided.atGeneration(de, shut, false) == Sites.State.DEFERRED && Decided.state(de) == Sites.State.PENDING, "kept when asked not to");
			assertTrue(Decided.refuseForGood("u4", e) && Decided.state(de) == Sites.State.REFUSED && Decided.atGeneration(de, open, true) == Sites.State.REFUSED,
					"a pending one refused for good was built");
			// An arrival builds a.
			assertTrue(Decided.markBuilt("u4", a) && Decided.visible(da) && Decided.deferred().isEmpty(), "the arrival did not build it");

			// Saved and loaded.
			Sc2Data data = new Sc2Data();
			Plans.drain(data);
			Tag saved = Sc2Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
			Sc2Data loaded = Sc2Data.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
			Plans.load(loaded);
			Decided.Decision back = Decided.get("u4", a);
			assertTrue(back != null && back.size() == SizeClass.MEDIUM && back.arrival() == 10.0 && back.start().equals(da.start())
					&& back.box().equals(da.box()) && back.sign().equals(da.sign()), "loaded " + back);
			Decided.Decision backLegacy = Decided.get("u4", d);
			assertTrue(backLegacy != null && backLegacy.size() == null && Decided.visible(backLegacy), "the old record " + backLegacy);
			assertTrue(Decided.state("u4", a) == Sites.State.BUILT && Decided.state("u4", b) == Sites.State.BUILT
					&& Decided.state("u4", c) == Sites.State.REFUSED && Decided.state("u4", e) == Sites.State.REFUSED, "states not loaded");
			assertTrue(loaded.decidedArrays().containsKey("u4*") && loaded.decidedArrays().containsKey("u4+")
					&& loaded.decidedArrays().get("u4*").length == 4 * 10, "the records' groups: " + loaded.decidedArrays().keySet());
		} finally {
			Plans.clear();
		}
	}
}
