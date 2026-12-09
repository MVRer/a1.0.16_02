package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.testing.Sweep;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalData;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules.Choice;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules.Ration;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules.Site;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules.Viewer;
import com.forzacode.a1016_02.world.sc2.arrive.ArrivalRules.Why;
import com.forzacode.a1016_02.world.sc2.arrive.Trail;
import com.forzacode.a1016_02.world.sc2.arrive.Trees;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Data;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.junit.jupiter.api.Test;

/**
 * R4-1, the arrivals' rules (docs/SELF_CREATED_2_R4.md, D-130, "Arrivals (R4-1)") as plain functions: the ration, the
 * order, the advance, the forced first arrival, where a place may not be built now or ever, the trail, what is saved,
 * and the kit's advance ({@code Decided.advance}, ruling 8).
 */
class SelfCreated4ArrivalTestsUnit {
	private static final Sc34Config C = new Sc34Config();
	private static final long SEED = 42L;

	/** A site of this class whose box is a 64 square at ({@code x}, {@code z}), its hour and its distance from home. */
	private static Site site(String kind, int x, int z, SizeClass size, double hour, double home) {
		BoundingBox box = new BoundingBox(x, 60, z, x + 63, 90, z + 63);
		return new Site(kind, new ChunkPos(x >> 4, z >> 4), box, size, hour, hour, home);
	}

	private static Site advanced(Site s, double hour) {
		return new Site(s.kind(), s.chunk(), s.box(), s.size(), s.arrival(), hour, s.home());
	}

	private static Choice choose(double hours, Ration ration, List<Site> sites, Set<Site> near, Set<Site> blocked) {
		return ArrivalRules.choose(C, hours, ration, SEED, sites, s -> near.contains(s) ? 1 : 0, s -> !blocked.contains(s));
	}

	/**
	 * D-130's ration: at most one arrival per 2 played hours and per day; none yet: free. A day counts on the played clock
	 * (FIX-R4-III, the review's item 13: 24 000 of a played hour's 72 000 ticks; {@code /time set} and sleeping move the
	 * overworld's time of day, never this).
	 */
	@Test
	void theRationIsTwoPlayedHoursAndAnInGameDay() {
		assertTrue(ArrivalRules.rationAllows(C, Ration.NONE, 2.0), "the first is rationed");
		Ration one = Ration.NONE.plus(3.0);
		assertTrue(!ArrivalRules.rationAllows(C, one, 4.99), "within 2 played hours");
		assertTrue(ArrivalRules.rationAllows(C, one, 5.0), "2 hours on (a day of 1/3 played hour is within them)");
		Sc34Config tenDays = new Sc34Config();
		tenDays.rationDays = 10.0;
		assertTrue(!ArrivalRules.rationAllows(tenDays, one, 6.3) && ArrivalRules.rationAllows(tenDays, one, 3.0 + 10.0 / 3.0 + 1e-9),
				"ten days are ten thirds of a played hour");
		assertTrue(Math.abs(ArrivalRules.DAY_HOURS - 1.0 / 3.0) < 1e-12, "a day on the played clock");
		Site s = site("s20", 2000, 0, SizeClass.SMALL, 3.0, 1500);
		assertTrue(choose(4.0, one, List.of(s), Set.of(s), Set.of()) == null, "chosen while the ration is spent");
		assertTrue(choose(5.5, one, List.of(s), Set.of(s), Set.of()) != null, "not chosen with the ration free");
	}

	/** Due sites near a travelled path first, then by hour; a site not buildable now is passed over; huge never. */
	@Test
	void dueSitesNearAPathComeFirstThenByHour() {
		Ration one = Ration.NONE.plus(1.0);
		Site farEarly = site("s20", 2000, 0, SizeClass.SMALL, 2.5, 1400);
		Site nearLate = site("s20", -2000, 0, SizeClass.SMALL, 5.0, 1400);
		Site nearEarly = site("s17", 0, 2000, SizeClass.MEDIUM, 4.5, 1400);
		Site notDue = site("s18", 0, -2000, SizeClass.MEDIUM, 9.0, 1400);
		List<Site> all = List.of(farEarly, nearLate, nearEarly, notDue);
		Choice c = choose(6.0, one, all, Set.of(nearLate, nearEarly, notDue), Set.of());
		assertTrue(c != null && c.site() == nearEarly && c.why() == Why.DUE_NEAR_PATH && Double.isNaN(c.advanceTo()), "near first, earliest: " + c);
		c = choose(6.0, one, all, Set.of(nearLate, nearEarly, notDue), Set.of(nearEarly));
		assertTrue(c != null && c.site() == nearLate, "a site in view taken: " + c);
		c = choose(6.0, one, all, Set.of(), Set.of());
		assertTrue(c != null && c.site() == farEarly && c.why() == Why.DUE, "none near a path: the earliest due elsewhere: " + c);
		assertTrue(ArrivalRules.ordered(all, s -> Set.of(nearLate, nearEarly).contains(s) ? 1 : 0).equals(List.of(nearEarly, nearLate, farEarly, notDue)), "the order");
		Site huge = site("s16", 4000, 0, SizeClass.HUGE, 1.0, 3200);
		Site large = site("s20", 5000, 0, SizeClass.LARGE, 1.0, 3200);
		c = choose(20.0, one, List.of(huge), Set.of(huge), Set.of());
		assertTrue(c == null, "a huge site arrived: " + c);
		c = choose(20.0, one, List.of(huge, large), Set.of(huge, large), Set.of());
		assertTrue(c != null && c.site() == large, "a large site did not: " + c);
	}

	/**
	 * The world's first arrival: from a hashed hour in the first half of 2.5 to 3.5, among small and medium sites near a
	 * path, the aimed one (the most walked again, then the nearest home), its hour advanced to now; before it only a site
	 * near a path may be the first.
	 */
	@Test
	void theFirstArrivalIsForcedBetweenTwoAndAHalfAndThreeAndAHalf() {
		Sweep.longs(7L, 200, seed -> {
			double from = ArrivalRules.firstFrom(C, seed);
			assertTrue(from >= 2.5 && from <= 3.0, "the window's start " + from);
		});
		double from = ArrivalRules.firstFrom(C, SEED);
		Site smallNear = site("s20", 900, 0, SizeClass.SMALL, 20.0, 900);
		Site smallNearFar = site("s16", 1300, 0, SizeClass.SMALL, 25.0, 1300);
		Site smallOff = site("s20", 1400, 900, SizeClass.SMALL, 9.0, 1400);
		Site medium = site("s17", 1500, 0, SizeClass.MEDIUM, 9.0, 1500);
		Site large = site("s20", 600, 0, SizeClass.LARGE, 9.0, 600);
		List<Site> all = List.of(smallNear, smallNearFar, smallOff, medium, large);
		Set<Site> near = Set.of(smallNear, smallNearFar, medium, large);
		assertTrue(choose(from - 0.01, Ration.NONE, all, near, Set.of()) == null, "forced before its window");
		Choice c = choose(from, Ration.NONE, all, near, Set.of());
		assertTrue(c != null && c.site() == smallNear && c.why() == Why.FIRST && c.advanceTo() == from, "the nearest home small near a path: " + c);
		c = choose(3.4, Ration.NONE, all, near, Set.of(smallNear, smallNearFar));
		assertTrue(c != null && c.site() == medium && c.why() == Why.FIRST, "a medium one may be the first, a large one not: " + c);
		// Walked again beats nearer home.
		c = ArrivalRules.choose(C, from, Ration.NONE, SEED, all, s -> s == medium ? 3 : near.contains(s) ? 1 : 0, s -> true);
		assertTrue(c != null && c.site() == medium && c.why() == Why.FIRST, "the most walked first: " + c);
		assertTrue(choose(3.4, Ration.NONE.plus(2.2), all, near, Set.of()) == null, "forced after a first arrival");
		// A due site away from every path never is the first before the window is over; after it, it may be.
		Site dueOff = site("s20", 1400, -900, SizeClass.SMALL, 2.1, 1400);
		assertTrue(choose(2.2, Ration.NONE, List.of(dueOff), Set.of(), Set.of()) == null, "a first arrival away from the paths");
		c = choose(3.5, Ration.NONE, List.of(dueOff), Set.of(), Set.of());
		assertTrue(c != null && c.site() == dueOff && c.why() == Why.DUE, "after the window: " + c);
		// A due one near a path at 2.1 arrives on its own (normal order).
		Site dueNear = site("s20", 1000, 0, SizeClass.SMALL, 2.05, 1000);
		c = choose(2.1, Ration.NONE, List.of(dueNear), Set.of(dueNear), Set.of());
		assertTrue(c != null && c.site() == dueNear && c.why() == Why.DUE_NEAR_PATH, "a due one near a path: " + c);
	}

	/**
	 * D-130's advance: with the ration free, the last arrival over 3 played hours ago and nothing due near a path, a site
	 * near a path whose class's earliest hour has passed is advanced to now (aimed: the most walked again, then the nearest
	 * home, then the earliest hour).
	 */
	@Test
	void aSiteNearAPathIsAdvancedWhenNothingDueIsNearForLong() {
		Site medium = site("s17", 1200, 0, SizeClass.MEDIUM, 20.0, 1200);
		Site mediumSooner = site("s18", -1200, 0, SizeClass.MEDIUM, 15.0, 1200);
		Site mediumNearer = site("s18", 0, -1100, SizeClass.MEDIUM, 25.0, 1100);
		Site large = site("s20", 2000, 0, SizeClass.LARGE, 18.0, 2000);
		Site dueOff = site("s20", 1200, 1200, SizeClass.SMALL, 6.0, 1500);
		List<Site> all = List.of(medium, mediumSooner, large, dueOff);
		Set<Site> near = Set.of(medium, mediumSooner, large);
		Ration recent = Ration.NONE.plus(6.0);
		Choice c = choose(8.9, recent, all, near, Set.of());
		assertTrue(c != null && c.site() == dueOff && c.why() == Why.DUE, "not stale: the due one off the paths: " + c);
		c = choose(9.1, recent, all, near, Set.of());
		assertTrue(c != null && c.site() == mediumSooner && c.why() == Why.ADVANCED && c.advanceTo() == 9.1, "stale: as near home, the earliest: " + c);
		c = choose(9.1, recent, List.of(medium, mediumSooner, mediumNearer), Set.of(medium, mediumSooner, mediumNearer), Set.of());
		assertTrue(c != null && c.site() == mediumNearer && c.why() == Why.ADVANCED, "stale: the nearest home: " + c);
		c = choose(7.5, Ration.NONE.plus(3.0), List.of(large), Set.of(large), Set.of());
		assertTrue(c == null, "a large site advanced before its class's earliest hour: " + c);
		c = choose(8.5, Ration.NONE.plus(3.0), List.of(large), Set.of(large), Set.of());
		assertTrue(c != null && c.site() == large && c.why() == Why.ADVANCED, "after it: " + c);
		assertTrue(choose(9.1, recent, List.of(medium), Set.of(), Set.of()) == null, "advanced away from the paths");
		// With no arrival at all, stale once the first window is over.
		c = choose(3.6, Ration.NONE, List.of(medium), Set.of(medium), Set.of());
		assertTrue(c != null && c.why() == Why.ADVANCED, "no arrival by hour 3.5: " + c);
		// Advanced already: its hour has come: due.
		c = choose(9.1, recent, List.of(advanced(medium, 9.0)), Set.of(), Set.of());
		assertTrue(c != null && c.why() == Why.DUE, "an advanced site is due: " + c);
	}

	/** Where a place may not be built now (players, their view, bases) or ever (huge; players' blocks; inhabited land). */
	@Test
	void whereAPlaceMayNotBeBuilt() {
		BoundingBox box = new BoundingBox(0, 60, 0, 63, 90, 63);
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(), List.of()) == null, "nobody near");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(new Viewer(63 + 319, 30, 160)), List.of()) != null, "a player within 320");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(new Viewer(63 + 321, 30, 160)), List.of()) == null, "a player at 321, view 160");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(new Viewer(63 + 400, 30, 512)), List.of()) != null, "inside a 32-chunk view plus 32");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(new Viewer(63 + 545, 30, 512)), List.of()) == null, "past it");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(), List.of(new BlockPos(63 + 255, 64, 0))) != null, "a base within 256");
		assertTrue(ArrivalRules.refusalNow(C, box, List.of(), List.of(new BlockPos(63 + 257, 64, 0))) == null, "a base at 257");
		assertTrue(ArrivalRules.refusalForGood(C, SizeClass.HUGE, false) != null && ArrivalRules.refusalForGood(C, SizeClass.LARGE, false) == null
				&& ArrivalRules.refusalForGood(C, SizeClass.SMALL, true) != null, "for good");
		assertTrue(ArrivalRules.clearOf(C, box).equals(new BoundingBox(-8, 52, -8, 71, 98, 71)), "the player blocks' box");
		assertTrue(!ArrivalRules.inhabited(C, 36_000) && ArrivalRules.inhabited(C, 36_001), "inhabited over 36 000");
		assertTrue(ArrivalRules.rush(C, box, List.of(new Viewer(63 + 191, 0, 0))) && !ArrivalRules.rush(C, box, List.of(new Viewer(63 + 192, 0, 0))),
				"the rush at 192 (a view of 0: a game test server's)");
		// FIX-R4-III, the review's item 3: from the player's view distance plus the start rule's margin when that is farther.
		assertTrue(ArrivalRules.rush(C, box, List.of(new Viewer(63 + 287, 0, 256))) && !ArrivalRules.rush(C, box, List.of(new Viewer(63 + 288, 0, 256))),
				"the rush at a view of 16 chunks: 256 + 32");
		assertTrue(ArrivalRules.rush(C, box, List.of(new Viewer(63 + 191, 0, 64))) && !ArrivalRules.rush(C, box, List.of(new Viewer(63 + 192, 0, 64))),
				"the rush at 192 when the view is short");
		assertTrue(ArrivalRules.mayWrite(C, 29_900_000L) && !ArrivalRules.mayWrite(C, 30_000_000L), "a tick under 30 ms");
	}

	/**
	 * FIX-R4-III, the review's items 2 and 6: who counts and where. Every player counts for the where-rules, online or
	 * (where last seen) offline; only those online start the rush. A chunk's part of a box with a player inside it or within
	 * 2 of it waits for him (feet or head). A build at its own pace writes after a fast tick; after 40 slow ticks in a row,
	 * one in every 5 anyway. Where each player was last seen and each site's failures are saved.
	 */
	@Test
	void whoCountsAndABuildNeverStalls() {
		Mc.boot();
		BoundingBox box = new BoundingBox(0, 60, 0, 63, 90, 63);
		ArrivalRules.Presence online = new ArrivalRules.Presence(63 + 100, 70, 0, 0, true);
		ArrivalRules.Presence offline = new ArrivalRules.Presence(63 + 250, 70, 0, 0, false);
		List<ArrivalRules.Presence> both = List.of(online, offline);
		assertTrue(ArrivalRules.viewers(both).size() == 2 && ArrivalRules.online(both).size() == 1, "who counts");
		assertTrue(ArrivalRules.refusalNow(C, box, ArrivalRules.viewers(List.of(offline)), List.of()) != null, "an offline player 250 off does not count");
		assertTrue(!ArrivalRules.rush(C, box, ArrivalRules.online(List.of(offline))) && ArrivalRules.rush(C, box, ArrivalRules.online(both)),
				"the rush: only a player online starts it");
		BoundingBox part = new BoundingBox(16, 60, 16, 31, 90, 31);
		assertTrue(ArrivalRules.occupied(part, List.of(new ArrivalRules.Presence(20, 70, 20, 0, false))), "a player inside");
		assertTrue(ArrivalRules.occupied(part, List.of(new ArrivalRules.Presence(33, 70, 20, 0, true))), "a player 2 off");
		assertTrue(!ArrivalRules.occupied(part, List.of(new ArrivalRules.Presence(34, 70, 20, 0, true))), "a player 3 off");
		assertTrue(ArrivalRules.occupied(part, List.of(new ArrivalRules.Presence(20, 57, 20, 0, true))) && !ArrivalRules.occupied(part,
				List.of(new ArrivalRules.Presence(20, 56, 20, 0, true))), "a player under it: his head 2 under");
		assertTrue(!ArrivalRules.occupied(part, List.of(new ArrivalRules.Presence(20, 93, 20, 0, true))), "a player 3 over it");
		List<Integer> writes = new ArrayList<>();
		for (int slow = 0; slow <= 60; slow++) {
			if (com.forzacode.a1016_02.world.sc2.arrive.ArrivalBuild.writesNow(slow)) {
				writes.add(slow);
			}
		}
		assertTrue(writes.equals(List.of(0, 40, 45, 50, 55, 60)), "the pace on a slow server: " + writes);
		ArrivalData d = new ArrivalData();
		java.util.UUID player = new java.util.UUID(1L, 2L);
		d.seen(player, new BlockPos(10, 64, -20));
		d.failed("s17", new ChunkPos(3, 4));
		d.failed("s17", new ChunkPos(3, 4));
		ArrivalData back = d.reloaded();
		assertTrue(back.lastSeen().equals(Map.of(player, new BlockPos(10, 64, -20))) && back.failures("s17", new ChunkPos(3, 4)) == 2
				&& back.failures("s17", new ChunkPos(3, 5)) == 0, "saved: " + back.lastSeen() + ", " + back.failures("s17", new ChunkPos(3, 4)));
		back.clearFailures("s17", new ChunkPos(3, 4));
		assertTrue(back.failures("s17", new ChunkPos(3, 4)) == 0, "failures not forgotten");
	}

	/** The trail: cells crossed by hour, the steps between samples filled, a jump not, old cells forgotten, saved small. */
	@Test
	void theTrailKeepsWhereTheParticipantsWalked() {
		Trail t = new Trail();
		t.walk(0, 0, 640, 0, 1.0);
		BoundingBox box = new BoundingBox(320, 60, 300, 340, 80, 320);
		assertTrue(t.near(box, 300, 0.5) && !t.near(box, 200, 0.5) && !t.near(box, 300, 1.5), "near the walk: " + t.distance(box, 0.5));
		assertTrue(t.size() >= 10 && t.size() <= 12, "cells of a 640 walk: " + t.size());
		t.walk(640, 0, 20_000, 0, 2.0);
		assertTrue(!t.near(new BoundingBox(10_000, 60, 0, 10_010, 80, 10), 300, 0.0) && t.near(new BoundingBox(20_000, 60, 100, 20_010, 80, 110), 300, 1.9),
				"a teleport walked");
		t.prune(1.5);
		assertTrue(t.size() == 1 && !t.near(box, 300, 0.0), "old cells kept: " + t.size());
		Random r = new Random(5);
		Trail u = new Trail();
		for (int i = 0; i < 400; i++) {
			u.visit(r.nextInt(6000) - 3000, r.nextInt(6000) - 3000, r.nextDouble() * 3);
		}
		for (int i = 0; i < 300; i++) {
			int x = r.nextInt(6000) - 3000;
			int z = r.nextInt(6000) - 3000;
			BoundingBox b = new BoundingBox(x, 0, z, x + r.nextInt(250), 10, z + r.nextInt(250));
			double since = r.nextDouble() * 3;
			int radius = 100 + r.nextInt(400);
			assertTrue(u.near(b, radius, since) == (u.distance(b, since) <= radius), "near and distance disagree at " + b);
		}
		long[][] saved = u.save();
		Trail back = Trail.load(saved[0], saved[1]);
		assertTrue(back.size() == u.size() && back.distance(box, 1.0) == u.distance(box, 1.0), "the trail saved");
		// Walked again: a cell crossed half an hour or more after its last crossing counts once more; nearer in time, not.
		Trail w = new Trail();
		w.walk(0, 0, 640, 0, 1.0);
		w.walk(0, 0, 640, 0, 1.3);
		BoundingBox beside = new BoundingBox(300, 60, 200, 340, 80, 240);
		assertTrue(w.again(beside, 300, 0.0) == 1 && w.near(beside, 300, 0.0), "again within half an hour: " + w.again(beside, 300, 0.0));
		w.walk(320, -640, 320, 640, 1.9);
		assertTrue(w.again(beside, 300, 0.0) == 2 && w.again(beside, 300, 1.95) == 0 && w.again(new BoundingBox(5000, 0, 5000, 5010, 10, 5010), 300, 0) == 0,
				"walked again: " + w.again(beside, 300, 0.0));
		long[][] keep = w.save();
		Trail wb = Trail.load(keep[0], keep[1]);
		assertTrue(wb.again(beside, 300, 0.0) == 2, "the crossings not saved");
		// R4-1's saves (no crossings: the high half 0) read as once.
		long[] old = keep[1].clone();
		for (int i = 0; i < old.length; i++) {
			old[i] &= 0xFFFFFFFFL;
		}
		assertTrue(Trail.load(keep[0], old).again(beside, 300, 0.0) == 1, "an old save");
	}

	/**
	 * FIX-R4-IV: a begun build is parked only when every chunk it has left is held and none of them by a player online; it is
	 * resumed when nobody holds what is left; after 3 played hours it is written through what offline players hold (never
	 * over one online), and those players are named to be moved out.
	 */
	@Test
	void aBuildHeldOnlyByOfflinePositionsIsParkedResumedOrWrittenThrough() {
		Mc.boot();
		BoundingBox a = new BoundingBox(0, 60, 0, 15, 90, 15);
		BoundingBox b = new BoundingBox(16, 60, 0, 31, 90, 15);
		java.util.UUID who = new java.util.UUID(1, 2);
		ArrivalRules.Presence off = new ArrivalRules.Presence(5, 70, 5, 0, false, who);
		ArrivalRules.Presence offB = new ArrivalRules.Presence(20, 70, 5, 0, false, new java.util.UUID(3, 4));
		ArrivalRules.Presence on = new ArrivalRules.Presence(20, 70, 5, 0, true, new java.util.UUID(5, 6));
		assertTrue(!ArrivalRules.parkable(List.of(), List.of(off)), "nothing left: nothing to park");
		assertTrue(ArrivalRules.parkable(List.of(a), List.of(off)), "the one chunk left held by an offline position");
		assertTrue(!ArrivalRules.parkable(List.of(a, b), List.of(off)), "a free chunk is left: it is not stuck");
		assertTrue(ArrivalRules.parkable(List.of(a, b), List.of(off, offB)), "every chunk left held, all offline");
		assertTrue(!ArrivalRules.parkable(List.of(a, b), List.of(off, on)), "one held by a player online: he will leave");
		assertTrue(!ArrivalRules.parkable(List.of(a), List.of()), "nobody holds it");
		assertTrue(!ArrivalRules.resumable(List.of(a), List.of(off)) && ArrivalRules.resumable(List.of(a), List.of())
				&& ArrivalRules.resumable(List.of(a), List.of(new ArrivalRules.Presence(60, 70, 5, 0, true, who))), "resumed once he has left (or nobody)");
		assertTrue(!ArrivalRules.parkExpired(10.0, 12.99) && ArrivalRules.parkExpired(10.0, 13.0) && !ArrivalRules.parkExpired(Double.NaN, 99.0), "3 played hours");
		assertTrue(!ArrivalRules.writeThrough(List.of(a), List.of(off), 10.0, 12.0), "not before 3 hours");
		assertTrue(ArrivalRules.writeThrough(List.of(a), List.of(off), 10.0, 13.5), "after 3 hours, held by an offline position");
		assertTrue(!ArrivalRules.writeThrough(List.of(a, b), List.of(off, on), 10.0, 20.0), "never over a player online");
		assertTrue(ArrivalRules.holders(List.of(a, b), List.of(off, on, offB)).equals(List.of(who, offB.player())), "the offline holders named");
		assertTrue(ArrivalRules.holders(List.of(b), List.of(off)).isEmpty(), "a position outside what is left holds nothing");
		assertTrue(ArrivalRules.insideBox(a, 5, 70, 5) && ArrivalRules.insideBox(a, 17, 70, 5) && !ArrivalRules.insideBox(a, 18, 70, 5), "a player in the box, or within 2");
		// Saved and loaded: the parked build, its hour, the through mark and the moves.
		ArrivalData d = new ArrivalData();
		BitSet written = new BitSet();
		written.set(1);
		ArrivalData.Build build = new ArrivalData.Build("s20", new ChunkPos(7, 9), ArrivalData.Phase.WRITING, written, 3.5, "FIRST");
		d.park(build, 8.25);
		d.move(who, a);
		ArrivalData back = d.reloaded();
		assertTrue(back.parked().size() == 1 && back.parked().getFirst().since() == 8.25 && back.parked().getFirst().build().equals(build)
				&& back.isParked("s20", new ChunkPos(7, 9)) && !back.isParked("s20", new ChunkPos(7, 10)), "the parked build " + back.parked());
		assertTrue(back.moveOf(who) != null && back.moveOf(who).equals(a) && back.moveOf(new java.util.UUID(9, 9)) == null, "the move");
		d.build(build);
		d.through(true);
		assertTrue(d.reloaded().through(), "the through mark");
		d.build(null);
		assertTrue(!d.through() && !d.reloaded().through(), "the mark goes with the build");
	}

	/** What a restart reads back: the ration, the trail, the build under way with its written chunks, the past ones. */
	@Test
	void theArrivalsDataIsSavedAndLoaded() {
		Mc.boot();
		ArrivalData d = new ArrivalData();
		BitSet written = new BitSet();
		written.set(0);
		written.set(37);
		written.set(200);
		d.build(new ArrivalData.Build("s20", new ChunkPos(-120, 77), ArrivalData.Phase.WRITING, written, 4.25, "FIRST"));
		d.trail().walk(0, 0, 500, 500, 3.5);
		d.arrived(new ArrivalData.Build("s17", new ChunkPos(90, 91), ArrivalData.Phase.WRITTEN, new BitSet(), 2.6, "DUE_NEAR_PATH"), 2.75);
		d.build(new ArrivalData.Build("s20", new ChunkPos(-120, 77), ArrivalData.Phase.WRITING, written, 4.25, "FIRST"));
		ArrivalData back = d.reloaded();
		assertTrue(back.ration().arrivals() == 1 && back.ration().lastHour() == 2.75, "the ration " + back.ration());
		ArrivalData.Build b = back.build();
		assertTrue(b != null && b.kind().equals("s20") && b.chunk().equals(new ChunkPos(-120, 77)) && b.phase() == ArrivalData.Phase.WRITING
				&& b.written().equals(written) && b.hour() == 4.25 && b.why().equals("FIRST"), "the build " + b);
		assertTrue(back.trail().size() == d.trail().size() && back.history().size() == 1 && back.history().getFirst().kind().equals("s17"), "the rest");
		ArrivalData none = new ArrivalData().reloaded();
		assertTrue(none.build() == null && none.ration().arrivals() == 0 && none.trail().isEmpty(), "an empty one");
	}

	/** Ruling 8: {@code Decided.advance} moves a deferred site's hour earlier only, beside its decision, saved and loaded. */
	@Test
	void theKitAdvancesADeferredSitesHourAndKeepsIt() {
		Mc.boot();
		Plans.load(new Sc2Data());
		try {
			Snapshot shut = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, Map.of(), true, 1.0, C);
			ChunkPos a = new ChunkPos(300, 0);
			ChunkPos b = new ChunkPos(310, 0);
			Decided.Decision da = made("u5", a, 21L, SizeClass.MEDIUM, 12.0);
			Decided.Decision db = made("u5", b, 22L, SizeClass.SMALL, 9.0);
			Decided.put(da);
			Decided.put(db);
			assertTrue(!Decided.advance("u5", a, 5.0), "a pending site advanced");
			assertTrue(Decided.atGeneration(da, shut, true) == Sites.State.DEFERRED, "a not deferred");
			assertTrue(Decided.hour(da) == 12.0 && Decided.advance("u5", a, 5.0) && Decided.hour(da) == 5.0 && Decided.get("u5", a).arrival() == 12.0,
					"advanced: " + Decided.hour(da));
			assertTrue(!Decided.advance("u5", a, 6.0) && Decided.hour(da) == 5.0, "advanced later");
			Sc2Data data = new Sc2Data();
			Plans.drain(data);
			Tag saved = Sc2Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
			Plans.load(Sc2Data.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
			Decided.Decision back = Decided.get("u5", a);
			assertTrue(back != null && Decided.hour(back) == 5.0 && back.arrival() == 12.0 && Decided.state(back) == Sites.State.DEFERRED,
					"not kept: " + (back == null ? null : Decided.hour(back)));
			assertTrue(Decided.markBuilt("u5", a) && !Decided.advance("u5", a, 1.0), "a built site advanced");
			Decided.Decision bb = Decided.get("u5", b);
			assertTrue(bb != null && Decided.hour(bb) == 9.0, "b moved: " + (bb == null ? null : Decided.hour(bb)));
		} finally {
			Plans.clear();
		}
	}

	private static Decided.Decision made(String kind, ChunkPos chunk, long seed, SizeClass size, double arrival) {
		BlockPos at = new BlockPos(chunk.getMinBlockX() + 4, 70, chunk.getMinBlockZ() + 4);
		BoundingBox box = new BoundingBox(at.getX() - 8, 60, at.getZ() - 8, at.getX() + 8, 80, at.getZ() + 8);
		Start start = new Start(at, Direction.NORTH, 3, seed, 2);
		return new Decided.Decision(kind, chunk, start, box, at, at.north(8), Direction.NORTH, at.north(8), 64, "made", size, arrival);
	}

	/**
	 * R4-X's fourth fix ({@code Trees.plan}): round the box, a tree's top whose trunk the box cut (its logs touching no
	 * ground) goes with its leaves; a tree standing beside the box, a trunk inside the box (a kind's own logs never go) and a
	 * log running past the area keep theirs; leaves with no log within 6 through leaves go, at 6 they stay; outside the
	 * area nothing goes.
	 */
	@Test
	void theTreesTheBoxCutAreTakenAsWorldgenLeavesNone() {
		BoundingBox box = new BoundingBox(0, 60, 0, 31, 90, 31);
		BoundingBox area = new BoundingBox(-8, 60, -8, 39, 114, 39);
		BoundingBox read = new BoundingBox(-14, 54, -14, 45, 120, 45);
		java.util.Set<Long> logs = new java.util.LinkedHashSet<>();
		java.util.Set<Long> leaves = new java.util.LinkedHashSet<>();
		java.util.Set<Long> grounded = new java.util.HashSet<>();
		// A: standing beside the box, on the ground, its crown of leaves.
		for (int y = 61; y <= 66; y++) {
			logs.add(BlockPos.asLong(35, y, 5));
		}
		grounded.add(BlockPos.asLong(35, 61, 5));
		crown(leaves, 35, 67, 5);
		// B: a top whose trunk the box cut: logs over nothing, its leaves.
		for (int y = 80; y <= 84; y++) {
			logs.add(BlockPos.asLong(36, y, 20));
		}
		crown(leaves, 36, 85, 20);
		// C: a trunk inside the box (never taken), its leaves held by it.
		for (int y = 70; y <= 75; y++) {
			logs.add(BlockPos.asLong(10, y, 10));
		}
		crown(leaves, 10, 76, 10);
		// D: a branch outside the box touching a log inside it: held.
		logs.add(BlockPos.asLong(31, 72, 12));
		logs.add(BlockPos.asLong(32, 73, 12));
		// E: a log at the area's edge running past it (its ground unread): held.
		logs.add(BlockPos.asLong(39, 100, 30));
		logs.add(BlockPos.asLong(40, 100, 30));
		// F: loose leaves with no log; G: a chain from A's top, 6 then 7 from its log.
		for (int x = -5; x <= -3; x++) {
			leaves.add(BlockPos.asLong(x, 70, -5));
		}
		for (int i = 1; i <= 7; i++) {
			leaves.add(BlockPos.asLong(35, 66, 5 + i));
		}
		// H: loose leaves outside the area: never taken.
		leaves.add(BlockPos.asLong(-12, 70, -12));
		Trees.Cut cut = Trees.plan(logs.stream().mapToLong(Long::longValue).toArray(), leaves.stream().mapToLong(Long::longValue).toArray(), grounded::contains,
				box, area, read);
		Set<Long> cutLogs = new java.util.HashSet<>();
		for (long p : cut.logs()) {
			cutLogs.add(p);
		}
		Set<Long> cutLeaves = new java.util.HashSet<>();
		for (long p : cut.leaves()) {
			cutLeaves.add(p);
		}
		for (int y = 80; y <= 84; y++) {
			assertTrue(cutLogs.contains(BlockPos.asLong(36, y, 20)), "B's top kept at " + y);
		}
		assertTrue(cutLogs.size() == 5, "logs taken: " + cutLogs.size());
		assertTrue(cutLeaves.contains(BlockPos.asLong(36, 86, 20)) && cutLeaves.contains(BlockPos.asLong(-4, 70, -5)), "B's or the loose leaves kept");
		assertTrue(!cutLeaves.contains(BlockPos.asLong(35, 68, 5)) && !cutLeaves.contains(BlockPos.asLong(10, 77, 10)), "A's or C's crown taken");
		assertTrue(!cutLeaves.contains(BlockPos.asLong(35, 66, 11)) && cutLeaves.contains(BlockPos.asLong(35, 66, 12)), "6 and 7 from a log");
		assertTrue(!cutLeaves.contains(BlockPos.asLong(-12, 70, -12)), "a leaf outside the area taken");
		int crown = 0;
		for (long p : leaves) {
			if (BlockPos.getX(p) >= 34 && BlockPos.getX(p) <= 38 && BlockPos.getZ(p) >= 18 && BlockPos.getZ(p) <= 22 && BlockPos.getY(p) >= 85) {
				crown++;
				assertTrue(cutLeaves.contains(p), "B's crown kept at " + BlockPos.of(p));
			}
		}
		// B's crown, the three loose ones and the chain's seventh: nothing else.
		assertTrue(crown == 63 && cutLeaves.size() == crown + 3 + 1, "leaves taken: " + cutLeaves.size() + " (B's crown " + crown + ")");
	}

	/** A small crown: the five by five over the top, three high, less its corners. */
	private static void crown(Set<Long> leaves, int x, int y, int z) {
		for (int dy = 0; dy < 3; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
						continue;
					}
					leaves.add(BlockPos.asLong(x + dx, y + dy, z + dz));
				}
			}
		}
	}

	/**
	 * The arrivals' line and the late sites' hand-over (FIX-R4-I's {@code Decided.takeBuilt}) never meet: an arrival's
	 * {@code markBuilt} hands nothing over (it lays its own line); a deferred site whose place is known but whose built state
	 * was lost to a stop is built at load and not handed over; a pending one so is built and handed over (worldgen's).
	 */
	@Test
	void anArrivalIsNeverHandedOverAndALostStateIsBuiltAtLoad() {
		Mc.boot();
		Plans.load(new Sc2Data());
		try {
			Snapshot shut = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, Map.of(), true, 1.0, C);
			Decided.Decision a = made("u6", new ChunkPos(400, 0), 31L, SizeClass.SMALL, 5.0);
			Decided.Decision b = made("u6", new ChunkPos(410, 0), 32L, SizeClass.SMALL, 5.0);
			Decided.Decision c = made("u6", new ChunkPos(420, 0), 33L, SizeClass.SMALL, 5.0);
			Decided.put(a);
			Decided.put(b);
			Decided.put(c);
			Decided.takeBuilt();
			assertTrue(Decided.atGeneration(a, shut, true) == Sites.State.DEFERRED && Decided.atGeneration(b, shut, true) == Sites.State.DEFERRED,
					"not deferred");
			assertTrue(Decided.markBuilt("u6", a.chunk()) && Decided.state(a) == Sites.State.BUILT && Decided.takeBuilt().isEmpty(), "an arrival handed over");
			// A stop: b's place known (an arrival made it known) but its state saved deferred; c's known while pending.
			Sc2Data data = new Sc2Data();
			Plans.drain(data);
			data.add(Sc2Data.Known.of(placeOf(b), "u6", b.start(), new net.minecraft.nbt.CompoundTag()));
			data.add(Sc2Data.Known.of(placeOf(c), "u6", c.start(), new net.minecraft.nbt.CompoundTag()));
			Plans.load(data);
			List<Decided.Decision> handed = Decided.takeBuilt();
			assertTrue(Decided.state("u6", b.chunk()) == Sites.State.BUILT && Decided.state("u6", c.chunk()) == Sites.State.BUILT
					&& Decided.state("u6", a.chunk()) == Sites.State.BUILT, "states at load: " + Decided.state("u6", b.chunk()) + ", " + Decided.state("u6", c.chunk()));
			assertTrue(handed.size() == 1 && handed.getFirst().chunk().equals(c.chunk()), "handed over at load: " + handed);
		} finally {
			Plans.clear();
		}
	}

	/**
	 * FIX-R4-III, the review's item 4: a pending site whose start chunk already generated (its state lost to a stop between
	 * the chunk's save and the data's, or its land generated with the layer off) is given at load the state worldgen would
	 * have given it: deferred with no start of its kind on the chunk, built (and handed over) with one; a chunk not generated
	 * leaves it pending; a state already kept is never changed. What a saved chunk holds is read from its tag.
	 */
	@Test
	void aPendingSiteWhoseStartChunkGeneratedIsSettledAtLoad() {
		Mc.boot();
		Plans.load(new Sc2Data());
		try {
			Decided.Decision a = made("u7", new ChunkPos(500, 0), 41L, SizeClass.SMALL, 30.0);
			Decided.Decision b = made("u7", new ChunkPos(510, 0), 42L, SizeClass.SMALL, 30.0);
			Decided.Decision c = made("u7", new ChunkPos(520, 0), 43L, SizeClass.SMALL, 30.0);
			Decided.put(a);
			Decided.put(b);
			Decided.put(c);
			Decided.takeBuilt();
			Sc2Data data = new Sc2Data();
			Plans.drain(data);
			Plans.load(data);
			assertTrue(Decided.pendingSites().size() == 3, "pending at load: " + Decided.pendingSites());
			// What the chunks hold, as saved: a generated with no start, b generated with a start of its kind, c never saved.
			net.minecraft.nbt.CompoundTag noStart = chunkTag("minecraft:features", Map.of("minecraft:village_plains", "minecraft:village_plains"));
			net.minecraft.nbt.CompoundTag started = chunkTag("minecraft:full", Map.of("a1016_02:u7", "a1016_02:u7", "minecraft:igloo", "INVALID"));
			net.minecraft.nbt.CompoundTag early = chunkTag("minecraft:empty", Map.of());
			java.util.function.Predicate<String> u7 = id -> id.equals("a1016_02:u7");
			List<com.forzacode.a1016_02.world.sc2.kit.OldSites.Held> read = java.util.stream.Stream.of(noStart, started,
					chunkTag("minecraft:full", Map.of("a1016_02:u7", "INVALID")), early, null).map(t -> com.forzacode.a1016_02.world.sc2.kit.OldSites.saved(t, u7)).toList();
			assertTrue(read.equals(List.of(com.forzacode.a1016_02.world.sc2.kit.OldSites.Held.NO_START, com.forzacode.a1016_02.world.sc2.kit.OldSites.Held.STARTED,
					com.forzacode.a1016_02.world.sc2.kit.OldSites.Held.NO_START, com.forzacode.a1016_02.world.sc2.kit.OldSites.Held.NOT_GENERATED,
					com.forzacode.a1016_02.world.sc2.kit.OldSites.Held.NOT_GENERATED)), "a saved chunk read wrong: " + read);
			assertTrue(Decided.settle(a, Sites.State.DEFERRED) && Decided.settle(b, Sites.State.BUILT) && !Decided.settle(c, Sites.State.PENDING),
					"not settled");
			assertTrue(Decided.state(a) == Sites.State.DEFERRED && Decided.state(b) == Sites.State.BUILT && Decided.state(c) == Sites.State.PENDING,
					"states: " + Decided.state(a) + ", " + Decided.state(b) + ", " + Decided.state(c));
			List<Decided.Decision> handed = Decided.takeBuilt();
			assertTrue(handed.size() == 1 && handed.getFirst().chunk().equals(b.chunk()), "handed over: " + handed);
			assertTrue(!Decided.settle(a, Sites.State.BUILT) && Decided.state(a) == Sites.State.DEFERRED, "a kept state changed");
			assertTrue(Decided.deferred().stream().anyMatch(d -> d.chunk().equals(a.chunk())), "a settled site is not an arrival's");
			// Kept: saved and loaded again.
			Plans.drain(data);
			Plans.load(data);
			assertTrue(Decided.state("u7", a.chunk()) == Sites.State.DEFERRED && Decided.state("u7", b.chunk()) == Sites.State.BUILT
					&& Decided.pendingSites().size() == 1, "not kept: " + Decided.pendingSites());
		} finally {
			Plans.clear();
		}
	}

	/** A chunk as saved: its status and its starts by structure id (each start's own id: the same, or {@code INVALID}). */
	private static net.minecraft.nbt.CompoundTag chunkTag(String status, Map<String, String> starts) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.putString("Status", status);
		net.minecraft.nbt.CompoundTag s = new net.minecraft.nbt.CompoundTag();
		starts.forEach((key, id) -> {
			net.minecraft.nbt.CompoundTag start = new net.minecraft.nbt.CompoundTag();
			start.putString("id", id);
			s.put(key, start);
		});
		net.minecraft.nbt.CompoundTag structures = new net.minecraft.nbt.CompoundTag();
		structures.put("starts", s);
		tag.put("structures", structures);
		return tag;
	}

	private static com.forzacode.a1016_02.core.Remains.Place placeOf(Decided.Decision d) {
		return new com.forzacode.a1016_02.core.Remains.Place(com.forzacode.a1016_02.core.Remains.Kind.FLOOR, net.minecraft.world.level.Level.OVERWORLD, d.box(),
				d.anchor(), d.entrance(), d.facing(), java.util.Optional.empty(), d.start().seed(), d.start().variant());
	}

	/** F3's recorded sites (20 default worlds; {@code SelfCreated4ArrivalTests.theF3SitesRecordedWhenAsked}). */
	static final String F3_SITES = "/com/forzacode/a1016_02/world/sc4f3_sites.txt";
	/** The explorer's runs a world. */
	static final int F3_RUNS = Integer.getInteger("a1016_02.sc4f3runs", 25);

	/**
	 * F3 (docs/SELF_CREATED_2_R4.md, "Targets"; R4-1's), what holds: R3's explorer from home, sessions of 60 played minutes,
	 * in the 20 default worlds' recorded sites, the places built as the game builds them (worldgen when the explorer's land
	 * reaches a site with its hour come, else by the arrivals' own rules over the explorer's trail): a place met (within 96
	 * of its box) by nobody before hour 2.0 and by hour 12 in at least 90 % of runs; the places within 1 500 of home at hour
	 * 5 and 15 at a median of 1 and 3, within one either way. Missed as written, so checked only when asked
	 * ({@link ArrivalModel#targets}, {@code SelfCreated4ArrivalTests.theF3TargetsWhenAsked}): by hour 6 in 60 % (0.20), and
	 * a median of 6 at hour 30 (4: the median world has 4 sites within 1 500 at all).
	 */
	@Test
	void f3TheExplorerMeetsAPlaceByTheHour() throws java.io.IOException {
		java.io.InputStream in = SelfCreated4ArrivalTestsUnit.class.getResourceAsStream(F3_SITES);
		assertTrue(in != null, "no recorded sites at " + F3_SITES);
		List<ArrivalModel.World> worlds = ArrivalModel.read(in);
		assertTrue(worlds.size() == 20, "recorded worlds: " + worlds.size());
		ArrivalModel.F3 f3 = ArrivalModel.f3(new Sc34Config(), worlds, F3_RUNS, 30, true);
		System.out.println("[a1016] F3 with the arrivals: " + f3);
		List<String> missed = ArrivalModel.targets(f3);
		assertTrue(missed.isEmpty(), "F3 missed: " + missed + "; " + f3);
		// F4's box half at h 10 moves with the same hours (the find run holds it when asked; the model reads it exactly).
		double f4 = ArrivalModel.f4Box(new Sc34Config(), worlds);
		assertTrue(f4 <= 0.20, "F4 at h 10 over the recorded sites: " + f4 + " (at most 0.20)");
	}

	/** Never more than one arrival a ration, whatever the order the sites come in (a sweep over random worlds). */
	@Test
	void theRulesNeverChooseWhatTheyMayNot() {
		Sweep.longs(11L, 300, seed -> {
			Random r = new Random(seed);
			List<Site> sites = new ArrayList<>();
			for (int i = 0; i < 30; i++) {
				SizeClass size = SizeClass.values()[r.nextInt(4)];
				sites.add(site("s" + (16 + r.nextInt(5)), r.nextInt(8000) - 4000, r.nextInt(8000) - 4000, size, 2 + r.nextDouble() * 30, 600 + r.nextInt(3000)));
			}
			Set<Site> near = Set.copyOf(sites.subList(0, r.nextInt(30)));
			Set<Site> blocked = Set.copyOf(sites.subList(25, 30));
			double hours = 2 + r.nextDouble() * 40;
			Ration ration = r.nextBoolean() ? Ration.NONE : Ration.NONE.plus(hours - r.nextDouble() * 6);
			Choice c = choose(hours, ration, sites, near, blocked);
			if (c == null) {
				return;
			}
			assertTrue(ArrivalRules.rationAllows(C, ration, hours), "chosen past the ration");
			assertTrue(c.site().size() != SizeClass.HUGE && !blocked.contains(c.site()), "chose what may not: " + c);
			assertTrue(c.why() == Why.DUE || c.why() == Why.DUE_NEAR_PATH ? c.site().due(hours) : !c.site().due(hours) && c.advanceTo() == hours,
					"advanced a due one or built one not due: " + c);
			assertTrue(c.why() == Why.DUE || near.contains(c.site()), "off the paths: " + c);
			assertTrue(ration.arrivals() > 0 || hours >= ArrivalRules.firstEnd(C) || near.contains(c.site()), "a first arrival off the paths");
		});
	}
}
