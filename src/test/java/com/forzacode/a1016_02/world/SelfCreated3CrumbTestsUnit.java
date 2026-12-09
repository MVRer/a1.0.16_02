package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreated3CrumbTests.*;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbIndex;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Line;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Tier;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Cell;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Foot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes;
import com.forzacode.a1016_02.world.sc2.s32.CrumbFooting;
import com.forzacode.a1016_02.world.sc2.s32.Sc32Config;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3CrumbTests} (no world needed). */
class SelfCreated3CrumbTestsUnit {
	/**
	 * Re-targeted for round 4 (R4-C; round 3's A, B and C and 19's two are no longer laid out, only finished where fixed):
	 * a place's one line runs toward the world spawn, at most {@code c} from its sign; it stops short of the spawn's
	 * clearance and of another place's box; it is dropped with fewer than two crumbs; {@code a} 0 gives none; 19 gets none.
	 */
	@Test
	void aPlacesOneLineRunsTowardTheSpawnAndStopsShortOfPlacesAndTheSpawn() {
		Sc32Config c = new Sc32Config();
		c.lineShare = 1.0;
		List<Line> lines = CrumbLines.plan(from("s16", 10_000, 0), List.of(), 0, 0, c, 1L, 2L, null);
		assertTrue(lines.size() == 1, "lines: " + lines.size());
		Line a = lines.getFirst();
		assertTrue(turn(a.angle(), Math.PI) < 0.5 && a.key().endsWith("/A") && a.version() == CrumbLines.VERSION && a.sparse(), "A: " + a);
		assertTrue(a.length() == c.lineMax, "a free line " + a.length() + " long");
		// Near the spawn: it stops short of its clearance.
		Line near = CrumbLines.plan(from("s17", 600, 0), List.of(), 0, 0, c, 1L, 2L, null).getFirst();
		assertTrue(near.length() <= 600 - c.spawnClear && near.length() >= 600 - c.spawnClear - 40, "near the spawn: " + near.length());
		for (Spot s : near.spots()) {
			assertTrue(Math.hypot(s.x(), s.z()) >= c.spawnClear, "a crumb inside the spawn's clearance at " + s.x() + " " + s.z());
		}
		// Too near for two crumbs: none.
		assertTrue(CrumbLines.plan(from("s17", 400, 0), List.of(), 0, 0, c, 1L, 2L, null).isEmpty(), "a line of one crumb kept");
		// Another place's box across it at 300: it stops short of it.
		Line blocked = CrumbLines.plan(from("s18", 10_000, 0), List.of(new Box(9_690, -40, 9_710, 40)), 0, 0, c, 1L, 2L, null).getFirst();
		assertTrue(blocked.length() <= 290 - CrumbLines.STOP_MARGIN && blocked.length() >= 200, "past a box: " + blocked.length());
		for (Spot s : blocked.spots()) {
			assertTrue(s.x() > 9_710 + CrumbLines.STOP_MARGIN - 4, "a crumb at the other place: " + s.x());
		}
		// a = 0: none; 19: none.
		c.linesPerPlace = 0;
		assertTrue(CrumbLines.plan(from("s20", 10_000, 0), List.of(), 0, 0, c, 1L, 2L, null).isEmpty(), "a = 0 not held");
		c.linesPerPlace = 1;
		From wall = new From("s19", "s19@EAST", 800, 0, new BoundingBox(600, -60, 0, 1400, 200, 0), 9L, new double[] {Math.PI / 2, -Math.PI / 2});
		assertTrue(CrumbLines.plan(wall, List.of(), 0, 0, c, 1L, 2L, null).isEmpty(), "19 got a line");
	}

	/**
	 * F6 over the layout (docs/SELF_CREATED_2_R4.md, "Targets"), for 3 000 places of every kind at random from 300 to
	 * 4 000 out, the defaults: every line's crumbs 96 to 144 apart along it (and straight from one to the next), at most 5,
	 * none within 96 of the sign (with the footing's room of {@value CrumbFooting#SHIFT} along taken off), up to 12 across
	 * the line (and its rounding), its last within 480 of the sign; lights on at most one in three, never two running; all
	 * far things; and about half the places have one (the share {@code o}).
	 */
	@Test
	void f6EveryQuietLineIsSparseAndQuietAndHalfThePlacesHaveOne() {
		Sc32Config c = new Sc32Config();
		int[] withLine = new int[2];
		int[] most = new int[1];
		java.util.Map<Integer, Integer> counts = new java.util.TreeMap<>();
		com.forzacode.a1016_02.testing.Sweep.longs(0xF6L, 3_000, seed -> {
			java.util.SplittableRandom r = new java.util.SplittableRandom(seed);
			String kind = List.of("s16", "s16d", "s17", "s18", "s20").get(r.nextInt(5));
			double a = r.nextDouble() * Math.PI * 2;
			double far = 300 + r.nextDouble() * 3_700;
			int x = (int) (Math.cos(a) * far);
			int z = (int) (Math.sin(a) * far);
			From f = new From(kind, kind + "@" + seed, x, z, new BoundingBox(x - 20, 0, z - 20, x + 20, 60, z + 20), seed, null);
			List<Line> lines = CrumbLines.plan(f, List.of(), 0, 0, c, 3L, 4L, null);
			assertTrue(lines.size() <= 1, "lines " + lines.size());
			if (far > 1_000) {
				withLine[0]++;
				withLine[1] += lines.size();
			}
			for (Line l : lines) {
				List<Spot> spots = l.spots();
				counts.merge(spots.size(), 1, Integer::sum);
				most[0] = Math.max(most[0], spots.size());
				assertTrue(spots.size() >= CrumbLines.MIN_CRUMBS && spots.size() <= 5, "crumbs " + spots.size());
				int lit = 0;
				for (int i = 0; i < spots.size(); i++) {
					Spot s = spots.get(i);
					assertTrue(s.tier() == Tier.FAR && !s.crowned(), "not a far thing: " + s);
					double along = (s.x() + 0.5 - l.x() - 0.5) * l.ux() + (s.z() + 0.5 - l.z() - 0.5) * l.uz();
					double aside = -(s.x() + 0.5 - l.x() - 0.5) * l.uz() + (s.z() + 0.5 - l.z() - 0.5) * l.ux();
					assertTrue(Math.abs(aside) <= c.across + 1, "aside " + aside);
					assertTrue(Math.hypot(s.x() - l.x(), s.z() - l.z()) - CrumbFooting.SHIFT >= c.startAt - 1, "near its sign: " + along);
					assertTrue(s.d() <= c.lineMax && s.d() <= l.length(), "past its end: " + s.d());
					if (i > 0) {
						Spot p = spots.get(i - 1);
						int gap = s.d() - p.d();
						// Along, with each one's footing moved up to SHIFT along: still 96 to 144.
						assertTrue(gap - 2 * CrumbFooting.SHIFT >= c.minSpacing && gap + 2 * CrumbFooting.SHIFT <= c.maxSpacing, "gap " + gap);
						double straight = Math.hypot(s.x() - p.x(), s.z() - p.z());
						assertTrue(straight >= c.minSpacing && straight <= c.maxSpacing, "from the last one " + straight);
						assertTrue(!(s.lit() && p.lit()), "two lights running");
					}
					lit += s.lit() ? 1 : 0;
				}
				assertTrue(lit * c.torchEvery <= spots.size(), lit + " lights on " + spots.size());
			}
		});
		double share = (double) withLine[1] / withLine[0];
		System.out.printf(java.util.Locale.ROOT, "F6: %.3f of %d places past 1 000 with a line; crumbs a line %s%n", share, withLine[0], counts);
		assertTrue(Math.abs(share - c.lineShare) <= 0.05, "the share with a line " + share);
		assertTrue(most[0] >= 4, "never more than " + most[0] + " crumbs: " + counts);
	}

	/**
	 * F6 with the footing (over a made-up rolling land with ponds and a cliff): a crumb found stands within
	 * {@value CrumbFooting#SHIFT} along its point and never in water deeper than one; so two crumbs found one after the
	 * other stand 96 to 144 apart along the line, none within 96 of the sign, up to 12 across (13 with rounding).
	 */
	@Test
	void f6HoldsForTheCrumbsTheFootingFinds() {
		Mc.boot();
		CrumbFooting.Ground land = new CrumbFooting.Ground() {
			@Override
			public int ground(int x, int z) {
				return 64 + (int) Math.round(6 * Math.sin(x / 23.0) + 4 * Math.cos(z / 17.0)) + (Math.floorMod(x, 211) < 3 ? 9 : 0);
			}

			@Override
			public int surface(int x, int z) {
				return Math.floorMod(x + 3 * z, 173) < 21 ? 72 : ground(x, z);
			}

			@Override
			public boolean lavaNear(int x, int y, int z) {
				return false;
			}
		};
		Sc32Config c = new Sc32Config();
		c.lineShare = 1.0;
		int[] found = new int[2];
		com.forzacode.a1016_02.testing.Sweep.longs(0xF61L, 600, seed -> {
			java.util.SplittableRandom r = new java.util.SplittableRandom(seed);
			int x = r.nextInt(-5_000, 5_000);
			int z = r.nextInt(-5_000, 5_000);
			if (Math.hypot(x, z) < 900) {
				return;
			}
			String kind = List.of("s16", "s17", "s18", "s20").get(r.nextInt(4));
			From f = new From(kind, "f", x, z, new BoundingBox(x - 20, 0, z - 20, x + 20, 60, z + 20), seed, null);
			for (Line l : CrumbLines.plan(f, List.of(), 0, 0, c, 3L, 4L, null)) {
				CrumbFooting.Found last = null;
				Spot lastSpot = null;
				for (Spot s : l.spots()) {
					CrumbFooting.Found at = CrumbFooting.find(land, s, new net.minecraft.world.level.ChunkPos(s.x() >> 4, s.z() >> 4));
					found[1]++;
					if (at == null) {
						last = null;
						continue;
					}
					found[0]++;
					assertTrue(!at.wet() && Math.abs(at.shift()) <= CrumbFooting.SHIFT, "found " + at);
					double along = (at.x() - l.x()) * l.ux() + (at.z() - l.z()) * l.uz();
					double aside = -(at.x() - l.x()) * l.uz() + (at.z() - l.z()) * l.ux();
					assertTrue(Math.hypot(at.x() - l.x(), at.z() - l.z()) >= c.startAt - 1 && Math.abs(aside) <= c.across + 2.5, "at " + along + ", " + aside);
					if (last != null && lastSpot != null && lastSpot.k() == s.k() - 1) {
						double prev = (last.x() - l.x()) * l.ux() + (last.z() - l.z()) * l.uz();
						assertTrue(along - prev >= c.minSpacing - 1.5 && along - prev <= c.maxSpacing + 1.5, "built " + (along - prev) + " apart");
					}
					last = at;
					lastSpot = s;
				}
			}
		});
		assertTrue(found[0] > found[1] / 2, "footing found for " + found[0] + " of " + found[1]);
	}

	/**
	 * F4's crumb half over a model of round 4's places (D-127's density: about one a km² from 900 to 3 000 of spawn, none
	 * within the spacing rule's gap of another; each with its line as laid out over open land, no footing taken off: an
	 * upper bound): a straight 1 000-block run from a random point 600 to 3 000 out passes within 48 of 2 or more crumbs in
	 * at most 15 % of runs. Over the real sites and lines the find run measures it ({@code SelfCreated4FindTests.f4}).
	 */
	@Test
	void f4ACrumbHalfOfTheSprintOverTheModelDensity() {
		Sc32Config c = new Sc32Config();
		java.util.SplittableRandom r = new java.util.SplittableRandom(0xF4L);
		int runs = 0;
		int hits = 0;
		for (int world = 0; world < 20; world++) {
			List<int[]> crumbs = new ArrayList<>();
			List<int[]> places = new ArrayList<>();
			// Candidates one a km² cell, thinned by the spacing rule's gap as the kit thins them.
			for (int cx = -3; cx < 3; cx++) {
				for (int cz = -3; cz < 3; cz++) {
					int x = cx * 1_000 + r.nextInt(1_000);
					int z = cz * 1_000 + r.nextInt(1_000);
					double d = Math.hypot(x, z);
					if (d < 900 || d > 3_000 || places.stream().anyMatch(p -> Math.hypot(p[0] - x, p[1] - z) < com.forzacode.a1016_02.world.sc2.kit.Decided.NEAR)) {
						continue;
					}
					places.add(new int[] {x, z});
				}
			}
			for (int[] p : places) {
				String kind = List.of("s16", "s16d", "s17", "s18", "s20").get(r.nextInt(5));
				From f = new From(kind, kind + "@" + p[0], p[0], p[1], new BoundingBox(p[0] - 30, 0, p[1] - 30, p[0] + 30, 60, p[1] + 30), r.nextLong(), null);
				for (Line l : CrumbLines.plan(f, List.of(), 0, 0, c, world, 5L, null)) {
					for (Spot s : l.spots()) {
						crumbs.add(new int[] {s.x(), s.z()});
					}
				}
			}
			for (int i = 0; i < 200; i++) {
				double a = r.nextDouble() * Math.PI * 2;
				double d = 600 + r.nextDouble() * 2_400;
				double x0 = Math.cos(a) * d;
				double z0 = Math.sin(a) * d;
				double b = r.nextDouble() * Math.PI * 2;
				double ux = Math.cos(b);
				double uz = Math.sin(b);
				int near = 0;
				for (int[] k : crumbs) {
					double t = Math.clamp((k[0] - x0) * ux + (k[1] - z0) * uz, 0, 1_000);
					if (Math.hypot(x0 + ux * t - k[0], z0 + uz * t - k[1]) <= 48) {
						near++;
					}
				}
				runs++;
				hits += near >= 2 ? 1 : 0;
			}
		}
		double share = (double) hits / runs;
		System.out.printf(java.util.Locale.ROOT, "F4 crumb half (model density): %.1f %% of %d runs within 48 of 2 or more crumbs%n", 100 * share, runs);
		assertTrue(share <= 0.15, "F4's crumb half: " + share);
	}

	/**
	 * A quiet line's tag round-trips with its own numbers (start, least, most often and greatest spacing, across, lights);
	 * a fixed one is not replaced by a later layout; 32c's spur grows by its own spacing (round 3's by 64).
	 */
	@Test
	void aQuietLineIsKeptWithItsNumbersAndItsSpurGrowsByItsSpacing() {
		String prefix = CrumbLines.prefix(0x32F2L + BASE_X, 9L);
		String key = prefix + "s16@3,4/A";
		Sc32Config c = new Sc32Config();
		Line first = new Line(key, "s16", 100, 200, 0.75, 480, CrumbLines.VERSION, 81L, new int[] {1, 2, 3, 4}, CrumbLines.sparseTiers(c));
		try {
			assertTrue(first.equals(Line.fromTag(key, first.toTag())), "a quiet line's tag does not round-trip");
			assertTrue(CrumbIndex.fix(first).equals(first), "the first fix is not the one in force");
			c.maxSpacing = 200;
			Line later = new Line(key, "s16", 100, 200, 0.75, 400, CrumbLines.VERSION, 81L, new int[] {1, 2, 3, 4}, CrumbLines.sparseTiers(c));
			assertTrue(CrumbIndex.fix(later).equals(first), "a later layout replaced the fixed one");
			assertTrue(Line.fromTag(key, new Line(key, "s16", 0, 0, 0, 480, CrumbLines.VERSION, 1L, new int[] {1, 2, 3, 4}, CrumbLines.round3Tiers()).toTag()) == null,
					"a quiet line with round 3's numbers read");
		} finally {
			Plans.forget(prefix);
		}
		for (int from = 96; from < 400; from += 37) {
			int step = com.forzacode.a1016_02.world.sc2.s32.CrumbRules.spurStep(first, from);
			assertTrue(step >= first.gapLo() && step <= first.gapHi(), "a quiet spur's step " + step);
		}
		Line old = SelfCreated3CrumbTests.line("t/old", "s16", 0, 0, 0.0, 640);
		assertTrue(com.forzacode.a1016_02.world.sc2.s32.CrumbRules.spurStep(old, 120) == 64, "round 3's spur step");
	}

	/**
	 * {@code sc32} 1 to 2: an installed config on version 1's defaults moves to the new ones ({@code a}, {@code c},
	 * {@code d}, {@code e}, {@code f}); a value changed by hand stays; the new keys take their defaults; a copy keeps them.
	 */
	@Test
	void sc32UpgradesToTheQuietDefaultsAndKeepsHandEdits() {
		Sc32Config d = new Sc32Config();
		Sc32Config v1 = new Sc32Config();
		v1.version = 1;
		v1.linesPerPlace = 3;
		v1.lineMax = 640;
		v1.minSpacing = 16;
		v1.midSpacing = 24;
		v1.maxSpacing = 32;
		assertTrue(v1.upgrade() && v1.version == Sc32Config.CURRENT && Sc32Config.CURRENT == 2, "not upgraded");
		assertTrue(v1.linesPerPlace == d.linesPerPlace && v1.lineMax == d.lineMax && v1.minSpacing == d.minSpacing && v1.midSpacing == d.midSpacing
				&& v1.maxSpacing == d.maxSpacing, "not the new defaults");
		assertTrue(d.linesPerPlace == 1 && d.lineMax == 480 && d.minSpacing == 96 && d.midSpacing == 120 && d.maxSpacing == 144 && d.lineShare == 0.5
				&& d.across == 12 && d.torchEvery == 3 && d.startAt == 96, "the defaults are not the plan's");
		Sc32Config edited = new Sc32Config();
		edited.version = 1;
		edited.linesPerPlace = 2;
		edited.lineMax = 640;
		edited.minSpacing = 16;
		edited.midSpacing = 24;
		edited.maxSpacing = 40;
		edited.upgrade();
		assertTrue(edited.linesPerPlace == 2 && edited.maxSpacing == 40 && edited.minSpacing == 96, "a hand edit lost or a default kept");
		Sc32Config copy = d.copy();
		copy.lineShare = 0.25;
		assertTrue(d.copy().lineShare == 0.5 && d.copy().across == 12 && d.copy().torchEvery == 3 && d.copy().startAt == 96, "the copy");
		Sc32Config fresh = new Sc32Config();
		fresh.upgrade();
		assertTrue(fresh.version == Sc32Config.CURRENT && fresh.minSpacing == d.minSpacing && fresh.linesPerPlace == d.linesPerPlace, "a fresh section");
	}

	/**
	 * The near tier every 16 from 64 to 192 and the mid every 24 to 384, dead straight; the far from 384 every 32 give or
	 * take 4 (FIX-R3-C: the defaults closer for the sight on real land; version 1 lines took 8), at most 6 aside; a light on
	 * every other far one, glowstone on every second mid (version 1: every third); none in its own place's box.
	 */
	@Test
	void theTiersStandAtTheirSpacingNearAndMidDeadStraight() {
		Line l = line("t/tiers", "s17", 0, 0, Math.toRadians(30), 640);
		List<Spot> spots = l.spots();
		List<Integer> near = new ArrayList<>();
		List<Integer> mid = new ArrayList<>();
		List<Spot> far = new ArrayList<>();
		for (Spot s : spots) {
			switch (s.tier()) {
				case NEAR -> near.add(s.d());
				case MID -> mid.add(s.d());
				case FAR -> far.add(s);
			}
			double along = s.x() * l.ux() + s.z() * l.uz();
			double across = -s.x() * l.uz() + s.z() * l.ux();
			assertTrue(Math.abs(along - s.d()) <= 1.5, "off its distance: " + s);
			assertTrue(s.tier() == Tier.FAR ? Math.abs(across) <= CrumbLines.FAR_ACROSS + 1 : Math.abs(across) <= 1, "aside: " + s + " " + across);
		}
		assertTrue(near.equals(List.of(64, 80, 96, 112, 128, 144, 160, 176)), "near " + near);
		assertTrue(mid.equals(List.of(192, 216, 240, 264, 288, 312, 336, 360)), "mid " + mid);
		assertTrue(far.size() >= 7 && far.getFirst().d() >= 384 && far.getLast().d() <= 640, "far " + far.size());
		for (int i = 1; i < far.size(); i++) {
			int gap = far.get(i).d() - far.get(i - 1).d();
			assertTrue(gap >= 32 - 2 * CrumbLines.FAR_WOBBLE_V2 && gap <= 32 + 2 * CrumbLines.FAR_WOBBLE_V2, "far gap " + gap);
		}
		assertTrue(far.get(0).lit() && !far.get(1).lit() && far.get(2).lit(), "the far lights are not every other one");
		// Version 2 (FIX-R3-C, R3A-7): every second mid crumb crowned; a line fixed at version 1 keeps every third.
		long crowned = spots.stream().filter(Spot::crowned).count();
		assertTrue(crowned == 4 && spots.stream().filter(s -> s.tier() == Tier.MID).findFirst().get().crowned(), "crowned " + crowned);
		Line v1 = new Line(l.key(), l.kind(), l.x(), l.z(), l.angle(), l.length(), 1, l.seed(), l.own(), l.tiers());
		long crownedV1 = v1.spots().stream().filter(Spot::crowned).count();
		assertTrue(crownedV1 == 3, "version 1 crowned " + crownedV1);
		for (int i = 1; i < spots.size(); i++) {
			assertTrue(spots.get(i).index() > spots.get(i - 1).index() && spots.get(i).d() > spots.get(i - 1).d(), "not in order");
		}
		// Its own box: a line back over its place leaves those out.
		Line back = new Line("t/own", "s16", 0, 0, 0.0, 640, 1, 5L, new int[] {40, -30, 200, 30}, l.tiers());
		assertTrue(back.spots().stream().noneMatch(s -> s.x() >= 36 && s.x() <= 204), "a crumb in its own box");
		assertTrue(back.spots().getFirst().d() > 200, "the first crumb past its box is at " + back.spots().getFirst().d());
	}

	/**
	 * Each place's crumbs by tier, in the first versions' blocks: 16 a brick, a brick step two high, a brick pyramid with
	 * glowstone at its top; 17 a bookshelf, a cobblestone pillar under a bookshelf, his 2 x 2 lit in a 4 x 4 of cobblestone;
	 * 18 a bare trunk, a pillar of the land's stone five high, a cube of it with glowstone in its top; 19 obsidian one, two,
	 * three high (glowstone on the last); 20 the first night's dirt pillar and torch, a raised grass floor with a cobblestone
	 * block and torch, a plank hut with one glass block, its doorway toward the place, a torch inside. Over deep water the
	 * mid and near stand on a cobblestone pillar from the floor; 16d's near lights the sea round it. No mossy cobblestone,
	 * no wall torch, anywhere.
	 */
	@Test
	void eachKindsCrumbsAreItsOwnOldBlocksByTier() {
		Mc.boot();
		int[] grounds9 = new int[9];
		java.util.Arrays.fill(grounds9, 10);
		int[] grounds25 = new int[25];
		java.util.Arrays.fill(grounds25, 10);
		BlockState stone = Blocks.ANDESITE.defaultBlockState();
		BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
		Foot dry = new Foot(0, 10, 0, 10, stone, log, grounds25);
		Map<String, Map<Tier, Map<Block, Integer>>> want = Map.of(
				"s16", Map.of(Tier.FAR, Map.of(Blocks.BRICKS, 2, Blocks.REDSTONE_TORCH, 1), Tier.MID, Map.of(Blocks.BRICKS, 9, Blocks.GLOWSTONE, 1), Tier.NEAR,
						Map.of(Blocks.BRICKS, 34, Blocks.GLOWSTONE, 1)),
				"s17", Map.of(Tier.FAR, Map.of(Blocks.BOOKSHELF, 2, Blocks.REDSTONE_TORCH, 1), Tier.MID, Map.of(Blocks.COBBLESTONE, 3, Blocks.BOOKSHELF, 1,
						Blocks.GLOWSTONE, 1), Tier.NEAR, Map.of(Blocks.COBBLESTONE, 12, Blocks.AIR, 8, Blocks.GLOWSTONE, 4)),
				"s18", Map.of(Tier.MID, Map.of(Blocks.ANDESITE, 5, Blocks.GLOWSTONE, 1), Tier.NEAR, Map.of(Blocks.ANDESITE, 26, Blocks.GLOWSTONE, 1)),
				"s19", Map.of(Tier.FAR, Map.of(Blocks.OBSIDIAN, 2), Tier.MID, Map.of(Blocks.OBSIDIAN, 2, Blocks.GLOWSTONE, 1), Tier.NEAR,
						Map.of(Blocks.OBSIDIAN, 3, Blocks.GLOWSTONE, 1)),
				"s20", Map.of(Tier.FAR, Map.of(Blocks.DIRT, 3, Blocks.TORCH, 1), Tier.MID, Map.of(Blocks.GRASS_BLOCK, 8, Blocks.COBBLESTONE, 1, Blocks.TORCH, 1)));
		for (Map.Entry<String, Map<Tier, Map<Block, Integer>>> e : want.entrySet()) {
			for (Map.Entry<Tier, Map<Block, Integer>> t : e.getValue().entrySet()) {
				List<Cell> cells = CrumbShapes.cells(spotOf(e.getKey(), t.getKey(), 0), dry);
				assertTrue(own(cells).equals(t.getValue()), e.getKey() + " " + t.getKey() + ": " + own(cells));
			}
		}
		// 18's bare trunk: 3 to 5 of the biome's logs, its light on the ground beside it toward the place.
		Map<Block, Integer> trunk = own(CrumbShapes.cells(spotOf("s18", Tier.FAR, 0), dry));
		assertTrue(trunk.getOrDefault(Blocks.SPRUCE_LOG, 0) >= 3 && trunk.getOrDefault(Blocks.SPRUCE_LOG, 0) <= 5 && trunk.get(Blocks.REDSTONE_TORCH) == 1,
				"18 far " + trunk);
		assertTrue(CrumbShapes.cells(spotOf("s18", Tier.FAR, 0), dry).stream().anyMatch(c -> c.state().is(Blocks.REDSTONE_TORCH)
				&& c.pos().equals(new BlockPos(-1, 11, 0))), "18's light not beside it toward the place");
		// A far crumb without its light (every other one); version 2's one-block far things stand two (FIX-R3-C), version 1's one.
		assertTrue(own(CrumbShapes.cells(spotOf("s16", Tier.FAR, 1), dry)).equals(Map.of(Blocks.BRICKS, 2)), "the second far one is lit");
		Spot old = spotOf("s17", Tier.FAR, 1);
		Line oldLine = new Line(old.line().key(), old.line().kind(), old.line().x(), old.line().z(), old.line().angle(), old.line().length(), 1, old.line().seed(),
				old.line().own(), old.line().tiers());
		Spot v1 = oldLine.spots().stream().filter(sp -> sp.tier() == Tier.FAR && sp.k() == 1).findFirst().orElseThrow();
		assertTrue(own(CrumbShapes.cells(v1, dry)).equals(Map.of(Blocks.BOOKSHELF, 1)), "version 1's far bookshelf: " + own(CrumbShapes.cells(v1, dry)));
		// 20's hut: walls and roof of planks, one glass, its doorway toward the place (west), a torch inside.
		List<Cell> hut = CrumbShapes.cells(spotOf("s20", Tier.NEAR, 0), dry);
		Map<Block, Integer> h = own(hut);
		assertTrue(h.get(Blocks.OAK_PLANKS) == 7 + 6 + 9 && h.get(Blocks.GLASS) == 1 && h.get(Blocks.TORCH) == 1, "20's hut " + h);
		assertTrue(hut.stream().anyMatch(c -> c.own() && c.state().isAir() && c.pos().equals(new BlockPos(-1, 11, 0))), "the doorway not toward the place");
		assertTrue(hut.stream().anyMatch(c -> c.own() && c.state().is(Blocks.GLASS) && c.pos().equals(new BlockPos(1, 12, 0))), "the glass not opposite");
		// Over deep water: the pillar from the floor.
		Foot wet = new Foot(0, 0, 0, 9, stone, log, grounds9);
		for (String kind : List.of("s16", "s17", "s18", "s19", "s20")) {
			for (Tier tier : List.of(Tier.MID, Tier.NEAR)) {
				List<Cell> cells = CrumbShapes.cells(spotOf(kind, tier, 1), wet);
				long cobble = cells.stream().filter(c -> c.own() && c.state().is(Blocks.COBBLESTONE) && c.pos().getX() == 0 && c.pos().getZ() == 0).count();
				assertTrue(cobble >= 8 && CrumbShapes.pillar(kind, tier, true), kind + " " + tier + " in water: " + cobble + " cobblestone");
			}
			assertTrue(!CrumbShapes.allowsWater(kind, Tier.FAR), kind + "'s far one allowed in water");
		}
		assertTrue(CrumbShapes.allowsWater("s16d", Tier.FAR), "16d's far one not allowed in water");
		List<Cell> sea = CrumbShapes.cells(spotOf("s16d", Tier.NEAR, 0), wet);
		assertTrue(sea.stream().filter(c -> c.state().is(Blocks.LIGHT) && c.state().getValue(LightBlock.WATERLOGGED)).count() == 8
				&& sea.stream().anyMatch(c -> c.state().is(Blocks.GLOWSTONE) && c.pos().getY() == 10), "16d's lit sea");
		// Never the shrine or t0rch's wall torch.
		for (String kind : CrumbGalleryKinds.ALL) {
			for (Tier tier : Tier.values()) {
				for (int k = 0; k < 3; k++) {
					for (Foot f : List.of(dry, wet)) {
						for (Cell c : CrumbShapes.cells(spotOf(kind, tier, Math.min(k, tier == Tier.NEAR ? 7 : 2)), f)) {
							assertTrue(!c.state().is(Blocks.MOSSY_COBBLESTONE) && !(c.state().getBlock() instanceof WallTorchBlock), kind + " uses " + c.state());
						}
					}
				}
			}
		}
	}

	/** Round 3's tiers as shipped (near to, mid to, near, mid and far spacing): what its fixed lines carry. */
	static final int[] R3_TIERS = {192, 384, 16, 24, 32};

	/**
	 * R4-C: round 3's lines (versions 1 and 2) are finished as begun (D-117) whatever the new layout does: their spots,
	 * their things on a dry and a wet footing and their footing over a made-up land hash as they did before round 4.
	 */
	@Test
	void round3sLinesStillLayOutAndBuildAsBefore() {
		Mc.boot();
		long h = 0xCBF29CE484222325L;
		int[] grounds25 = new int[25];
		java.util.Arrays.fill(grounds25, 10);
		BlockState stone = Blocks.ANDESITE.defaultBlockState();
		BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
		List<Foot> feet = List.of(new Foot(0, 10, 0, 10, stone, log, grounds25), new Foot(0, 0, 0, 9, stone, log, grounds25));
		com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Ground land = new com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.Ground() {
			@Override
			public int ground(int x, int z) {
				return 64 + (int) Math.floorMod(CrumbLines.mix(x * 31L + z, 7L), 3) + (Math.floorMod(x, 97) < 9 ? -5 : 0);
			}

			@Override
			public int surface(int x, int z) {
				return Math.floorMod(z, 89) < 11 ? 66 : ground(x, z);
			}

			@Override
			public boolean lavaNear(int x, int y, int z) {
				return Math.floorMod(x * 13 + z, 211) == 0;
			}
		};
		for (int version = 1; version <= 2; version++) {
			for (String kind : CrumbGalleryKinds.ALL) {
				for (double angle : new double[] {0.0, 0.7, -2.3}) {
					Line l = new Line("pin/" + kind, kind, 1_000, -2_000, angle, 640, version, kind.hashCode() * 977L + version, new int[] {980, -2_010, 990, -1_990},
							R3_TIERS);
					for (Spot s : l.spots()) {
						h = fnv(h, s.index() + "," + s.tier() + "," + s.k() + "," + s.d() + "," + s.across() + "," + s.x() + "," + s.z() + "," + s.lit() + ","
								+ s.crowned());
						for (Foot f : feet) {
							for (Cell c : CrumbShapes.cells(s, f)) {
								h = fnv(h, c.pos().toShortString() + c.state() + c.own());
							}
						}
						var found = com.forzacode.a1016_02.world.sc2.s32.CrumbFooting.find(land, s, new net.minecraft.world.level.ChunkPos(s.x() >> 4, s.z() >> 4));
						h = fnv(h, String.valueOf(found));
					}
				}
			}
		}
		assertTrue(h == ROUND3_PIN, "round 3's lines changed: " + Long.toHexString(h));
	}

	/** What {@link #round3sLinesStillLayOutAndBuildAsBefore} hashed before round 4. */
	static final long ROUND3_PIN = 0x4294922bab0b79f3L;

	static long fnv(long h, String s) {
		for (int i = 0; i < s.length(); i++) {
			h ^= s.charAt(i);
			h *= 0x100000001B3L;
		}
		return h;
	}

	/**
	 * A line is fixed the first time it builds (R12-2): its tag round-trips; a later layout of the same line (another
	 * length, other spacings) is not taken, the fixed one is; the places' lines come back with the fixed one in place.
	 */
	@Test
	void aLineIsFixedTheFirstTimeItBuildsAndKeepsItsLayout() {
		String prefix = CrumbLines.prefix(0x32F1L + BASE_X, 7L);
		String key = prefix + "s17@1,2/A";
		Line first = new Line(key, "s17", 100, 200, 1.25, 600, 2, 77L, new int[] {1, 2, 3, 4}, new int[] {192, 384, 16, 32, 56});
		try {
			assertTrue(Line.fromTag(key, first.toTag()).equals(first), "the tag does not round-trip");
			assertTrue(CrumbIndex.fix(first).equals(first), "the first fix is not the one in force");
			Line later = new Line(key, "s17", 100, 200, 1.25, 400, 1, 77L, new int[] {1, 2, 3, 4}, new int[] {160, 320, 20, 40, 64});
			assertTrue(CrumbIndex.fix(later).equals(first), "a later layout replaced the fixed one");
			assertTrue(first.equals(CrumbIndex.fixed(key)), "the fixed one is not read back");
			Snapshot s = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 0x32F1L + BASE_X, 7L, Map.of(), true);
			Line b = new Line(prefix + "s17@1,2/B", "s17", 100, 200, 3.0, 640, 2, 78L, new int[] {1, 2, 3, 4}, first.tiers());
			Method m = new Method();
			List<Line> lines = m.withFixed(List.of(later, b), s);
			assertTrue(lines.size() == 2 && lines.get(0).equals(first) && lines.get(1).equals(b), "the fixed one not in its place: " + lines);
		} finally {
			Plans.forget(prefix);
		}
	}

	/**
	 * FIX-R4-III, the review's item 8: a place worldgen built late, handed over while the crumbs are refused (here: no config
	 * published; also no snapshot, the plans not read, the spawn not known, the switch off), waits instead of being dropped,
	 * and stays waiting while the refusal holds; the server's stop forgets it with the rest.
	 */
	@Test
	void aLatePlaceHandedOverWhileTheCrumbsAreRefusedWaits() {
		Mc.boot();
		com.forzacode.a1016_02.world.sc2.s32.S32.publish(null);
		com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.stopped();
		try {
			com.forzacode.a1016_02.world.sc2.kit.Decided.Decision d = new com.forzacode.a1016_02.world.sc2.kit.Decided.Decision("s16",
					new net.minecraft.world.level.ChunkPos(900, 0), new com.forzacode.a1016_02.world.sc2.kit.Start(new BlockPos(14_400, 70, 0),
							net.minecraft.core.Direction.WEST, 0, 77L), new BoundingBox(14_380, 60, -8, 14_394, 90, 8), new BlockPos(14_400, 70, 0),
					new BlockPos(14_394, 70, 0), net.minecraft.core.Direction.WEST, new BlockPos(14_400, 70, 0), 64, "made",
					com.forzacode.a1016_02.world.sc2.kit.SizeClass.SMALL, 3.0);
			assertTrue(com.forzacode.a1016_02.world.sc2.s32.CrumbFeature.refusal(Snapshot.current(), com.forzacode.a1016_02.world.sc2.s32.S32.config()) != null,
					"the crumbs are not refused here");
			com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.built(null, d);
			assertTrue(com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.waiting() == 1, "dropped while refused");
			assertTrue(com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.layPlanned(null) == 0 && com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.waiting() == 1,
					"not waiting while still refused");
		} finally {
			com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.stopped();
		}
		assertTrue(com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.waiting() == 0, "kept past the stop");
	}
}
